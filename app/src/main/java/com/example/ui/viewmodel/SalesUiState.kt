package com.example.ui.viewmodel

import com.example.data.license.LicenseStatus
import com.example.data.local.DenominationEntity
import com.example.data.local.ExtraDeductionEntity
import com.example.data.local.ProductCatalogEntity
import com.example.data.local.SaleWithItems
import com.example.data.local.SessionEntity
import com.example.data.local.SessionFullDetail
import com.example.data.local.TransferEntity

enum class SalesTab(val title: String) {
    SELL("Vender"),
    SOLD("Vendidos"),
    BREAKDOWN("Desglose")
}

data class CartLineItem(
    val id: Long,
    val name: String = "",
    val qtyInput: String = "1",
    val priceInput: String = "",
    val priceAutoFilled: Boolean = false
) {
    val qty: Double get() = qtyInput.toDoubleOrNull() ?: 0.0
    val price: Double get() = priceInput.toDoubleOrNull() ?: 0.0
    val subtotal: Double get() = qty * price
}

data class AggregatedProductUi(
    val name: String,
    val qty: Double,
    val unitPrice: Double,
    val total: Double,
    val isChecked: Boolean,
    val initialQty: Double? = null,
    val initialQtyInput: String = "",
    val remainingQty: Double? = null
)

enum class ReconciliationStatus {
    BALANCED,
    SURPLUS,
    DEFICIT
}

data class BreakdownSummary(
    val manualSalesInput: String = "",
    val salaryInput: String = "",
    val salaryPctInput: String = "",
    val salaryPctMode: String = "SALES",
    val usdAmountInput: String = "",
    val usdRateInput: String = "",
    val adminAmountInput: String = "",
    val adminNoteInput: String = "",
    val rebateAmountInput: String = "",
    val rebateNoteInput: String = "",
    val manualSales: Double = 0.0,
    val salaryBase: Double = 0.0,
    val salaryPct: Double = 0.0,
    val salaryPctExtra: Double = 0.0,
    val salary: Double = 0.0,
    val usdAmount: Double = 0.0,
    val usdRate: Double = 0.0,
    val usdTotalCalculated: Double = 0.0,
    val totalTransferBase: Double = 0.0,
    val totalTransferWithPct: Double = 0.0,
    val adminAmount: Double = 0.0,
    val adminNote: String = "",
    val rebateAmount: Double = 0.0,
    val rebateNote: String = "",
    val totalExtraDeductions: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val netExpected: Double = 0.0,
    val totalCounted: Double = 0.0,
    val difference: Double = 0.0,
    val status: ReconciliationStatus = ReconciliationStatus.BALANCED
)

data class SalesUiState(
    val isLoading: Boolean = true,
    val isDarkTheme: Boolean = true,
    val language: String = "es",
    val uiScale: Float = 1.0f,
    val licenseStatus: LicenseStatus = LicenseStatus(),
    val selectedTab: SalesTab = SalesTab.SELL,
    val currentSession: SessionEntity? = null,
    val activeShift: String = "DÍA",
    val activeDate: String = "",
    val activeWorkerName: String = "",
    val activeCart: List<CartLineItem> = emptyList(),
    val cashGivenInput: String = "",
    val cartTotal: Double = 0.0,
    val changeDiff: Double? = null,
    val catalog: List<ProductCatalogEntity> = emptyList(),
    val sales: List<SaleWithItems> = emptyList(),
    val expandedSaleIds: Set<Long> = emptySet(),
    val dayTotalSales: Double = 0.0,
    val inventorySearchQuery: String = "",
    val aggregatedProducts: List<AggregatedProductUi> = emptyList(),
    val allAggregatedProducts: List<AggregatedProductUi> = emptyList(),
    val totalAggregatedCount: Int = 0,
    val checkedAggregatedCount: Int = 0,
    val denominations: List<DenominationEntity> = emptyList(),
    val transfers: List<TransferEntity> = emptyList(),
    val extraDeductions: List<ExtraDeductionEntity> = emptyList(),
    val breakdown: BreakdownSummary = BreakdownSummary(),
    val archivedSessions: List<SessionEntity> = emptyList(),
    val showAdminModal: Boolean = false,
    val showCatalogModal: Boolean = false,
    val selectedHistoryDetail: SessionFullDetail? = null
)
