package com.example.data.repository

import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.RestockOrderEntity
import com.example.data.local.entity.RestockOrderStatus
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserRole
import kotlinx.coroutines.flow.Flow

interface InventoryRepository {
    fun observeActiveProducts(): Flow<List<ProductEntity>>
    fun searchActiveProducts(query: String): Flow<List<ProductEntity>>
    fun searchProductsByNameOrSku(query: String): Flow<List<ProductEntity>>
    fun observeLowStockProducts(): Flow<List<ProductEntity>>
    fun observeCategories(): Flow<List<String>>
    fun observeSuppliers(): Flow<List<SupplierEntity>>
    fun observeStockMovementsForProduct(productId: Long): Flow<List<StockMovementEntity>>
    fun observeRestockOrders(): Flow<List<RestockOrderEntity>>
    fun observeOpenRestockProductIds(): Flow<List<Long>>

    suspend fun getProductById(id: Long): ProductEntity?
    suspend fun getProductByBarcode(barcode: String): ProductEntity?

    suspend fun saveProduct(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        product: ProductEntity
    ): Long

    suspend fun softDeleteProduct(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        productId: Long
    )

    suspend fun recordStockIn(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        productId: Long,
        quantityAdded: Int,
        unitCostMinor: Long,
        supplierId: Long?,
        addToSupplierPayable: Boolean,
        notes: String
    )

    suspend fun recordStockAdjustment(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        productId: Long,
        quantityDelta: Int,
        reason: String
    )

    suspend fun createSupplier(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        name: String,
        phone: String?,
        notes: String?
    ): Long

    suspend fun createRestockOrder(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        productId: Long,
        requestedQty: Int,
        supplierId: Long?,
        notes: String?
    ): Long

    suspend fun updateRestockOrderStatus(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        orderId: Long,
        status: RestockOrderStatus
    )
}
