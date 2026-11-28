package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.ProductEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {

    @Query("SELECT * FROM products WHERE is_deleted = 0 ORDER BY name ASC")
    fun observeActiveProducts(): Flow<List<ProductEntity>>

    @Query(
        """
        SELECT * FROM products
        WHERE is_deleted = 0
          AND (name LIKE '%' || :query || '%'
               OR sku LIKE '%' || :query || '%'
               OR barcode LIKE '%' || :query || '%'
               OR category LIKE '%' || :query || '%')
        ORDER BY name ASC
        """
    )
    fun searchActiveProducts(query: String): Flow<List<ProductEntity>>

    @Query(
        """
        SELECT * FROM products
        WHERE is_deleted = 0
          AND (name LIKE '%' || :query || '%'
               OR sku LIKE '%' || :query || '%')
        ORDER BY name ASC
        """
    )
    fun searchProductsByNameOrSku(query: String): Flow<List<ProductEntity>>

    @Query(
        """
        SELECT * FROM products
        WHERE is_deleted = 0
          AND low_stock_threshold > 0
          AND stock_qty < low_stock_threshold
        ORDER BY stock_qty ASC, name ASC
        """
    )
    fun observeLowStockProducts(): Flow<List<ProductEntity>>

    @Query(
        """
        SELECT * FROM products
        WHERE is_deleted = 0
          AND low_stock_threshold > 0
          AND stock_qty < low_stock_threshold
        ORDER BY stock_qty ASC, name ASC
        """
    )
    suspend fun getLowStockProductsOnce(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE is_deleted = 0 AND barcode = :barcode LIMIT 1")
    suspend fun getActiveByBarcode(barcode: String): ProductEntity?

    @Query("SELECT * FROM products WHERE is_deleted = 0 AND sku = :sku LIMIT 1")
    suspend fun getActiveBySku(sku: String): ProductEntity?

    @Query("SELECT DISTINCT category FROM products WHERE is_deleted = 0 ORDER BY category ASC")
    fun observeCategories(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(product: ProductEntity): Long

    @Update
    suspend fun update(product: ProductEntity)

    @Query(
        """
        UPDATE products
        SET is_deleted = 1,
            updated_at_epoch_ms = :updatedAtEpochMs
        WHERE id = :productId
        """
    )
    suspend fun softDelete(productId: Long, updatedAtEpochMs: Long)

    @Query(
        """
        UPDATE products
        SET stock_qty = stock_qty - :quantity,
            updated_at_epoch_ms = :updatedAtEpochMs
        WHERE id = :productId
          AND is_deleted = 0
          AND stock_qty >= :quantity
        """
    )
    suspend fun decrementStockIfAvailable(
        productId: Long,
        quantity: Int,
        updatedAtEpochMs: Long
    ): Int

    @Query(
        """
        UPDATE products
        SET stock_qty = stock_qty + :quantityDelta,
            cost_minor = COALESCE(:newCostMinor, cost_minor),
            updated_at_epoch_ms = :updatedAtEpochMs
        WHERE id = :productId
        """
    )
    suspend fun adjustStock(
        productId: Long,
        quantityDelta: Int,
        newCostMinor: Long?,
        updatedAtEpochMs: Long
    ): Int
}
