package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.BackupDatabase
import com.example.data.local.BackupDenomination
import com.example.data.local.BackupExpenses
import com.example.data.local.BackupExtraDeduction
import com.example.data.local.BackupHistoryEntry
import com.example.data.local.BackupSale
import com.example.data.local.BackupSaleItem
import com.example.data.local.BackupSession
import com.example.data.local.BackupTransfer
import com.example.data.local.DenominationEntity
import com.example.data.local.ExtraDeductionEntity
import com.example.data.local.ProductCatalogEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.SaleWithItems
import com.example.data.local.SessionEntity
import com.example.data.local.SessionFullDetail
import com.example.data.local.SessionProductStateEntity
import com.example.data.local.TransferEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class SalesRepository(
    private val database: AppDatabase
) {
    private val dao = database.salesDao()
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val backupAdapter = moshi.adapter(BackupDatabase::class.java)

    val currentSession: Flow<SessionEntity?> = dao.observeCurrentSession()
    val archivedSessions: Flow<List<SessionEntity>> = dao.observeArchivedSessions()
    val catalog: Flow<List<ProductCatalogEntity>> = dao.observeCatalog()

    val currentSales: Flow<List<SaleWithItems>> = currentSession.flatMapLatest { session ->
        if (session == null) flowOf(emptyList()) else dao.observeSalesWithItems(session.id)
    }

    val currentProductStates: Flow<List<SessionProductStateEntity>> =
        currentSession.flatMapLatest { session ->
            if (session == null) flowOf(emptyList()) else dao.observeProductStates(session.id)
        }

    val currentDenominations: Flow<List<DenominationEntity>> =
        currentSession.flatMapLatest { session ->
            if (session == null) flowOf(emptyList()) else dao.observeDenominations(session.id)
        }

    val currentTransfers: Flow<List<TransferEntity>> =
        currentSession.flatMapLatest { session ->
            if (session == null) flowOf(emptyList()) else dao.observeTransfers(session.id)
        }

    val currentExtraDeductions: Flow<List<ExtraDeductionEntity>> =
        currentSession.flatMapLatest { session ->
            if (session == null) flowOf(emptyList()) else dao.observeExtraDeductions(session.id)
        }

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        val existingSession = dao.getCurrentSessionOnce()
        if (existingSession == null) {
            val sessionId = System.currentTimeMillis()
            val newSession = SessionEntity(
                id = sessionId,
                date = formatTodayDate(),
                shift = "DÍA",
                isCurrent = true
            )
            dao.insertSession(newSession)
            dao.insertDenominations(defaultDenominations(sessionId))
            dao.insertTransfer(TransferEntity(sessionId = sessionId, sortOrder = 0))
        } else if (dao.getTransfersOnce(existingSession.id).isEmpty()) {
            dao.insertTransfer(
                TransferEntity(
                    sessionId = existingSession.id,
                    sortOrder = 0,
                    baseAmount = existingSession.transferBase,
                    pct = existingSession.transferPct
                )
            )
        }
    }

    suspend fun updateSessionShift(session: SessionEntity, shift: String) = withContext(Dispatchers.IO) {
        val cleanShift = if (shift == "NOCHE") "NOCHE" else "DÍA"
        dao.updateSessionShiftById(session.id, cleanShift)
    }

    suspend fun updateSessionDate(sessionId: Long, rawDate: String) = withContext(Dispatchers.IO) {
        val cleanDate = rawDate.trim()
        if (cleanDate.isNotEmpty()) {
            dao.updateSessionDateById(sessionId, cleanDate)
        }
    }

    suspend fun updateSessionWorker(sessionId: Long, rawName: String) = withContext(Dispatchers.IO) {
        val cleanName = rawName.trim().replace(Regex("\\s+"), " ")
        dao.updateSessionWorkerById(sessionId, cleanName)
    }

    suspend fun commitSale(
        sessionId: Long,
        items: List<SaleItemDraft>
    ) = withContext(Dispatchers.IO) {
        val saleId = System.currentTimeMillis()
        val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val total = items.sumOf { it.qty * it.price }

        val sale = SaleEntity(
            id = saleId,
            sessionId = sessionId,
            timestamp = timeText,
            total = total
        )

        val normalizedItems = items.map { item ->
            val normalizedName = normalizeProductName(item.name).ifEmpty { "PRODUCTO" }
            item.copy(name = normalizedName)
        }

        val saleItems = normalizedItems.map { item ->
            SaleItemEntity(
                saleId = saleId,
                name = item.name,
                qty = item.qty,
                price = item.price,
                total = item.qty * item.price
            )
        }

        val catalogUpdates = normalizedItems.mapNotNull { item ->
            if (item.name.isNotBlank() && item.price > 0.0) {
                ProductCatalogEntity(
                    name = item.name,
                    price = item.price
                )
            } else {
                null
            }
        }

        dao.commitSaleTransaction(sale, saleItems, catalogUpdates)
    }

    suspend fun cancelSale(saleId: Long) = withContext(Dispatchers.IO) {
        dao.deleteSaleById(saleId)
    }

    suspend fun cancelSaleItem(
        saleId: Long,
        itemId: Long,
        qtyToRemove: Double? = null
    ) = withContext(Dispatchers.IO) {
        database.withTransaction {
            val item = dao.getSaleItemById(itemId) ?: return@withTransaction
            val removeQty = qtyToRemove ?: item.qty
            val remainingQty = item.qty - removeQty
            if (remainingQty > 0.0001) {
                dao.updateSaleItem(
                    item.copy(
                        qty = remainingQty,
                        total = remainingQty * item.price
                    )
                )
            } else {
                dao.deleteSaleItemById(itemId)
            }
            val remainingItems = dao.getSaleItemsForSaleOnce(saleId)
            if (remainingItems.isEmpty()) {
                dao.deleteSaleById(saleId)
            } else {
                dao.updateSaleTotalById(saleId, remainingItems.sumOf { it.total })
            }
        }
    }

    suspend fun upsertCatalogProduct(
        oldName: String?,
        newName: String,
        price: Double
    ) = withContext(Dispatchers.IO) {
        val cleanName = normalizeProductName(newName)
        if (cleanName.isEmpty()) return@withContext
        database.withTransaction {
            if (!oldName.isNullOrBlank() && oldName != cleanName) {
                dao.deleteCatalogItemByName(oldName)
            }
            dao.upsertCatalogItem(ProductCatalogEntity(name = cleanName, price = price))
        }
    }

    suspend fun deleteCatalogProduct(name: String) = withContext(Dispatchers.IO) {
        dao.deleteCatalogItemByName(name)
    }

    suspend fun toggleProductChecked(sessionId: Long, productName: String) = withContext(Dispatchers.IO) {
        val existing = dao.getProductState(sessionId, productName)
        val updated = existing?.copy(isChecked = !existing.isChecked)
            ?: SessionProductStateEntity(
                sessionId = sessionId,
                productName = productName,
                isChecked = true
            )
        dao.upsertProductState(updated)
    }

    suspend fun updateProductInitialQty(
        sessionId: Long,
        productName: String,
        initialQty: Double?
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getProductState(sessionId, productName)
        val updated = existing?.copy(initialQty = initialQty)
            ?: SessionProductStateEntity(
                sessionId = sessionId,
                productName = productName,
                isChecked = false,
                initialQty = initialQty
            )
        dao.upsertProductState(updated)
    }

    suspend fun updateSessionExpenses(
        session: SessionEntity,
        manualSales: Double,
        salary: Double,
        salaryPct: Double = session.salaryPct,
        salaryPctMode: String = session.salaryPctMode,
        usdAmount: Double,
        usdRate: Double,
        adminAmount: Double = session.adminAmount,
        adminNote: String = session.adminNote,
        rebateAmount: Double = session.rebateAmount,
        rebateNote: String = session.rebateNote
    ) = withContext(Dispatchers.IO) {
        val cleanMode = if (salaryPctMode == "BASE") "BASE" else "SALES"
        dao.updateSessionExpensesById(
            sessionId = session.id,
            manualSales = manualSales,
            salary = salary,
            salaryPct = salaryPct,
            salaryPctMode = cleanMode,
            usdAmount = usdAmount,
            usdRate = usdRate,
            adminAmount = adminAmount,
            adminNote = adminNote,
            rebateAmount = rebateAmount,
            rebateNote = rebateNote
        )
    }

    suspend fun addTransfer(sessionId: Long): Long = withContext(Dispatchers.IO) {
        val maxOrder = dao.getMaxTransferSortOrder(sessionId) ?: -1
        dao.insertTransfer(
            TransferEntity(
                sessionId = sessionId,
                sortOrder = maxOrder + 1
            )
        )
    }

    suspend fun updateTransfer(transfer: TransferEntity) = withContext(Dispatchers.IO) {
        dao.updateTransfer(transfer)
    }

    suspend fun removeTransfer(transferId: Long) = withContext(Dispatchers.IO) {
        dao.deleteTransferById(transferId)
    }

    suspend fun addExtraDeduction(sessionId: Long): Long = withContext(Dispatchers.IO) {
        val maxOrder = dao.getMaxExtraDeductionSortOrder(sessionId) ?: -1
        dao.insertExtraDeduction(
            ExtraDeductionEntity(
                sessionId = sessionId,
                sortOrder = maxOrder + 1
            )
        )
    }

    suspend fun updateExtraDeduction(deduction: ExtraDeductionEntity) = withContext(Dispatchers.IO) {
        dao.updateExtraDeduction(deduction)
    }

    suspend fun removeExtraDeduction(deductionId: Long) = withContext(Dispatchers.IO) {
        dao.deleteExtraDeductionById(deductionId)
    }

    suspend fun addDenominationAtStart(sessionId: Long) = withContext(Dispatchers.IO) {
        val minOrder = dao.getMinDenominationSortOrder(sessionId) ?: 0
        dao.insertDenomination(
            DenominationEntity(
                sessionId = sessionId,
                sortOrder = minOrder - 1,
                value = 0.0,
                count = 0
            )
        )
    }

    suspend fun updateDenomination(denomination: DenominationEntity) = withContext(Dispatchers.IO) {
        dao.updateDenomination(denomination)
    }

    suspend fun removeDenomination(denominationId: Long) = withContext(Dispatchers.IO) {
        dao.deleteDenominationById(denominationId)
    }

    suspend fun getSessionDetail(sessionId: Long): SessionFullDetail? = withContext(Dispatchers.IO) {
        val session = dao.getSessionById(sessionId) ?: return@withContext null
        SessionFullDetail(
            session = session,
            sales = dao.getSalesWithItemsOnce(session.id),
            denominations = dao.getDenominationsOnce(session.id),
            transfers = dao.getTransfersOnce(session.id),
            extraDeductions = dao.getExtraDeductionsOnce(session.id),
            productStates = dao.getProductStatesOnce(session.id)
        )
    }

    suspend fun getAllSessionsDetails(): List<SessionFullDetail> = withContext(Dispatchers.IO) {
        val current = dao.getCurrentSessionOnce()
        val archived = dao.getArchivedSessionsOnce()
        val allSessions = listOfNotNull(current) + archived
        allSessions.map { session ->
            SessionFullDetail(
                session = session,
                sales = dao.getSalesWithItemsOnce(session.id),
                denominations = dao.getDenominationsOnce(session.id),
                transfers = dao.getTransfersOnce(session.id),
                extraDeductions = dao.getExtraDeductionsOnce(session.id),
                productStates = dao.getProductStatesOnce(session.id)
            )
        }
    }

    suspend fun deleteArchivedSession(sessionId: Long): Boolean = withContext(Dispatchers.IO) {
        database.withTransaction {
            dao.deleteArchivedSessionById(sessionId) > 0
        }
    }

    suspend fun startNewSession(nextShift: String = "DÍA") = withContext(Dispatchers.IO) {
        database.withTransaction {
            val current = dao.getCurrentSessionOnce()
            if (current != null) {
                val sales = dao.getSalesWithItemsOnce(current.id)
                val transfers = dao.getTransfersOnce(current.id)
                val extraDeductions = dao.getExtraDeductionsOnce(current.id)

                val salesSum = sales.sumOf { it.sale.total }
                val effectiveTotalSales = if (current.manualSales > 0.0) current.manualSales else salesSum
                val transfersBase = if (transfers.isNotEmpty()) {
                    transfers.sumOf { it.baseAmount }
                } else {
                    current.transferBase
                }
                val extraTotal = extraDeductions.sumOf { it.amount }
                val effectiveSalary = calculateEffectiveSalary(
                    manualSales = effectiveTotalSales,
                    salaryBase = current.salary,
                    salaryPct = current.salaryPct,
                    salaryPctMode = current.salaryPctMode
                )
                val totalExp = effectiveSalary +
                    (current.usdAmount * current.usdRate) +
                    transfersBase +
                    current.adminAmount +
                    current.rebateAmount +
                    extraTotal
                val netExpected = effectiveTotalSales - totalExp
                dao.updateSession(
                    current.copy(
                        isCurrent = false,
                        manualSales = effectiveTotalSales,
                        transferBase = transfersBase,
                        totalSalesSnapshot = effectiveTotalSales,
                        netExpectedSnapshot = netExpected,
                        salesCountSnapshot = sales.size
                    )
                )
            }

            val nextId = maxOf(System.currentTimeMillis(), (current?.id ?: 0L) + 1L)
            val cleanShift = if (nextShift == "NOCHE") "NOCHE" else "DÍA"
            dao.insertSession(
                SessionEntity(
                    id = nextId,
                    date = formatTodayDate(),
                    shift = cleanShift,
                    isCurrent = true
                )
            )
            dao.insertDenominations(defaultDenominations(nextId))
            dao.insertTransfer(TransferEntity(sessionId = nextId, sortOrder = 0))
        }
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val current = dao.getCurrentSessionOnce() ?: SessionEntity(
            id = System.currentTimeMillis(),
            date = formatTodayDate(),
            shift = "DÍA",
            isCurrent = true
        )
        val catalogItems = dao.getCatalogOnce()
        val archived = dao.getArchivedSessionsOnce()

        val backup = BackupDatabase(
            currentSession = buildBackupSession(current),
            productCatalog = catalogItems.filter { it.price > 0.0 }.associate { it.name to it.price },
            history = archived.map { archivedSession ->
                val sessionBackup = buildBackupSession(archivedSession)
                val transfersBase = if (sessionBackup.transfers.isNotEmpty()) {
                    sessionBackup.transfers.sumOf { it.baseAmount }
                } else {
                    archivedSession.transferBase
                }
                val extraTotal = sessionBackup.extraDeductions.sumOf { it.amount }
                val totalSales = archivedSession.totalSalesSnapshot.takeIf { it > 0.0 }
                    ?: archivedSession.manualSales
                val effectiveSalary = calculateEffectiveSalary(
                    manualSales = totalSales,
                    salaryBase = archivedSession.salary,
                    salaryPct = archivedSession.salaryPct,
                    salaryPctMode = archivedSession.salaryPctMode
                )
                val totalExp = effectiveSalary +
                    (archivedSession.usdAmount * archivedSession.usdRate) +
                    transfersBase +
                    archivedSession.adminAmount +
                    archivedSession.rebateAmount +
                    extraTotal
                BackupHistoryEntry(
                    id = archivedSession.id,
                    date = archivedSession.date,
                    shift = archivedSession.shift,
                    workerName = archivedSession.workerName,
                    totalSales = totalSales,
                    netExpected = totalSales - totalExp,
                    salesCount = sessionBackup.sales.size,
                    fullSession = sessionBackup
                )
            }
        )
        backupAdapter.indent("  ").toJson(backup)
    }

    suspend fun importBackupJson(json: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = backupAdapter.fromJson(json)
                ?: throw IllegalArgumentException("El archivo no contiene un formato válido.")

            database.withTransaction {
                dao.deleteAllSessions()
                dao.deleteAllCatalog()

                val catalogEntities = parsed.productCatalog.entries
                    .mapNotNull { (rawName, price) ->
                        val name = rawName.trim().uppercase(Locale.getDefault())
                        if (name.isBlank()) null else ProductCatalogEntity(name = name, price = price)
                    }
                    .distinctBy { it.name }
                if (catalogEntities.isNotEmpty()) {
                    dao.upsertCatalogItems(catalogEntities)
                }

                insertBackupSession(parsed.currentSession, isCurrent = true, snapshot = null)

                parsed.history.forEachIndexed { index, historyEntry ->
                    val full = historyEntry.fullSession ?: BackupSession(
                        id = historyEntry.id,
                        date = historyEntry.date,
                        shift = historyEntry.shift,
                        workerName = historyEntry.workerName,
                        expenses = BackupExpenses(manualSales = historyEntry.totalSales)
                    )
                    val safeId = if (full.id == parsed.currentSession.id) full.id + index + 1 else full.id
                    insertBackupSession(
                        backupSession = full.copy(id = safeId),
                        isCurrent = false,
                        snapshot = Triple(
                            historyEntry.totalSales,
                            historyEntry.netExpected,
                            historyEntry.salesCount
                        )
                    )
                }
            }
        }
    }

    private suspend fun buildBackupSession(session: SessionEntity): BackupSession {
        val sales = dao.getSalesWithItemsOnce(session.id)
        val states = dao.getProductStatesOnce(session.id)
        val denoms = dao.getDenominationsOnce(session.id)
        val transfers = dao.getTransfersOnce(session.id)
        val extraDeductions = dao.getExtraDeductionsOnce(session.id)

        val totalTransferBase = if (transfers.isNotEmpty()) {
            transfers.sumOf { it.baseAmount }
        } else {
            session.transferBase
        }

        return BackupSession(
            id = session.id,
            date = session.date,
            shift = session.shift,
            workerName = session.workerName,
            sales = sales.map { saleWithItems ->
                BackupSale(
                    id = saleWithItems.sale.id,
                    timestamp = saleWithItems.sale.timestamp,
                    items = saleWithItems.items.map { item ->
                        BackupSaleItem(
                            name = item.name,
                            qty = item.qty,
                            price = item.price,
                            total = item.total
                        )
                    },
                    total = saleWithItems.sale.total
                )
            },
            checkedProducts = states.filter { it.isChecked }.associate { it.productName to true },
            initialQuantities = states.mapNotNull { st ->
                st.initialQty?.let { st.productName to it }
            }.toMap(),
            expenses = BackupExpenses(
                manualSales = session.manualSales,
                salary = session.salary,
                salaryPct = session.salaryPct,
                salaryPctMode = session.salaryPctMode,
                usdAmount = session.usdAmount,
                usdRate = session.usdRate,
                transferBase = totalTransferBase,
                transferPct = transfers.firstOrNull()?.pct ?: session.transferPct,
                adminAmount = session.adminAmount,
                adminNote = session.adminNote,
                rebateAmount = session.rebateAmount,
                rebateNote = session.rebateNote
            ),
            transfers = transfers.map { t ->
                BackupTransfer(
                    label = t.label,
                    baseAmount = t.baseAmount,
                    pct = t.pct
                )
            },
            extraDeductions = extraDeductions.map { d ->
                BackupExtraDeduction(
                    concept = d.concept,
                    amount = d.amount
                )
            },
            denominations = denoms.map { BackupDenomination(`val` = it.value, count = it.count) }
        )
    }

    private suspend fun insertBackupSession(
        backupSession: BackupSession,
        isCurrent: Boolean,
        snapshot: Triple<Double, Double, Int>?
    ) {
        val sessionId = backupSession.id
        val exp = backupSession.expenses
        val cleanShift = if (backupSession.shift == "NOCHE") "NOCHE" else "DÍA"

        val transfersToInsert = if (backupSession.transfers.isNotEmpty()) {
            backupSession.transfers.mapIndexed { idx, t ->
                TransferEntity(
                    sessionId = sessionId,
                    sortOrder = idx,
                    label = t.label,
                    baseAmount = t.baseAmount,
                    pct = t.pct
                )
            }
        } else {
            listOf(
                TransferEntity(
                    sessionId = sessionId,
                    sortOrder = 0,
                    baseAmount = exp.transferBase,
                    pct = exp.transferPct
                )
            )
        }

        val extraToInsert = backupSession.extraDeductions.mapIndexed { idx, d ->
            ExtraDeductionEntity(
                sessionId = sessionId,
                sortOrder = idx,
                concept = d.concept,
                amount = d.amount
            )
        }

        val totalTransferBase = transfersToInsert.sumOf { it.baseAmount }
        val totalExtra = extraToInsert.sumOf { it.amount }
        val effectiveSales = snapshot?.first?.takeIf { it > 0.0 }
            ?: exp.manualSales.takeIf { it > 0.0 }
            ?: backupSession.sales.sumOf { it.total }
        val cleanSalaryMode = if (exp.salaryPctMode == "BASE") "BASE" else "SALES"
        val effectiveSalary = calculateEffectiveSalary(
            manualSales = effectiveSales,
            salaryBase = exp.salary,
            salaryPct = exp.salaryPct,
            salaryPctMode = cleanSalaryMode
        )
        val totalExp = effectiveSalary +
            (exp.usdAmount * exp.usdRate) +
            totalTransferBase +
            exp.adminAmount +
            exp.rebateAmount +
            totalExtra

        val sessionEntity = SessionEntity(
            id = sessionId,
            date = backupSession.date,
            shift = cleanShift,
            workerName = backupSession.workerName.trim(),
            isCurrent = isCurrent,
            manualSales = exp.manualSales,
            salary = exp.salary,
            salaryPct = exp.salaryPct,
            salaryPctMode = cleanSalaryMode,
            usdAmount = exp.usdAmount,
            usdRate = exp.usdRate,
            transferBase = totalTransferBase,
            transferPct = exp.transferPct,
            adminAmount = exp.adminAmount,
            adminNote = exp.adminNote,
            rebateAmount = exp.rebateAmount,
            rebateNote = exp.rebateNote,
            totalSalesSnapshot = snapshot?.first ?: exp.manualSales,
            netExpectedSnapshot = snapshot?.second ?: (exp.manualSales - totalExp),
            salesCountSnapshot = snapshot?.third ?: backupSession.sales.size,
            createdAt = sessionId
        )
        dao.insertSession(sessionEntity)

        backupSession.sales.forEachIndexed { idx, sale ->
            val uniqueSaleId = sale.id + idx
            dao.insertSale(
                SaleEntity(
                    id = uniqueSaleId,
                    sessionId = sessionId,
                    timestamp = sale.timestamp,
                    total = sale.total,
                    createdAt = sale.id
                )
            )
            dao.insertSaleItems(
                sale.items.map { item ->
                    SaleItemEntity(
                        saleId = uniqueSaleId,
                        name = item.name.trim().uppercase(Locale.getDefault()),
                        qty = item.qty,
                        price = item.price,
                        total = item.total
                    )
                }
            )
        }

        val allProductNames = (backupSession.checkedProducts.filterValues { it }.keys +
            backupSession.initialQuantities.keys).distinct()
        allProductNames.forEach { name ->
            dao.upsertProductState(
                SessionProductStateEntity(
                    sessionId = sessionId,
                    productName = name,
                    isChecked = backupSession.checkedProducts[name] == true,
                    initialQty = backupSession.initialQuantities[name]
                )
            )
        }

        dao.insertTransfers(transfersToInsert)
        if (extraToInsert.isNotEmpty()) {
            dao.insertExtraDeductions(extraToInsert)
        }

        val denoms = if (backupSession.denominations.isEmpty()) {
            defaultDenominations(sessionId)
        } else {
            backupSession.denominations.mapIndexed { idx, denom ->
                DenominationEntity(
                    sessionId = sessionId,
                    sortOrder = idx,
                    value = denom.`val`,
                    count = denom.count
                )
            }
        }
        dao.insertDenominations(denoms)
    }

    private fun defaultDenominations(sessionId: Long): List<DenominationEntity> {
        val values = listOf(1000.0, 500.0, 200.0, 100.0, 50.0, 20.0, 10.0, 5.0)
        return values.mapIndexed { idx, value ->
            DenominationEntity(
                sessionId = sessionId,
                sortOrder = idx,
                value = value,
                count = 0
            )
        }
    }

    private fun normalizeProductName(raw: String): String {
        return raw.trim().replace(Regex("\\s+"), " ").uppercase(Locale.getDefault())
    }

    private fun formatTodayDate(): String {
        return SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
    }
}

fun calculateEffectiveSalary(
    manualSales: Double,
    salaryBase: Double,
    salaryPct: Double,
    salaryPctMode: String
): Double {
    if (salaryPct <= 0.0) return salaryBase
    val salesPctAmount = manualSales * (salaryPct / 100.0)
    return if (salaryPctMode == "BASE") {
        maxOf(salaryBase, salesPctAmount)
    } else {
        salaryBase + salesPctAmount
    }
}

data class SaleItemDraft(
    val name: String,
    val qty: Double,
    val price: Double
)
