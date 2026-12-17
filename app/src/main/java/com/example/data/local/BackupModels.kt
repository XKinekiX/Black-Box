package com.example.data.local

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class BackupDatabase(
    val currentSession: BackupSession,
    val productCatalog: Map<String, Double> = emptyMap(),
    val history: List<BackupHistoryEntry> = emptyList()
)

@JsonClass(generateAdapter = true)
data class BackupSession(
    val id: Long,
    val date: String,
    val shift: String = "DÍA",
    val workerName: String = "",
    val sales: List<BackupSale> = emptyList(),
    val checkedProducts: Map<String, Boolean> = emptyMap(),
    val initialQuantities: Map<String, Double> = emptyMap(),
    val expenses: BackupExpenses = BackupExpenses(),
    val transfers: List<BackupTransfer> = emptyList(),
    val extraDeductions: List<BackupExtraDeduction> = emptyList(),
    val denominations: List<BackupDenomination> = emptyList()
)

@JsonClass(generateAdapter = true)
data class BackupSale(
    val id: Long,
    val timestamp: String,
    val items: List<BackupSaleItem> = emptyList(),
    val total: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class BackupSaleItem(
    val name: String,
    val qty: Double,
    val price: Double,
    val total: Double
)

@JsonClass(generateAdapter = true)
data class BackupExpenses(
    val manualSales: Double = 0.0,
    val salary: Double = 0.0,
    val salaryPct: Double = 0.0,
    val salaryPctMode: String = "SALES",
    val usdAmount: Double = 0.0,
    val usdRate: Double = 0.0,
    val transferBase: Double = 0.0,
    val transferPct: Double = 0.0,
    val adminAmount: Double = 0.0,
    val adminNote: String = "",
    val rebateAmount: Double = 0.0,
    val rebateNote: String = ""
)

@JsonClass(generateAdapter = true)
data class BackupTransfer(
    val label: String = "",
    val baseAmount: Double = 0.0,
    val pct: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class BackupExtraDeduction(
    val concept: String = "",
    val amount: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class BackupDenomination(
    val `val`: Double = 0.0,
    val count: Int = 0
)

@JsonClass(generateAdapter = true)
data class BackupHistoryEntry(
    val id: Long,
    val date: String,
    val shift: String = "DÍA",
    val workerName: String = "",
    val totalSales: Double = 0.0,
    val netExpected: Double = 0.0,
    val salesCount: Int = 0,
    val fullSession: BackupSession? = null
)
