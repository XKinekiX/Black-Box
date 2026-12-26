package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.license.ActivationResult
import com.example.data.license.GenerateKeyResult
import com.example.data.license.LicenseManager
import com.example.data.license.LicenseType
import com.example.data.license.PinVerifyResult
import com.example.data.local.AppDatabase
import com.example.data.local.DenominationEntity
import com.example.data.local.ExtraDeductionEntity
import com.example.data.local.ProductCatalogEntity
import com.example.data.local.SaleWithItems
import com.example.data.local.SessionEntity
import com.example.data.local.SessionFullDetail
import com.example.data.local.SessionProductStateEntity
import com.example.data.local.TransferEntity
import com.example.data.repository.SaleItemDraft
import com.example.data.repository.SalesRepository
import com.example.data.repository.calculateEffectiveSalary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val PREFS_NAME = "blackbox_prefs"
private const val KEY_IS_DARK_THEME = "is_dark_theme"
private const val KEY_LANGUAGE = "app_language"
private const val KEY_UI_SCALE = "ui_scale"

private data class LocalDraftInputs(
    val isDarkTheme: Boolean = true,
    val language: String = "es",
    val uiScale: Float = 1.0f,
    val licenseVersion: Int = 0,
    val selectedTab: SalesTab = SalesTab.SELL,
    val activeCart: List<CartLineItem> = listOf(CartLineItem(id = System.nanoTime())),
    val cashGivenInput: String = "",
    val expandedSaleIds: Set<Long> = emptySet(),
    val inventorySearchQuery: String = "",
    val showAdminModal: Boolean = false,
    val showCatalogModal: Boolean = false,
    val selectedHistoryDetail: SessionFullDetail? = null,
    val shiftOverride: String? = null,
    val dateOverride: String? = null,
    val workerNameOverride: String? = null,
    val manualSalesInput: String? = null,
    val salaryInput: String? = null,
    val salaryPctInput: String? = null,
    val salaryPctModeOverride: String? = null,
    val usdAmountInput: String? = null,
    val usdRateInput: String? = null,
    val adminAmountInput: String? = null,
    val adminNoteInput: String? = null,
    val rebateAmountInput: String? = null,
    val rebateNoteInput: String? = null,
    val denomValueOverrides: Map<Long, String> = emptyMap(),
    val denomCountOverrides: Map<Long, String> = emptyMap(),
    val transferLabelOverrides: Map<Long, String> = emptyMap(),
    val transferBaseOverrides: Map<Long, String> = emptyMap(),
    val transferPctOverrides: Map<Long, String> = emptyMap(),
    val extraConceptOverrides: Map<Long, String> = emptyMap(),
    val extraAmountOverrides: Map<Long, String> = emptyMap(),
    val productInitialOverrides: Map<String, String> = emptyMap(),
    val lastBoundSessionId: Long? = null
)

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class ShareText(val text: String, val preferWhatsApp: Boolean = false) : UiEvent
    data class CopyToClipboard(val text: String, val confirmationMessage: String) : UiEvent
}

class SalesViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val licenseManager = LicenseManager(application)
    private val repository = SalesRepository(AppDatabase.getInstance(application))
    private val localInputs = MutableStateFlow(
        LocalDraftInputs(
            isDarkTheme = prefs.getBoolean(KEY_IS_DARK_THEME, true),
            language = prefs.getString(KEY_LANGUAGE, "es")?.let { if (it == "en") "en" else "es" } ?: "es",
            uiScale = prefs.getFloat(KEY_UI_SCALE, 1.0f).coerceIn(0.75f, 1.3f)
        )
    )

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
        }
    }

    private val breakdownCollectionsFlow = combine(
        repository.currentDenominations,
        repository.currentTransfers,
        repository.currentExtraDeductions
    ) { denoms, transfers, extra ->
        Triple(denoms, transfers, extra)
    }

    private val metaCollectionsFlow = combine(
        repository.catalog,
        repository.currentProductStates,
        repository.archivedSessions
    ) { catalog, productStates, archived ->
        Triple(catalog, productStates, archived)
    }

    val uiState: StateFlow<SalesUiState> = combine(
        repository.currentSession,
        repository.currentSales,
        breakdownCollectionsFlow,
        metaCollectionsFlow,
        localInputs
    ) { session, sales, breakdownCols, metaCols, inputs ->
        val (denominations, transfers, extraDeductions) = breakdownCols
        val (catalog, productStates, archivedSessions) = metaCols

        val sessionChanged = session != null && inputs.lastBoundSessionId != null && inputs.lastBoundSessionId != session.id
        if (sessionChanged) {
            localInputs.update {
                it.copy(
                    lastBoundSessionId = session.id,
                    shiftOverride = null,
                    dateOverride = null,
                    workerNameOverride = null,
                    manualSalesInput = null,
                    salaryInput = null,
                    salaryPctInput = null,
                    salaryPctModeOverride = null,
                    usdAmountInput = null,
                    usdRateInput = null,
                    adminAmountInput = null,
                    adminNoteInput = null,
                    rebateAmountInput = null,
                    rebateNoteInput = null,
                    denomValueOverrides = emptyMap(),
                    denomCountOverrides = emptyMap(),
                    transferLabelOverrides = emptyMap(),
                    transferBaseOverrides = emptyMap(),
                    transferPctOverrides = emptyMap(),
                    extraConceptOverrides = emptyMap(),
                    extraAmountOverrides = emptyMap(),
                    productInitialOverrides = emptyMap(),
                    expandedSaleIds = emptySet()
                )
            }
        } else if (session != null && inputs.lastBoundSessionId == null) {
            localInputs.update { it.copy(lastBoundSessionId = session.id) }
        }

        val cartTotal = inputs.activeCart.sumOf { it.subtotal }
        val cashGiven = inputs.cashGivenInput.toDoubleOrNull()
        val changeDiff = if (cashGiven != null && cashGiven > 0.0) cashGiven - cartTotal else null

        val dayTotalSales = sales.sumOf { it.sale.total }

        val catalogMap = catalog.associateBy { it.name }
        val stateMap = productStates.associateBy { it.productName }
        val aggregatedAll = buildAggregatedProducts(
            sales = sales,
            catalogMap = catalogMap,
            stateMap = stateMap,
            initialOverrides = inputs.productInitialOverrides
        )

        val query = inputs.inventorySearchQuery.trim().uppercase(Locale.getDefault())
        val filteredAggregated = if (query.isEmpty()) {
            aggregatedAll
        } else {
            aggregatedAll.filter { it.name.contains(query) }
        }

        val breakdown = buildBreakdownSummary(
            session = session,
            denominations = denominations,
            transfers = transfers,
            extraDeductions = extraDeductions,
            inputs = inputs
        )

        val activeShift = inputs.shiftOverride ?: (session?.shift ?: "DÍA")
        val activeDate = inputs.dateOverride ?: (session?.date ?: "")
        val activeWorkerName = inputs.workerNameOverride ?: (session?.workerName ?: "")
        // Reading inputs.licenseVersion ensures re-evaluation immediately upon activation
        val licenseStatus = inputs.licenseVersion.let { licenseManager.getStatus() }

        SalesUiState(
            isLoading = session == null,
            isDarkTheme = inputs.isDarkTheme,
            language = inputs.language,
            uiScale = inputs.uiScale,
            licenseStatus = licenseStatus,
            selectedTab = inputs.selectedTab,
            currentSession = session,
            activeShift = activeShift,
            activeDate = activeDate,
            activeWorkerName = activeWorkerName,
            activeCart = inputs.activeCart,
            cashGivenInput = inputs.cashGivenInput,
            cartTotal = cartTotal,
            changeDiff = changeDiff,
            catalog = catalog,
            sales = sales.reversed(),
            expandedSaleIds = inputs.expandedSaleIds,
            dayTotalSales = dayTotalSales,
            inventorySearchQuery = inputs.inventorySearchQuery,
            aggregatedProducts = filteredAggregated,
            allAggregatedProducts = aggregatedAll,
            totalAggregatedCount = aggregatedAll.size,
            checkedAggregatedCount = aggregatedAll.count { it.isChecked },
            denominations = denominations,
            transfers = transfers,
            extraDeductions = extraDeductions,
            breakdown = breakdown,
            archivedSessions = archivedSessions,
            showAdminModal = inputs.showAdminModal,
            showCatalogModal = inputs.showCatalogModal,
            selectedHistoryDetail = inputs.selectedHistoryDetail
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SalesUiState()
    )

    private val isEn: Boolean get() = localInputs.value.language == "en"

    fun toggleTheme() {
        val nextDark = !localInputs.value.isDarkTheme
        prefs.edit().putBoolean(KEY_IS_DARK_THEME, nextDark).apply()
        localInputs.update { it.copy(isDarkTheme = nextDark) }
    }

    fun setLanguage(languageCode: String) {
        val clean = if (languageCode == "en") "en" else "es"
        prefs.edit().putString(KEY_LANGUAGE, clean).apply()
        localInputs.update { it.copy(language = clean) }
    }

    fun setUiScale(scale: Float) {
        val clean = scale.coerceIn(0.75f, 1.3f)
        prefs.edit().putFloat(KEY_UI_SCALE, clean).apply()
        localInputs.update { it.copy(uiScale = clean) }
    }

    fun refreshLicenseStatus() {
        localInputs.update { it.copy(licenseVersion = it.licenseVersion + 1) }
    }

    fun activateLicense(rawKey: String): ActivationResult {
        val result = licenseManager.activateKey(rawKey)
        if (result is ActivationResult.Success) {
            localInputs.update { it.copy(licenseVersion = it.licenseVersion + 1) }
            val msg = when (result.type) {
                LicenseType.LIFETIME -> if (isEn) {
                    "Lifetime license activated!"
                } else {
                    "¡Licencia de por vida activada!"
                }
                LicenseType.ONE_MONTH -> if (isEn) {
                    "1-month license activated!"
                } else {
                    "¡Licencia de 1 mes activada!"
                }
                LicenseType.ONE_YEAR -> if (isEn) {
                    "1-year license activated!"
                } else {
                    "¡Licencia de 1 año activada!"
                }
                else -> if (isEn) {
                    "3-month license activated!"
                } else {
                    "¡Licencia de 3 meses activada!"
                }
            }
            notifyMessage(msg)
        }
        return result
    }

    fun verifyOwnerPin(rawPin: String): PinVerifyResult {
        return licenseManager.verifyOwnerPin(rawPin)
    }

    fun getOwnerPinLockRemainingSeconds(): Int {
        return licenseManager.getPinLockRemainingSeconds()
    }

    fun generateLicenseKey(rawDeviceCode: String, isLifetime: Boolean): GenerateKeyResult {
        return licenseManager.generateKeyForDevice(rawDeviceCode, isLifetime)
    }

    fun copyText(text: String, confirmationMessage: String) {
        viewModelScope.launch {
            _events.emit(UiEvent.CopyToClipboard(text, confirmationMessage))
        }
    }

    fun shareText(text: String, preferWhatsApp: Boolean = false) {
        viewModelScope.launch {
            _events.emit(UiEvent.ShareText(text, preferWhatsApp))
        }
    }

    fun selectTab(tab: SalesTab) {
        localInputs.update { it.copy(selectedTab = tab) }
    }

    fun setCurrentSessionShift(shift: String) {
        val session = uiState.value.currentSession ?: return
        val cleanShift = if (shift == "NOCHE") "NOCHE" else "DÍA"
        localInputs.update { it.copy(shiftOverride = cleanShift) }
        viewModelScope.launch {
            repository.updateSessionShift(session, cleanShift)
        }
    }

    fun setCurrentSessionDate(newDate: String) {
        val session = uiState.value.currentSession ?: return
        val clean = newDate.trim()
        if (clean.isEmpty()) {
            notifyMessage(if (isEn) "Date cannot be empty." else "La fecha no puede estar vacía.")
            return
        }
        localInputs.update { it.copy(dateOverride = clean) }
        viewModelScope.launch {
            repository.updateSessionDate(session.id, clean)
            _events.emit(
                UiEvent.ShowMessage(
                    if (isEn) "Date updated to $clean" else "Fecha actualizada a $clean"
                )
            )
        }
    }

    fun setCurrentSessionWorker(rawName: String) {
        val session = uiState.value.currentSession ?: return
        val clean = rawName.trim().replace(Regex("\\s+"), " ")
        localInputs.update { it.copy(workerNameOverride = clean) }
        viewModelScope.launch {
            repository.updateSessionWorker(session.id, clean)
            val msg = if (clean.isEmpty()) {
                if (isEn) "Worker name cleared." else "Nombre del dependiente limpiado."
            } else {
                if (isEn) "Worker: $clean" else "Dependiente: $clean"
            }
            _events.emit(UiEvent.ShowMessage(msg))
        }
    }

    fun updateCashGiven(input: String) {
        localInputs.update { it.copy(cashGivenInput = sanitizeDecimalInput(input)) }
    }

    fun addCartLine() {
        localInputs.update {
            it.copy(activeCart = it.activeCart + CartLineItem(id = System.nanoTime()))
        }
    }

    fun removeCartLine(id: Long) {
        localInputs.update {
            val remaining = it.activeCart.filterNot { line -> line.id == id }
            it.copy(activeCart = remaining)
        }
    }

    fun stepCartQty(id: Long, delta: Int) {
        localInputs.update { state ->
            val updated = state.activeCart.map { item ->
                if (item.id == id) {
                    val current = item.qty
                    val next = max(1.0, current + delta)
                    item.copy(qtyInput = formatNumberInput(next))
                } else item
            }
            state.copy(activeCart = updated)
        }
    }

    fun updateCartName(id: Long, name: String) {
        val catalogMap = uiState.value.catalog.associateBy { it.name }
        val normalized = name.trim().replace(Regex("\\s+"), " ").uppercase(Locale.getDefault())
        val catalogPrice = catalogMap[normalized]?.price

        localInputs.update { state ->
            val updated = state.activeCart.map { item ->
                if (item.id == id) {
                    if (name.isBlank() && item.priceAutoFilled) {
                        item.copy(name = "", priceInput = "", priceAutoFilled = false)
                    } else {
                        val shouldAutoFill = (item.priceInput.isBlank() || item.priceAutoFilled) &&
                            catalogPrice != null && catalogPrice > 0.0
                        item.copy(
                            name = name,
                            priceInput = if (shouldAutoFill) formatNumberInput(catalogPrice!!) else item.priceInput,
                            priceAutoFilled = shouldAutoFill || (item.priceAutoFilled && catalogPrice != null)
                        )
                    }
                } else item
            }
            state.copy(activeCart = updated)
        }
    }

    fun applyCatalogProductToLine(lineId: Long, product: ProductCatalogEntity) {
        localInputs.update { state ->
            val updated = state.activeCart.map { item ->
                if (item.id == lineId) {
                    item.copy(
                        name = product.name,
                        priceInput = if (product.price > 0.0) formatNumberInput(product.price) else item.priceInput,
                        priceAutoFilled = product.price > 0.0
                    )
                } else item
            }
            state.copy(activeCart = updated)
        }
    }

    fun addCatalogProductToCart(product: ProductCatalogEntity) {
        localInputs.update { state ->
            val emptyLine = state.activeCart.firstOrNull { it.name.isBlank() && it.priceInput.isBlank() }
            val updatedCart = if (emptyLine != null) {
                state.activeCart.map { item ->
                    if (item.id == emptyLine.id) {
                        item.copy(
                            name = product.name,
                            priceInput = if (product.price > 0.0) formatNumberInput(product.price) else "",
                            priceAutoFilled = product.price > 0.0
                        )
                    } else item
                }
            } else {
                state.activeCart + CartLineItem(
                    id = System.nanoTime(),
                    name = product.name,
                    qtyInput = "1",
                    priceInput = if (product.price > 0.0) formatNumberInput(product.price) else "",
                    priceAutoFilled = product.price > 0.0
                )
            }
            state.copy(activeCart = updatedCart, showCatalogModal = false)
        }
    }

    fun openCatalogModal() {
        localInputs.update { it.copy(showCatalogModal = true) }
    }

    fun closeCatalogModal() {
        localInputs.update { it.copy(showCatalogModal = false) }
    }

    fun saveCatalogProduct(oldName: String?, newName: String, priceInput: String) {
        val cleanName = newName.trim().replace(Regex("\\s+"), " ").uppercase(Locale.getDefault())
        if (cleanName.isEmpty()) {
            notifyMessage(if (isEn) "Enter a product name." else "Escribe el nombre del producto.")
            return
        }
        val price = sanitizeDecimalInput(priceInput).toDoubleOrNull() ?: 0.0
        viewModelScope.launch {
            repository.upsertCatalogProduct(oldName, cleanName, price)
            _events.emit(
                UiEvent.ShowMessage(
                    if (isEn) "\"$cleanName\" saved to catalog." else "Producto \"$cleanName\" guardado en catálogo."
                )
            )
        }
    }

    fun deleteCatalogProduct(name: String) {
        viewModelScope.launch {
            repository.deleteCatalogProduct(name)
            _events.emit(
                UiEvent.ShowMessage(
                    if (isEn) "\"$name\" deleted from catalog." else "Producto \"$name\" eliminado del catálogo."
                )
            )
        }
    }

    fun updateCartQty(id: Long, qtyInput: String) {
        val clean = sanitizeDecimalInput(qtyInput)
        localInputs.update { state ->
            state.copy(
                activeCart = state.activeCart.map {
                    if (it.id == id) it.copy(qtyInput = clean) else it
                }
            )
        }
    }

    fun updateCartPrice(id: Long, priceInput: String) {
        val clean = sanitizeDecimalInput(priceInput)
        localInputs.update { state ->
            state.copy(
                activeCart = state.activeCart.map {
                    if (it.id == id) it.copy(priceInput = clean, priceAutoFilled = false) else it
                }
            )
        }
    }

    fun commitSale() {
        val state = uiState.value
        val session = state.currentSession ?: return
        if (state.activeCart.isEmpty()) {
            viewModelScope.launch {
                _events.emit(
                    UiEvent.ShowMessage(
                        if (isEn) "Add at least one product." else "Debe agregar al menos un producto."
                    )
                )
            }
            return
        }

        val validItems = state.activeCart.map { item ->
            val defaultItemName = if (isEn) "ITEM" else "PRODUCTO"
            val cleanName = item.name.trim().replace(Regex("\\s+"), " ").ifEmpty { defaultItemName }
                .uppercase(Locale.getDefault())
            SaleItemDraft(
                name = cleanName,
                qty = item.qty,
                price = item.price
            )
        }.filter { it.qty > 0.0 && it.price >= 0.0 }

        if (validItems.isEmpty()) {
            viewModelScope.launch {
                _events.emit(
                    UiEvent.ShowMessage(
                        if (isEn) "Enter valid quantities and prices." else "Introduzca cantidades y precios válidos."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            repository.commitSale(session.id, validItems)
            localInputs.update {
                it.copy(
                    activeCart = listOf(CartLineItem(id = System.nanoTime())),
                    cashGivenInput = ""
                )
            }
            _events.emit(UiEvent.ShowMessage(if (isEn) "Sale saved." else "Venta guardada."))
        }
    }

    fun toggleSaleExpanded(saleId: Long) {
        localInputs.update { state ->
            val next = if (saleId in state.expandedSaleIds) {
                state.expandedSaleIds - saleId
            } else {
                state.expandedSaleIds + saleId
            }
            state.copy(expandedSaleIds = next)
        }
    }

    fun cancelSale(saleId: Long) {
        viewModelScope.launch {
            repository.cancelSale(saleId)
            localInputs.update { it.copy(expandedSaleIds = it.expandedSaleIds - saleId) }
            _events.emit(
                UiEvent.ShowMessage(
                    if (isEn) "Sale cancelled." else "Venta anulada correctamente."
                )
            )
        }
    }

    fun cancelSaleItem(saleId: Long, itemId: Long, qtyToRemove: Double? = null) {
        viewModelScope.launch {
            repository.cancelSaleItem(saleId, itemId, qtyToRemove)
            val msg = if (qtyToRemove != null) {
                if (isEn) "Removed ${formatQtyForDisplay(qtyToRemove)} unit from sale."
                else "Se anuló ${formatQtyForDisplay(qtyToRemove)} unidad del producto."
            } else {
                if (isEn) "Item removed from sale." else "Producto anulado de la venta."
            }
            _events.emit(UiEvent.ShowMessage(msg))
        }
    }

    fun updateInventorySearch(query: String) {
        localInputs.update { it.copy(inventorySearchQuery = query) }
    }

    fun toggleProductChecked(productName: String) {
        val sessionId = uiState.value.currentSession?.id ?: return
        viewModelScope.launch {
            repository.toggleProductChecked(sessionId, productName)
        }
    }

    fun updateProductInitialQty(productName: String, rawInput: String) {
        val sessionId = uiState.value.currentSession?.id ?: return
        val clean = sanitizeDecimalInput(rawInput)
        localInputs.update {
            it.copy(productInitialOverrides = it.productInitialOverrides + (productName to clean))
        }
        val parsed = if (clean.isBlank()) null else clean.toDoubleOrNull()
        viewModelScope.launch {
            repository.updateProductInitialQty(sessionId, productName, parsed)
        }
    }

    fun copySalesFromTab1() {
        val totalFromTab1 = uiState.value.dayTotalSales
        val formatted = formatNumberInput(totalFromTab1)
        updateBreakdownFields(manualSalesInput = formatted)
    }

    fun updateManualSales(input: String) {
        updateBreakdownFields(manualSalesInput = sanitizeDecimalInput(input))
    }

    fun updateSalary(input: String) {
        updateBreakdownFields(salaryInput = sanitizeDecimalInput(input))
    }

    fun updateSalaryPct(input: String) {
        updateBreakdownFields(salaryPctInput = sanitizeDecimalInput(input))
    }

    fun updateSalaryPctMode(mode: String) {
        val clean = if (mode == "BASE") "BASE" else "SALES"
        updateBreakdownFields(salaryPctMode = clean)
    }

    fun updateUsdAmount(input: String) {
        updateBreakdownFields(usdAmountInput = sanitizeDecimalInput(input))
    }

    fun updateUsdRate(input: String) {
        updateBreakdownFields(usdRateInput = sanitizeDecimalInput(input))
    }

    fun updateAdminAmount(input: String) {
        updateBreakdownFields(adminAmountInput = sanitizeDecimalInput(input))
    }

    fun updateAdminNote(input: String) {
        updateBreakdownFields(adminNoteInput = input)
    }

    fun updateRebateAmount(input: String) {
        updateBreakdownFields(rebateAmountInput = sanitizeDecimalInput(input))
    }

    fun updateRebateNote(input: String) {
        updateBreakdownFields(rebateNoteInput = input)
    }

    private fun updateBreakdownFields(
        manualSalesInput: String? = null,
        salaryInput: String? = null,
        salaryPctInput: String? = null,
        salaryPctMode: String? = null,
        usdAmountInput: String? = null,
        usdRateInput: String? = null,
        adminAmountInput: String? = null,
        adminNoteInput: String? = null,
        rebateAmountInput: String? = null,
        rebateNoteInput: String? = null
    ) {
        val session = uiState.value.currentSession ?: return
        localInputs.update { state ->
            state.copy(
                manualSalesInput = manualSalesInput ?: state.manualSalesInput,
                salaryInput = salaryInput ?: state.salaryInput,
                salaryPctInput = salaryPctInput ?: state.salaryPctInput,
                salaryPctModeOverride = salaryPctMode ?: state.salaryPctModeOverride,
                usdAmountInput = usdAmountInput ?: state.usdAmountInput,
                usdRateInput = usdRateInput ?: state.usdRateInput,
                adminAmountInput = adminAmountInput ?: state.adminAmountInput,
                adminNoteInput = adminNoteInput ?: state.adminNoteInput,
                rebateAmountInput = rebateAmountInput ?: state.rebateAmountInput,
                rebateNoteInput = rebateNoteInput ?: state.rebateNoteInput
            )
        }
        val current = localInputs.value
        val manualSales = (current.manualSalesInput ?: formatOptionalNumber(session.manualSales)).toDoubleOrNull() ?: 0.0
        val salary = (current.salaryInput ?: formatOptionalNumber(session.salary)).toDoubleOrNull() ?: 0.0
        val salaryPct = (current.salaryPctInput ?: formatOptionalNumber(session.salaryPct)).toDoubleOrNull() ?: 0.0
        val resolvedSalaryMode = current.salaryPctModeOverride ?: session.salaryPctMode
        val usdAmount = (current.usdAmountInput ?: formatOptionalNumber(session.usdAmount)).toDoubleOrNull() ?: 0.0
        val usdRate = (current.usdRateInput ?: formatOptionalNumber(session.usdRate)).toDoubleOrNull() ?: 0.0
        val adminAmount = (current.adminAmountInput ?: formatOptionalNumber(session.adminAmount)).toDoubleOrNull() ?: 0.0
        val adminNote = current.adminNoteInput ?: session.adminNote
        val rebateAmount = (current.rebateAmountInput ?: formatOptionalNumber(session.rebateAmount)).toDoubleOrNull() ?: 0.0
        val rebateNote = current.rebateNoteInput ?: session.rebateNote

        viewModelScope.launch {
            repository.updateSessionExpenses(
                session = session,
                manualSales = manualSales,
                salary = salary,
                salaryPct = salaryPct,
                salaryPctMode = resolvedSalaryMode,
                usdAmount = usdAmount,
                usdRate = usdRate,
                adminAmount = adminAmount,
                adminNote = adminNote,
                rebateAmount = rebateAmount,
                rebateNote = rebateNote
            )
        }
    }

    fun addTransfer() {
        val sessionId = uiState.value.currentSession?.id ?: return
        viewModelScope.launch {
            repository.addTransfer(sessionId)
        }
    }

    fun removeTransfer(transferId: Long) {
        viewModelScope.launch {
            repository.removeTransfer(transferId)
            localInputs.update {
                it.copy(
                    transferLabelOverrides = it.transferLabelOverrides - transferId,
                    transferBaseOverrides = it.transferBaseOverrides - transferId,
                    transferPctOverrides = it.transferPctOverrides - transferId
                )
            }
        }
    }

    fun updateTransferLabel(transfer: TransferEntity, rawInput: String) {
        localInputs.update {
            it.copy(transferLabelOverrides = it.transferLabelOverrides + (transfer.id to rawInput))
        }
        viewModelScope.launch {
            repository.updateTransfer(transfer.copy(label = rawInput))
        }
    }

    fun updateTransferBase(transfer: TransferEntity, rawInput: String) {
        val clean = sanitizeDecimalInput(rawInput)
        localInputs.update {
            it.copy(transferBaseOverrides = it.transferBaseOverrides + (transfer.id to clean))
        }
        val parsed = clean.toDoubleOrNull() ?: 0.0
        viewModelScope.launch {
            repository.updateTransfer(transfer.copy(baseAmount = parsed))
        }
    }

    fun updateTransferPct(transfer: TransferEntity, rawInput: String) {
        val clean = sanitizeDecimalInput(rawInput)
        localInputs.update {
            it.copy(transferPctOverrides = it.transferPctOverrides + (transfer.id to clean))
        }
        val parsed = clean.toDoubleOrNull() ?: 0.0
        viewModelScope.launch {
            repository.updateTransfer(transfer.copy(pct = parsed))
        }
    }

    fun getTransferLabelInput(transfer: TransferEntity): String {
        return localInputs.value.transferLabelOverrides[transfer.id] ?: transfer.label
    }

    fun getTransferBaseInput(transfer: TransferEntity): String {
        return localInputs.value.transferBaseOverrides[transfer.id]
            ?: formatOptionalNumber(transfer.baseAmount)
    }

    fun getTransferPctInput(transfer: TransferEntity): String {
        return localInputs.value.transferPctOverrides[transfer.id]
            ?: formatOptionalNumber(transfer.pct)
    }

    fun addExtraDeduction() {
        val sessionId = uiState.value.currentSession?.id ?: return
        viewModelScope.launch {
            repository.addExtraDeduction(sessionId)
        }
    }

    fun removeExtraDeduction(deductionId: Long) {
        viewModelScope.launch {
            repository.removeExtraDeduction(deductionId)
            localInputs.update {
                it.copy(
                    extraConceptOverrides = it.extraConceptOverrides - deductionId,
                    extraAmountOverrides = it.extraAmountOverrides - deductionId
                )
            }
        }
    }

    fun updateExtraDeductionConcept(deduction: ExtraDeductionEntity, rawInput: String) {
        localInputs.update {
            it.copy(extraConceptOverrides = it.extraConceptOverrides + (deduction.id to rawInput))
        }
        viewModelScope.launch {
            repository.updateExtraDeduction(deduction.copy(concept = rawInput))
        }
    }

    fun updateExtraDeductionAmount(deduction: ExtraDeductionEntity, rawInput: String) {
        val clean = sanitizeDecimalInput(rawInput)
        localInputs.update {
            it.copy(extraAmountOverrides = it.extraAmountOverrides + (deduction.id to clean))
        }
        val parsed = clean.toDoubleOrNull() ?: 0.0
        viewModelScope.launch {
            repository.updateExtraDeduction(deduction.copy(amount = parsed))
        }
    }

    fun getExtraDeductionConceptInput(deduction: ExtraDeductionEntity): String {
        return localInputs.value.extraConceptOverrides[deduction.id] ?: deduction.concept
    }

    fun getExtraDeductionAmountInput(deduction: ExtraDeductionEntity): String {
        return localInputs.value.extraAmountOverrides[deduction.id]
            ?: formatOptionalNumber(deduction.amount)
    }

    fun addDenominationAtStart() {
        val sessionId = uiState.value.currentSession?.id ?: return
        viewModelScope.launch {
            repository.addDenominationAtStart(sessionId)
        }
    }

    fun removeDenomination(denominationId: Long) {
        viewModelScope.launch {
            repository.removeDenomination(denominationId)
            localInputs.update {
                it.copy(
                    denomValueOverrides = it.denomValueOverrides - denominationId,
                    denomCountOverrides = it.denomCountOverrides - denominationId
                )
            }
        }
    }

    fun updateDenominationValue(denomination: DenominationEntity, rawInput: String) {
        val clean = sanitizeDecimalInput(rawInput)
        localInputs.update {
            it.copy(denomValueOverrides = it.denomValueOverrides + (denomination.id to clean))
        }
        val parsed = clean.toDoubleOrNull() ?: 0.0
        viewModelScope.launch {
            repository.updateDenomination(denomination.copy(value = parsed))
        }
    }

    fun updateDenominationCount(denomination: DenominationEntity, rawInput: String) {
        val clean = rawInput.filter { it.isDigit() }
        localInputs.update {
            it.copy(denomCountOverrides = it.denomCountOverrides + (denomination.id to clean))
        }
        val parsed = clean.toIntOrNull() ?: 0
        viewModelScope.launch {
            repository.updateDenomination(denomination.copy(count = parsed))
        }
    }

    fun getDenominationValueInput(denomination: DenominationEntity): String {
        return localInputs.value.denomValueOverrides[denomination.id]
            ?: if (denomination.value == 0.0) "" else formatNumberInput(denomination.value)
    }

    fun getDenominationCountInput(denomination: DenominationEntity): String {
        return localInputs.value.denomCountOverrides[denomination.id]
            ?: if (denomination.count == 0) "" else denomination.count.toString()
    }

    fun shareBreakdownWhatsApp() {
        val state = uiState.value
        if (state.currentSession == null) return
        val ticket = formatClosingTicket(
            date = state.activeDate,
            shift = state.activeShift,
            workerName = state.activeWorkerName,
            breakdown = state.breakdown,
            transfers = state.transfers,
            extraDeductions = state.extraDeductions,
            denominations = state.denominations,
            products = state.allAggregatedProducts,
            isEn = state.language == "en"
        )

        viewModelScope.launch {
            _events.emit(UiEvent.CopyToClipboard(ticket, ""))
            _events.emit(UiEvent.ShareText(text = ticket, preferWhatsApp = true))
        }
    }

    fun shareHistoryDetailWhatsApp(detail: SessionFullDetail) {
        val text = buildSessionExportText(detail, includeSalesDetail = true)
        viewModelScope.launch {
            _events.emit(UiEvent.CopyToClipboard(text, ""))
            _events.emit(UiEvent.ShareText(text = text, preferWhatsApp = true))
        }
    }

    fun openAdminModal() {
        localInputs.update { it.copy(showAdminModal = true) }
    }

    fun closeAdminModal() {
        localInputs.update { it.copy(showAdminModal = false, selectedHistoryDetail = null) }
    }

    fun openHistorySessionDetail(sessionId: Long) {
        viewModelScope.launch {
            val detail = repository.getSessionDetail(sessionId)
            if (detail != null) {
                localInputs.update { it.copy(selectedHistoryDetail = detail) }
            }
        }
    }

    fun closeHistorySessionDetail() {
        localInputs.update { it.copy(selectedHistoryDetail = null) }
    }

    fun deleteArchivedSession(sessionId: Long) {
        viewModelScope.launch {
            val deleted = repository.deleteArchivedSession(sessionId)
            if (deleted) {
                localInputs.update {
                    if (it.selectedHistoryDetail?.session?.id == sessionId) {
                        it.copy(selectedHistoryDetail = null)
                    } else {
                        it
                    }
                }
                _events.emit(
                    UiEvent.ShowMessage(
                        if (isEn) "Shift deleted from history." else "Jornada eliminada del historial."
                    )
                )
            }
        }
    }

    fun startNewSession() {
        viewModelScope.launch {
            repository.startNewSession(nextShift = "DÍA")
            localInputs.update {
                it.copy(
                    showAdminModal = false,
                    selectedHistoryDetail = null,
                    selectedTab = SalesTab.SELL,
                    shiftOverride = null,
                    dateOverride = null,
                    workerNameOverride = null,
                    activeCart = listOf(CartLineItem(id = System.nanoTime())),
                    cashGivenInput = "",
                    inventorySearchQuery = "",
                    expandedSaleIds = emptySet(),
                    manualSalesInput = null,
                    salaryInput = null,
                    salaryPctInput = null,
                    salaryPctModeOverride = null,
                    usdAmountInput = null,
                    usdRateInput = null,
                    adminAmountInput = null,
                    adminNoteInput = null,
                    rebateAmountInput = null,
                    rebateNoteInput = null,
                    denomValueOverrides = emptyMap(),
                    denomCountOverrides = emptyMap(),
                    transferLabelOverrides = emptyMap(),
                    transferBaseOverrides = emptyMap(),
                    transferPctOverrides = emptyMap(),
                    extraConceptOverrides = emptyMap(),
                    extraAmountOverrides = emptyMap(),
                    productInitialOverrides = emptyMap()
                )
            }
            _events.emit(
                UiEvent.ShowMessage(
                    if (isEn) "New shift started." else "Nueva jornada iniciada con éxito."
                )
            )
        }
    }

    suspend fun buildBackupJson(): String = repository.exportBackupJson()

    suspend fun getAllSessionsDetailsForPdf(): List<SessionFullDetail> = repository.getAllSessionsDetails()

    suspend fun buildAllSessionsTextReport(): String {
        val details = repository.getAllSessionsDetails()
        if (details.isEmpty()) {
            return if (isEn) "No shifts recorded." else "Sin jornadas registradas."
        }
        return details.joinToString("\n\n") { detail ->
            buildSessionExportText(detail, includeSalesDetail = true)
        }
    }

    fun buildSingleSessionTextReport(detail: SessionFullDetail): String {
        return buildSessionExportText(detail, includeSalesDetail = true)
    }

    fun restoreBackupJson(json: String) {
        viewModelScope.launch {
            val result = repository.importBackupJson(json)
            result.onSuccess {
                localInputs.update {
                    it.copy(
                        showAdminModal = false,
                        selectedHistoryDetail = null,
                        shiftOverride = null,
                        dateOverride = null,
                        workerNameOverride = null,
                        activeCart = listOf(CartLineItem(id = System.nanoTime())),
                        cashGivenInput = "",
                        manualSalesInput = null,
                        salaryInput = null,
                        salaryPctInput = null,
                        salaryPctModeOverride = null,
                        usdAmountInput = null,
                        usdRateInput = null,
                        adminAmountInput = null,
                        adminNoteInput = null,
                        rebateAmountInput = null,
                        rebateNoteInput = null,
                        denomValueOverrides = emptyMap(),
                        denomCountOverrides = emptyMap(),
                        transferLabelOverrides = emptyMap(),
                        transferBaseOverrides = emptyMap(),
                        transferPctOverrides = emptyMap(),
                        extraConceptOverrides = emptyMap(),
                        extraAmountOverrides = emptyMap(),
                        productInitialOverrides = emptyMap()
                    )
                }
                _events.emit(
                    UiEvent.ShowMessage(
                        if (isEn) "Backup restored successfully." else "Copia de seguridad restaurada correctamente."
                    )
                )
            }.onFailure { err ->
                _events.emit(
                    UiEvent.ShowMessage(
                        err.message ?: if (isEn) "Error reading JSON file." else "Error al leer el archivo JSON."
                    )
                )
            }
        }
    }

    fun notifyMessage(message: String) {
        viewModelScope.launch {
            _events.emit(UiEvent.ShowMessage(message))
        }
    }

    private fun formatClosingTicket(
        date: String,
        shift: String,
        workerName: String,
        breakdown: BreakdownSummary,
        transfers: List<TransferEntity>,
        extraDeductions: List<ExtraDeductionEntity>,
        denominations: List<DenominationEntity>,
        products: List<AggregatedProductUi>,
        isEn: Boolean
    ): String {
        val shiftLabel = if (shift == "NOCHE") {
            if (isEn) "🌙 NIGHT" else "🌙 NOCHE"
        } else {
            if (isEn) "☀️ DAY" else "☀️ DÍA"
        }
        val statusText = when (breakdown.status) {
            ReconciliationStatus.BALANCED -> if (isEn) "BALANCED ✅" else "CAJA CUADRADA ✅"
            ReconciliationStatus.SURPLUS -> if (isEn) "SURPLUS: +$${formatMoney(breakdown.difference)} 🔵" else "SOBRANTE: +$${formatMoney(breakdown.difference)} 🔵"
            ReconciliationStatus.DEFICIT -> if (isEn) "SHORTAGE: -$${formatMoney(abs(breakdown.difference))} 🔴" else "FALTANTE: -$${formatMoney(abs(breakdown.difference))} 🔴"
        }

        val activeTransfers = transfers.filter { it.baseAmount > 0.0 }
        val activeExtras = extraDeductions.filter { it.amount > 0.0 || it.concept.isNotBlank() }
        val countedDenoms = denominations.filter { it.count > 0 && it.value > 0.0 }

        return buildString {
            appendLine("================================")
            appendLine(if (isEn) "       CASH CLOSING TICKET" else "     TICKET DE CIERRE DE CAJA")
            appendLine("================================")
            appendLine(if (isEn) "📅 Date: $date" else "📅 Fecha: $date")
            appendLine(if (isEn) "🕒 Shift: $shiftLabel" else "🕒 Turno: $shiftLabel")
            if (workerName.isNotBlank()) {
                appendLine(if (isEn) "👤 Worker: $workerName" else "👤 Dependiente: $workerName")
            }
            appendLine("--------------------------------")
            appendLine(
                if (isEn) "💰 *Total Sales:* $${formatMoney(breakdown.manualSales)}"
                else "💰 *Venta Total:* $${formatMoney(breakdown.manualSales)}"
            )
            appendLine()
            appendLine(if (isEn) "📉 *Deductions:*" else "📉 *Descuentos y Retiradas:*")
            val salaryWord = if (isEn) "Salary" else "Salario"
            if (breakdown.salaryPct > 0.0) {
                val pctStr = formatQtyForDisplay(breakdown.salaryPct)
                if (breakdown.salaryPctMode == "BASE") {
                    val pctOfSales = breakdown.manualSales * (breakdown.salaryPct / 100.0)
                    val detail = if (breakdown.salaryPctExtra > 0.005) {
                        if (isEn) {
                            "Base $${formatMoney(breakdown.salaryBase)} or $pctStr% sales: $${formatMoney(pctOfSales)}"
                        } else {
                            "Fijo $${formatMoney(breakdown.salaryBase)} o $pctStr% venta: $${formatMoney(pctOfSales)}"
                        }
                    } else {
                        if (isEn) {
                            "Base $${formatMoney(breakdown.salaryBase)}, $pctStr% sales: $${formatMoney(pctOfSales)} — within base"
                        } else {
                            "Fijo $${formatMoney(breakdown.salaryBase)}, $pctStr% venta: $${formatMoney(pctOfSales)} — no supera fijo"
                        }
                    }
                    appendLine("• $salaryWord: -$${formatMoney(breakdown.salary)} ($detail)")
                } else {
                    val modeDesc = if (isEn) "% sales" else "% venta"
                    val baseWord = if (isEn) "Base" else "Fijo"
                    appendLine(
                        "• $salaryWord: -$${formatMoney(breakdown.salary)} " +
                            "($baseWord $${formatMoney(breakdown.salaryBase)} + $pctStr$modeDesc: $${formatMoney(breakdown.salaryPctExtra)})"
                    )
                }
            } else {
                appendLine("• $salaryWord: -$${formatMoney(breakdown.salary)}")
            }
            appendLine(
                if (isEn) {
                    "• USD: -$${formatMoney(breakdown.usdTotalCalculated)} (${formatQtyForDisplay(breakdown.usdAmount)} USD × ${formatQtyForDisplay(breakdown.usdRate)})"
                } else {
                    "• Dólares: -$${formatMoney(breakdown.usdTotalCalculated)} (${formatQtyForDisplay(breakdown.usdAmount)} USD × ${formatQtyForDisplay(breakdown.usdRate)})"
                }
            )
            if (activeTransfers.isEmpty()) {
                appendLine(if (isEn) "• Transfers: -$0.00" else "• Transferencias: -$0.00")
            } else {
                activeTransfers.forEachIndexed { idx, t ->
                    val withPct = t.baseAmount + (t.baseAmount * (t.pct / 100.0))
                    val defaultTransfer = if (isEn) "Transfer #${idx + 1}" else "Transferencia #${idx + 1}"
                    val title = t.label.trim().ifEmpty { defaultTransfer }
                    if (t.pct > 0.0) {
                        val chargedLabel = if (isEn) "Charged" else "Cobrado"
                        appendLine("• $title: -$${formatMoney(t.baseAmount)} ($chargedLabel +${formatQtyForDisplay(t.pct)}%: $${formatMoney(withPct)})")
                    } else {
                        appendLine("• $title: -$${formatMoney(t.baseAmount)}")
                    }
                }
            }
            if (breakdown.adminAmount > 0.0 || breakdown.adminNote.isNotBlank()) {
                val note = breakdown.adminNote.trim().let { if (it.isNotEmpty()) " ($it)" else "" }
                val adminWord = if (isEn) "Admin" else "Administrador"
                appendLine("• $adminWord$note: -$${formatMoney(breakdown.adminAmount)}")
            }
            if (breakdown.rebateAmount > 0.0 || breakdown.rebateNote.isNotBlank()) {
                val note = breakdown.rebateNote.trim().let { if (it.isNotEmpty()) " ($it)" else "" }
                val rebateWord = if (isEn) "Rebate" else "Rebajar"
                appendLine("• $rebateWord$note: -$${formatMoney(breakdown.rebateAmount)}")
            }
            activeExtras.forEachIndexed { idx, extra ->
                val defaultExtra = if (isEn) "Other #${idx + 1}" else "Otro gasto #${idx + 1}"
                val concept = extra.concept.trim().ifEmpty { defaultExtra }
                appendLine("• $concept: -$${formatMoney(extra.amount)}")
            }
            appendLine(
                if (isEn) "*Total Deductions:* -$${formatMoney(breakdown.totalExpenses)}"
                else "*Total Descuentos:* -$${formatMoney(breakdown.totalExpenses)}"
            )
            appendLine("--------------------------------")
            appendLine(if (isEn) "💵 *BILL COUNT:*" else "💵 *CONTEO DE BILLETES:*")
            if (countedDenoms.isEmpty()) {
                appendLine(if (isEn) "• No bills recorded" else "• Sin billetes registrados")
            } else {
                countedDenoms.forEach { d ->
                    val sub = d.value * d.count
                    appendLine("• $${formatQtyForDisplay(d.value)} × ${d.count} = $${formatMoney(sub)}")
                }
            }
            appendLine(
                if (isEn) "*Total Counted:* $${formatMoney(breakdown.totalCounted)}"
                else "*Total Contado:* $${formatMoney(breakdown.totalCounted)}"
            )
            appendLine("--------------------------------")
            appendLine(
                if (isEn) "🧮 *Expected Cash:* $${formatMoney(breakdown.netExpected)}"
                else "🧮 *Efectivo Esperado:* $${formatMoney(breakdown.netExpected)}"
            )
            appendLine(
                if (isEn) "🧾 *Counted Cash:* $${formatMoney(breakdown.totalCounted)}"
                else "🧾 *Efectivo Contado:* $${formatMoney(breakdown.totalCounted)}"
            )
            appendLine("================================")
            appendLine(if (isEn) "📌 *STATUS:* $statusText" else "📌 *ESTADO:* $statusText")
            if (products.isNotEmpty()) {
                appendLine("--------------------------------")
                appendLine(
                    if (isEn) "📦 *PRODUCTS (Start | End | Sold):*"
                    else "📦 *PRODUCTOS (Ini | Fin | Vend):*"
                )
                products.forEach { prod ->
                    val iniText = prod.initialQty?.let { formatQtyForDisplay(it) } ?: "--"
                    val finText = prod.remainingQty?.let { formatQtyForDisplay(it) } ?: "--"
                    val vendText = formatQtyForDisplay(prod.qty)
                    if (isEn) {
                        appendLine("• ${prod.name}: Start $iniText | End $finText | Sold $vendText ($${formatMoney(prod.total)})")
                    } else {
                        appendLine("• ${prod.name}: Ini $iniText | Fin $finText | Vend $vendText ($${formatMoney(prod.total)})")
                    }
                }
            }
            append("================================")
        }
    }

    private fun buildSessionExportText(
        detail: SessionFullDetail,
        includeSalesDetail: Boolean
    ): String {
        val enMode = isEn
        val s = detail.session
        val effectiveSales = if (s.manualSales > 0.0) s.manualSales else detail.sales.sumOf { it.sale.total }
        val usdTotal = s.usdAmount * s.usdRate
        val transfersList = if (detail.transfers.isNotEmpty()) {
            detail.transfers
        } else if (s.transferBase > 0.0) {
            listOf(TransferEntity(sessionId = s.id, baseAmount = s.transferBase, pct = s.transferPct))
        } else {
            emptyList()
        }
        val totalTransferBase = transfersList.sumOf { it.baseAmount }
        val totalTransferWithPct = transfersList.sumOf { it.baseAmount + (it.baseAmount * (it.pct / 100.0)) }
        val totalExtras = detail.extraDeductions.sumOf { it.amount }
        val effectiveSalary = calculateEffectiveSalary(
            manualSales = effectiveSales,
            salaryBase = s.salary,
            salaryPct = s.salaryPct,
            salaryPctMode = s.salaryPctMode
        )
        val salaryPctExtra = effectiveSalary - s.salary

        val totalExpenses = effectiveSalary + usdTotal + totalTransferBase + s.adminAmount + s.rebateAmount + totalExtras
        val netExpected = effectiveSales - totalExpenses
        val totalCounted = detail.denominations.sumOf { it.value * it.count }
        val diff = totalCounted - netExpected
        val status = when {
            abs(diff) < 0.01 -> ReconciliationStatus.BALANCED
            diff > 0 -> ReconciliationStatus.SURPLUS
            else -> ReconciliationStatus.DEFICIT
        }

        val summary = BreakdownSummary(
            manualSales = effectiveSales,
            salaryBase = s.salary,
            salaryPct = s.salaryPct,
            salaryPctExtra = salaryPctExtra,
            salaryPctMode = s.salaryPctMode,
            salary = effectiveSalary,
            usdAmount = s.usdAmount,
            usdRate = s.usdRate,
            usdTotalCalculated = usdTotal,
            totalTransferBase = totalTransferBase,
            totalTransferWithPct = totalTransferWithPct,
            adminAmount = s.adminAmount,
            adminNote = s.adminNote,
            rebateAmount = s.rebateAmount,
            rebateNote = s.rebateNote,
            totalExtraDeductions = totalExtras,
            totalExpenses = totalExpenses,
            netExpected = netExpected,
            totalCounted = totalCounted,
            difference = diff,
            status = status
        )

        val stateMap = detail.productStates.associateBy { it.productName }
        val aggregatedProducts = buildAggregatedProducts(
            sales = detail.sales,
            catalogMap = emptyMap(),
            stateMap = stateMap,
            initialOverrides = emptyMap()
        )

        val baseTicket = formatClosingTicket(
            date = s.date,
            shift = s.shift,
            workerName = s.workerName,
            breakdown = summary,
            transfers = transfersList,
            extraDeductions = detail.extraDeductions,
            denominations = detail.denominations,
            products = aggregatedProducts,
            isEn = enMode
        )

        if (!includeSalesDetail) return baseTicket

        return buildString {
            appendLine(baseTicket)
            appendLine()
            appendLine(
                if (enMode) "🧾 *COMPLETED SALES (${detail.sales.size}):*"
                else "🧾 *VENTAS REALIZADAS (${detail.sales.size}):*"
            )
            if (detail.sales.isEmpty()) {
                appendLine(if (enMode) "• No sales recorded" else "• Sin ventas registradas")
            } else {
                detail.sales.forEachIndexed { idx, saleWithItems ->
                    appendLine("#${idx + 1} [${saleWithItems.sale.timestamp}] - $${formatMoney(saleWithItems.sale.total)}")
                    saleWithItems.items.forEach { item ->
                        appendLine("   - ${item.name} (${formatQtyForDisplay(item.qty)} × $${formatMoney(item.price)}) = $${formatMoney(item.total)}")
                    }
                }
            }
            append("================================")
        }
    }

    private fun buildAggregatedProducts(
        sales: List<SaleWithItems>,
        catalogMap: Map<String, ProductCatalogEntity>,
        stateMap: Map<String, SessionProductStateEntity>,
        initialOverrides: Map<String, String>
    ): List<AggregatedProductUi> {
        data class Acc(var qty: Double = 0.0, var lastPrice: Double = 0.0)
        val map = mutableMapOf<String, Acc>()

        sales.forEach { sale ->
            sale.items.forEach { item ->
                val key = item.name.trim().replace(Regex("\\s+"), " ").uppercase(Locale.getDefault())
                val acc = map.getOrPut(key) { Acc() }
                acc.qty += item.qty
                acc.lastPrice = item.price
            }
        }

        stateMap.values.forEach { state ->
            if (state.initialQty != null && !map.containsKey(state.productName)) {
                map[state.productName] = Acc(qty = 0.0, lastPrice = catalogMap[state.productName]?.price ?: 0.0)
            }
        }

        return map.keys.sorted().map { name ->
            val acc = map.getValue(name)
            val unitPrice = acc.lastPrice.takeIf { it > 0.0 } ?: catalogMap[name]?.price ?: 0.0
            val total = acc.qty * unitPrice
            val persistedState = stateMap[name]
            val overrideStr = initialOverrides[name]
            val initialInput = overrideStr ?: persistedState?.initialQty?.let { formatNumberInput(it) } ?: ""
            val initialQty = if (overrideStr != null) {
                overrideStr.toDoubleOrNull()
            } else {
                persistedState?.initialQty
            }
            val remainingQty = initialQty?.let { it - acc.qty }

            AggregatedProductUi(
                name = name,
                qty = acc.qty,
                unitPrice = unitPrice,
                total = total,
                isChecked = persistedState?.isChecked == true,
                initialQty = initialQty,
                initialQtyInput = initialInput,
                remainingQty = remainingQty
            )
        }
    }

    private fun buildBreakdownSummary(
        session: SessionEntity?,
        denominations: List<DenominationEntity>,
        transfers: List<TransferEntity>,
        extraDeductions: List<ExtraDeductionEntity>,
        inputs: LocalDraftInputs
    ): BreakdownSummary {
        val manualSalesInput = inputs.manualSalesInput ?: formatOptionalNumber(session?.manualSales ?: 0.0)
        val salaryInput = inputs.salaryInput ?: formatOptionalNumber(session?.salary ?: 0.0)
        val salaryPctInput = inputs.salaryPctInput ?: formatOptionalNumber(session?.salaryPct ?: 0.0)
        val salaryPctMode = inputs.salaryPctModeOverride ?: (session?.salaryPctMode ?: "SALES")
        val usdAmountInput = inputs.usdAmountInput ?: formatOptionalNumber(session?.usdAmount ?: 0.0)
        val usdRateInput = inputs.usdRateInput ?: formatOptionalNumber(session?.usdRate ?: 0.0)
        val adminAmountInput = inputs.adminAmountInput ?: formatOptionalNumber(session?.adminAmount ?: 0.0)
        val adminNoteInput = inputs.adminNoteInput ?: (session?.adminNote ?: "")
        val rebateAmountInput = inputs.rebateAmountInput ?: formatOptionalNumber(session?.rebateAmount ?: 0.0)
        val rebateNoteInput = inputs.rebateNoteInput ?: (session?.rebateNote ?: "")

        val manualSales = manualSalesInput.toDoubleOrNull() ?: 0.0
        val salaryBase = salaryInput.toDoubleOrNull() ?: 0.0
        val salaryPct = salaryPctInput.toDoubleOrNull() ?: 0.0
        val effectiveSalary = calculateEffectiveSalary(
            manualSales = manualSales,
            salaryBase = salaryBase,
            salaryPct = salaryPct,
            salaryPctMode = salaryPctMode
        )
        val salaryPctExtra = effectiveSalary - salaryBase

        val usdAmount = usdAmountInput.toDoubleOrNull() ?: 0.0
        val usdRate = usdRateInput.toDoubleOrNull() ?: 0.0
        val usdTotal = usdAmount * usdRate

        val adminAmount = adminAmountInput.toDoubleOrNull() ?: 0.0
        val rebateAmount = rebateAmountInput.toDoubleOrNull() ?: 0.0

        val totalTransferBase = transfers.sumOf { t ->
            val baseStr = inputs.transferBaseOverrides[t.id]
            baseStr?.toDoubleOrNull() ?: t.baseAmount
        }
        val totalTransferWithPct = transfers.sumOf { t ->
            val base = inputs.transferBaseOverrides[t.id]?.toDoubleOrNull() ?: t.baseAmount
            val pct = inputs.transferPctOverrides[t.id]?.toDoubleOrNull() ?: t.pct
            base + (base * (pct / 100.0))
        }
        val totalExtraDeductions = extraDeductions.sumOf { d ->
            inputs.extraAmountOverrides[d.id]?.toDoubleOrNull() ?: d.amount
        }

        val totalExpenses = effectiveSalary + usdTotal + totalTransferBase + adminAmount + rebateAmount + totalExtraDeductions
        val netExpected = manualSales - totalExpenses
        val totalCounted = denominations.sumOf { d ->
            val v = inputs.denomValueOverrides[d.id]?.toDoubleOrNull() ?: d.value
            val c = inputs.denomCountOverrides[d.id]?.toIntOrNull() ?: d.count
            v * c
        }
        val diff = totalCounted - netExpected

        val status = when {
            abs(diff) < 0.01 -> ReconciliationStatus.BALANCED
            diff > 0 -> ReconciliationStatus.SURPLUS
            else -> ReconciliationStatus.DEFICIT
        }

        return BreakdownSummary(
            manualSalesInput = manualSalesInput,
            salaryInput = salaryInput,
            salaryPctInput = salaryPctInput,
            salaryPctMode = salaryPctMode,
            usdAmountInput = usdAmountInput,
            usdRateInput = usdRateInput,
            adminAmountInput = adminAmountInput,
            adminNoteInput = adminNoteInput,
            rebateAmountInput = rebateAmountInput,
            rebateNoteInput = rebateNoteInput,
            manualSales = manualSales,
            salaryBase = salaryBase,
            salaryPct = salaryPct,
            salaryPctExtra = salaryPctExtra,
            salary = effectiveSalary,
            usdAmount = usdAmount,
            usdRate = usdRate,
            usdTotalCalculated = usdTotal,
            totalTransferBase = totalTransferBase,
            totalTransferWithPct = totalTransferWithPct,
            adminAmount = adminAmount,
            adminNote = adminNoteInput,
            rebateAmount = rebateAmount,
            rebateNote = rebateNoteInput,
            totalExtraDeductions = totalExtraDeductions,
            totalExpenses = totalExpenses,
            netExpected = netExpected,
            totalCounted = totalCounted,
            difference = diff,
            status = status
        )
    }

    private fun sanitizeDecimalInput(raw: String): String {
        val normalized = raw.replace(',', '.')
        val sb = StringBuilder()
        var hasDot = false
        for (c in normalized) {
            if (c.isDigit()) {
                sb.append(c)
            } else if (c == '.' && !hasDot) {
                hasDot = true
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun formatOptionalNumber(value: Double): String {
        return if (value == 0.0) "" else formatNumberInput(value)
    }

    private fun formatNumberInput(value: Double): String {
        return if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        }
    }
}

fun formatMoney(value: Double): String {
    return String.format(Locale.US, "%.2f", value)
}

fun formatQtyForDisplay(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}
