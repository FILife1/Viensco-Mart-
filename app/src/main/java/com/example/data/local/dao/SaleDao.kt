package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.example.data.local.entity.SaleEntity
import com.example.data.local.entity.SaleItemEntity
import com.example.data.local.entity.SaleStatus
import kotlinx.coroutines.flow.Flow

data class SaleWithItemsRelation(
    @Embedded val sale: SaleEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sale_id"
    )
    val items: List<SaleItemEntity>
)

data class TopSellerRow(
    val productId: Long,
    val productName: String,
    val totalQuantitySold: Int,
    val totalRevenueMinor: Long
)

@Dao
interface SaleDao {

    @Transaction
    @Query("SELECT * FROM sales ORDER BY created_at_epoch_ms DESC")
    fun observeAllSalesWithItems(): Flow<List<SaleWithItemsRelation>>

    @Transaction
    @Query("SELECT * FROM sales WHERE id = :saleId LIMIT 1")
    suspend fun getSaleWithItems(saleId: Long): SaleWithItemsRelation?

    @Query("SELECT * FROM sales WHERE id = :saleId LIMIT 1")
    suspend fun getSaleById(saleId: Long): SaleEntity?

    @Query("SELECT * FROM sale_items WHERE sale_id = :saleId")
    suspend fun getItemsForSale(saleId: Long): List<SaleItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSale(sale: SaleEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Query(
        """
        UPDATE sales
        SET status = :newStatus,
            void_or_refund_reason = :reason,
            approved_by_admin_id = :approvedByAdminId,
            updated_at_epoch_ms = :updatedAtEpochMs
        WHERE id = :saleId
        """
    )
    suspend fun updateSaleStatus(
        saleId: Long,
        newStatus: SaleStatus,
        reason: String,
        approvedByAdminId: Long,
        updatedAtEpochMs: Long
    )

    @Query(
        """
        SELECT COUNT(*) FROM sales
        WHERE status = 'COMPLETED'
          AND created_at_epoch_ms BETWEEN :startEpochMs AND :endEpochMs
        """
    )
    fun observeCompletedSalesCount(startEpochMs: Long, endEpochMs: Long): Flow<Int>

    @Query(
        """
        SELECT COALESCE(SUM(paid_minor - change_minor), 0) FROM sales
        WHERE status = 'COMPLETED'
          AND payment_method = 'CASH'
          AND created_at_epoch_ms BETWEEN :startEpochMs AND :endEpochMs
        """
    )
    fun observeCashSalesTotal(startEpochMs: Long, endEpochMs: Long): Flow<Long>

    @Query(
        """
        SELECT si.product_id AS productId,
               si.product_name_snapshot AS productName,
               SUM(si.quantity) AS totalQuantitySold,
               SUM(si.line_total_minor) AS totalRevenueMinor
        FROM sale_items si
        INNER JOIN sales s ON s.id = si.sale_id
        WHERE s.status = 'COMPLETED'
          AND s.created_at_epoch_ms BETWEEN :startEpochMs AND :endEpochMs
        GROUP BY si.product_id, si.product_name_snapshot
        ORDER BY totalQuantitySold DESC, totalRevenueMinor DESC
        LIMIT :limit
        """
    )
    fun observeTopSellers(
        startEpochMs: Long,
        endEpochMs: Long,
        limit: Int = 10
    ): Flow<List<TopSellerRow>>
}
