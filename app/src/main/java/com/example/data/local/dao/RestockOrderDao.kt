package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.RestockOrderEntity
import com.example.data.local.entity.RestockOrderStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface RestockOrderDao {

    @Query("SELECT * FROM restock_orders ORDER BY created_at_epoch_ms DESC")
    fun observeAll(): Flow<List<RestockOrderEntity>>

    @Query("SELECT DISTINCT product_id FROM restock_orders WHERE status IN ('DRAFT', 'ORDERED')")
    fun observeOpenRestockProductIds(): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM restock_orders WHERE product_id = :productId AND status IN ('DRAFT', 'ORDERED')")
    suspend fun countOpenOrdersForProduct(productId: Long): Int

    @Query("SELECT * FROM restock_orders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RestockOrderEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(order: RestockOrderEntity): Long

    @Query(
        """
        UPDATE restock_orders
        SET status = :status,
            updated_at_epoch_ms = :updatedAtEpochMs
        WHERE id = :orderId
        """
    )
    suspend fun updateStatus(
        orderId: Long,
        status: RestockOrderStatus,
        updatedAtEpochMs: Long
    )
}
