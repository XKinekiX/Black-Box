package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SalesDao {

    @Query("SELECT * FROM sessions WHERE isCurrent = 1 LIMIT 1")
    fun observeCurrentSession(): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE isCurrent = 1 LIMIT 1")
    suspend fun getCurrentSessionOnce(): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE isCurrent = 0 ORDER BY createdAt DESC")
    fun observeArchivedSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE isCurrent = 0 ORDER BY createdAt DESC")
    suspend fun getArchivedSessionsOnce(): List<SessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity)

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query("UPDATE sessions SET shift = :shift WHERE id = :sessionId")
    suspend fun updateSessionShiftById(sessionId: Long, shift: String)

    @Query("UPDATE sessions SET date = :date WHERE id = :sessionId")
    suspend fun updateSessionDateById(sessionId: Long, date: String)

    @Query("UPDATE sessions SET workerName = :workerName WHERE id = :sessionId")
    suspend fun updateSessionWorkerById(sessionId: Long, workerName: String)

    @Query(
        """
        UPDATE sessions SET
            manualSales = :manualSales,
            salary = :salary,
            salaryPct = :salaryPct,
            salaryPctMode = :salaryPctMode,
            usdAmount = :usdAmount,
            usdRate = :usdRate,
            adminAmount = :adminAmount,
            adminNote = :adminNote,
            rebateAmount = :rebateAmount,
            rebateNote = :rebateNote
        WHERE id = :sessionId
        """
    )
    suspend fun updateSessionExpensesById(
        sessionId: Long,
        manualSales: Double,
        salary: Double,
        salaryPct: Double,
        salaryPctMode: String,
        usdAmount: Double,
        usdRate: Double,
        adminAmount: Double,
        adminNote: String,
        rebateAmount: Double,
        rebateNote: String
    )

    @Query("DELETE FROM sessions WHERE id = :sessionId AND isCurrent = 0")
    suspend fun deleteArchivedSessionById(sessionId: Long): Int

    @Query("DELETE FROM sessions")
    suspend fun deleteAllSessions()

    @Transaction
    @Query("SELECT * FROM sales WHERE sessionId = :sessionId ORDER BY createdAt ASC, id ASC")
    fun observeSalesWithItems(sessionId: Long): Flow<List<SaleWithItems>>

    @Transaction
    @Query("SELECT * FROM sales WHERE sessionId = :sessionId ORDER BY createdAt ASC, id ASC")
    suspend fun getSalesWithItemsOnce(sessionId: Long): List<SaleWithItems>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSale(sale: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Query("SELECT * FROM sale_items WHERE id = :itemId LIMIT 1")
    suspend fun getSaleItemById(itemId: Long): SaleItemEntity?

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun getSaleItemsForSaleOnce(saleId: Long): List<SaleItemEntity>

    @Update
    suspend fun updateSaleItem(item: SaleItemEntity)

    @Query("DELETE FROM sale_items WHERE id = :itemId")
    suspend fun deleteSaleItemById(itemId: Long)

    @Query("UPDATE sales SET total = :total WHERE id = :saleId")
    suspend fun updateSaleTotalById(saleId: Long, total: Double)

    @Query("DELETE FROM sales WHERE id = :saleId")
    suspend fun deleteSaleById(saleId: Long)

    @Query("SELECT * FROM product_catalog ORDER BY name ASC")
    fun observeCatalog(): Flow<List<ProductCatalogEntity>>

    @Query("SELECT * FROM product_catalog ORDER BY name ASC")
    suspend fun getCatalogOnce(): List<ProductCatalogEntity>

    @Query("SELECT * FROM product_catalog WHERE name = :name LIMIT 1")
    suspend fun getCatalogItemByName(name: String): ProductCatalogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogItem(item: ProductCatalogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogItems(items: List<ProductCatalogEntity>)

    @Query("DELETE FROM product_catalog WHERE name = :name")
    suspend fun deleteCatalogItemByName(name: String)

    @Query("DELETE FROM product_catalog")
    suspend fun deleteAllCatalog()

    @Query("SELECT * FROM session_product_states WHERE sessionId = :sessionId")
    fun observeProductStates(sessionId: Long): Flow<List<SessionProductStateEntity>>

    @Query("SELECT * FROM session_product_states WHERE sessionId = :sessionId")
    suspend fun getProductStatesOnce(sessionId: Long): List<SessionProductStateEntity>

    @Query("SELECT * FROM session_product_states WHERE sessionId = :sessionId AND productName = :productName LIMIT 1")
    suspend fun getProductState(sessionId: Long, productName: String): SessionProductStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProductState(state: SessionProductStateEntity)

    @Query("SELECT * FROM denominations WHERE sessionId = :sessionId ORDER BY sortOrder ASC, id ASC")
    fun observeDenominations(sessionId: Long): Flow<List<DenominationEntity>>

    @Query("SELECT * FROM denominations WHERE sessionId = :sessionId ORDER BY sortOrder ASC, id ASC")
    suspend fun getDenominationsOnce(sessionId: Long): List<DenominationEntity>

    @Query("SELECT MIN(sortOrder) FROM denominations WHERE sessionId = :sessionId")
    suspend fun getMinDenominationSortOrder(sessionId: Long): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDenomination(denomination: DenominationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDenominations(denominations: List<DenominationEntity>)

    @Update
    suspend fun updateDenomination(denomination: DenominationEntity)

    @Query("DELETE FROM denominations WHERE id = :denominationId")
    suspend fun deleteDenominationById(denominationId: Long)

    @Query("SELECT * FROM transfers WHERE sessionId = :sessionId ORDER BY sortOrder ASC, id ASC")
    fun observeTransfers(sessionId: Long): Flow<List<TransferEntity>>

    @Query("SELECT * FROM transfers WHERE sessionId = :sessionId ORDER BY sortOrder ASC, id ASC")
    suspend fun getTransfersOnce(sessionId: Long): List<TransferEntity>

    @Query("SELECT MAX(sortOrder) FROM transfers WHERE sessionId = :sessionId")
    suspend fun getMaxTransferSortOrder(sessionId: Long): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransfer(transfer: TransferEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransfers(transfers: List<TransferEntity>)

    @Update
    suspend fun updateTransfer(transfer: TransferEntity)

    @Query("DELETE FROM transfers WHERE id = :transferId")
    suspend fun deleteTransferById(transferId: Long)

    @Query("SELECT * FROM extra_deductions WHERE sessionId = :sessionId ORDER BY sortOrder ASC, id ASC")
    fun observeExtraDeductions(sessionId: Long): Flow<List<ExtraDeductionEntity>>

    @Query("SELECT * FROM extra_deductions WHERE sessionId = :sessionId ORDER BY sortOrder ASC, id ASC")
    suspend fun getExtraDeductionsOnce(sessionId: Long): List<ExtraDeductionEntity>

    @Query("SELECT MAX(sortOrder) FROM extra_deductions WHERE sessionId = :sessionId")
    suspend fun getMaxExtraDeductionSortOrder(sessionId: Long): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExtraDeduction(deduction: ExtraDeductionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExtraDeductions(deductions: List<ExtraDeductionEntity>)

    @Update
    suspend fun updateExtraDeduction(deduction: ExtraDeductionEntity)

    @Query("DELETE FROM extra_deductions WHERE id = :deductionId")
    suspend fun deleteExtraDeductionById(deductionId: Long)

    @Transaction
    suspend fun commitSaleTransaction(
        sale: SaleEntity,
        items: List<SaleItemEntity>,
        catalogUpdates: List<ProductCatalogEntity>
    ) {
        insertSale(sale)
        insertSaleItems(items)
        if (catalogUpdates.isNotEmpty()) {
            upsertCatalogItems(catalogUpdates)
        }
    }
}
