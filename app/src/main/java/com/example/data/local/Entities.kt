package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val id: Long,
    val date: String,
    val shift: String = "DÍA",
    val workerName: String = "",
    val isCurrent: Boolean,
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
    val rebateNote: String = "",
    val totalSalesSnapshot: Double = 0.0,
    val netExpectedSnapshot: Double = 0.0,
    val salesCountSnapshot: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

data class SessionFullDetail(
    val session: SessionEntity,
    val sales: List<SaleWithItems>,
    val denominations: List<DenominationEntity>,
    val transfers: List<TransferEntity> = emptyList(),
    val extraDeductions: List<ExtraDeductionEntity> = emptyList(),
    val productStates: List<SessionProductStateEntity> = emptyList()
)

@Entity(
    tableName = "sales",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class SaleEntity(
    @PrimaryKey val id: Long,
    val sessionId: Long,
    val timestamp: String,
    val total: Double,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sale_items",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("saleId")]
)
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val name: String,
    val qty: Double,
    val price: Double,
    val total: Double
)

data class SaleWithItems(
    @Embedded val sale: SaleEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "saleId"
    )
    val items: List<SaleItemEntity>
)

@Entity(tableName = "product_catalog")
data class ProductCatalogEntity(
    @PrimaryKey val name: String,
    val price: Double
)

@Entity(
    tableName = "session_product_states",
    primaryKeys = ["sessionId", "productName"],
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class SessionProductStateEntity(
    val sessionId: Long,
    val productName: String,
    val isChecked: Boolean = false,
    val initialQty: Double? = null
)

@Entity(
    tableName = "denominations",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class DenominationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val sortOrder: Int,
    val value: Double,
    val count: Int
)

@Entity(
    tableName = "transfers",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val sortOrder: Int = 0,
    val label: String = "",
    val baseAmount: Double = 0.0,
    val pct: Double = 0.0
)

@Entity(
    tableName = "extra_deductions",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ExtraDeductionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val sortOrder: Int = 0,
    val concept: String = "",
    val amount: Double = 0.0
)
