package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.VienscoDatabase
import com.example.data.local.dao.ProductDao
import com.example.data.local.dao.RestockOrderDao
import com.example.data.local.dao.StockMovementDao
import com.example.data.local.dao.SupplierDao
import com.example.data.local.entity.LedgerDirection
import com.example.data.local.entity.LedgerEntryEntity
import com.example.data.local.entity.LedgerEntryType
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.RestockOrderEntity
import com.example.data.local.entity.RestockOrderStatus
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.StockMovementType
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserRole
import com.example.domain.model.UnauthorizedActionException
import com.example.domain.model.ValidationException
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InventoryRepositoryImpl @Inject constructor(
    private val database: VienscoDatabase,
    private val productDao: ProductDao,
    private val supplierDao: SupplierDao,
    private val stockMovementDao: StockMovementDao,
    private val restockOrderDao: RestockOrderDao,
    private val auditRepository: AuditRepository
) : InventoryRepository {

    override fun observeActiveProducts(): Flow<List<ProductEntity>> =
        productDao.observeActiveProducts()

    override fun searchActiveProducts(query: String): Flow<List<ProductEntity>> =
        productDao.searchActiveProducts(query.trim())

    override fun searchProductsByNameOrSku(query: String): Flow<List<ProductEntity>> =
        productDao.searchProductsByNameOrSku(query.trim())

    override fun observeLowStockProducts(): Flow<List<ProductEntity>> =
        productDao.observeLowStockProducts()

    override fun observeCategories(): Flow<List<String>> =
        productDao.observeCategories()

    override fun observeSuppliers(): Flow<List<SupplierEntity>> =
        supplierDao.observeAll()

    override fun observeStockMovementsForProduct(productId: Long): Flow<List<StockMovementEntity>> =
        stockMovementDao.observeForProduct(productId)

    override fun observeRestockOrders(): Flow<List<RestockOrderEntity>> =
        restockOrderDao.observeAll()

    override fun observeOpenRestockProductIds(): Flow<List<Long>> =
        restockOrderDao.observeOpenRestockProductIds()

    override suspend fun getProductById(id: Long): ProductEntity? =
        productDao.getById(id)

    override suspend fun getProductByBarcode(barcode: String): ProductEntity? =
        productDao.getActiveByBarcode(barcode.trim())

    override suspend fun saveProduct(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        product: ProductEntity
    ): Long {
        requireAdmin(actorRole)
        if (product.name.isBlank()) throw ValidationException("Product name is required.")
        if (product.sku.isBlank()) throw ValidationException("SKU is required.")
        if (product.priceMinor < 0L) throw ValidationException("Price cannot be negative.")
        if (product.costMinor < 0L) throw ValidationException("Cost cannot be negative.")
        if (product.stockQty < 0) throw ValidationException("Stock cannot be negative.")
        if (product.lowStockThreshold < 0) throw ValidationException("Threshold cannot be negative.")

        val now = System.currentTimeMillis()
        val normalizedBarcode = product.barcode?.trim()?.takeIf { it.isNotEmpty() }

        return database.withTransaction {
            val savedId = if (product.id == 0L) {
                val insertedId = productDao.insert(
                    product.copy(
                        name = product.name.trim(),
                        sku = product.sku.trim(),
                        barcode = normalizedBarcode,
                        category = product.category.trim().ifEmpty { "General" },
                        createdAtEpochMs = now,
                        updatedAtEpochMs = now
                    )
                )
                if (product.stockQty > 0) {
                    stockMovementDao.insert(
                        StockMovementEntity(
                            productId = insertedId,
                            type = StockMovementType.STOCK_IN,
                            quantityDelta = product.stockQty,
                            unitCostMinor = product.costMinor,
                            supplierId = null,
                            reason = "Initial opening stock",
                            actorUserId = actorUserId,
                            createdAtEpochMs = now
                        )
                    )
                }
                auditRepository.recordAction(
                    actorUserId = actorUserId,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = "PRODUCT_CREATED",
                    targetType = "PRODUCT",
                    targetId = insertedId,
                    details = "Created product ${product.name.trim()} (SKU: ${product.sku.trim()}, qty: ${product.stockQty})"
                )
                insertedId
            } else {
                val existing = productDao.getById(product.id)
                    ?: throw ValidationException("Product not found.")
                productDao.update(
                    existing.copy(
                        name = product.name.trim(),
                        sku = product.sku.trim(),
                        barcode = normalizedBarcode,
                        category = product.category.trim().ifEmpty { "General" },
                        priceMinor = product.priceMinor,
                        costMinor = product.costMinor,
                        lowStockThreshold = product.lowStockThreshold,
                        photoPath = product.photoPath,
                        updatedAtEpochMs = now
                    )
                )
                auditRepository.recordAction(
                    actorUserId = actorUserId,
                    actorName = actorName,
                    actorRole = actorRole,
                    action = "PRODUCT_UPDATED",
                    targetType = "PRODUCT",
                    targetId = product.id,
                    details = "Updated product ${product.name.trim()} (SKU: ${product.sku.trim()})"
                )
                product.id
            }
            savedId
        }
    }

    override suspend fun softDeleteProduct(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        productId: Long
    ) {
        requireAdmin(actorRole)
        val existing = productDao.getById(productId)
            ?: throw ValidationException("Product not found.")
        val now = System.currentTimeMillis()
        database.withTransaction {
            productDao.softDelete(productId, now)
            auditRepository.recordAction(
                actorUserId = actorUserId,
                actorName = actorName,
                actorRole = actorRole,
                action = "PRODUCT_SOFT_DELETED",
                targetType = "PRODUCT",
                targetId = productId,
                details = "Archived product ${existing.name} (SKU: ${existing.sku})"
            )
        }
    }

    override suspend fun recordStockIn(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        productId: Long,
        quantityAdded: Int,
        unitCostMinor: Long,
        supplierId: Long?,
        addToSupplierPayable: Boolean,
        notes: String
    ) {
        requireAdmin(actorRole)
        if (quantityAdded <= 0) throw ValidationException("Stock-in quantity must be positive.")
        if (unitCostMinor < 0L) throw ValidationException("Unit cost cannot be negative.")

        val now = System.currentTimeMillis()
        database.withTransaction {
            val product = productDao.getById(productId)
                ?: throw ValidationException("Product not found.")
            if (product.isDeleted) throw ValidationException("Cannot stock in an archived product.")

            productDao.adjustStock(
                productId = productId,
                quantityDelta = quantityAdded,
                newCostMinor = unitCostMinor,
                updatedAtEpochMs = now
            )

            stockMovementDao.insert(
                StockMovementEntity(
                    productId = productId,
                    type = StockMovementType.STOCK_IN,
                    quantityDelta = quantityAdded,
                    unitCostMinor = unitCostMinor,
                    supplierId = supplierId,
                    reason = notes.trim().ifEmpty { "Stock-in delivery" },
                    actorUserId = actorUserId,
                    createdAtEpochMs = now
                )
            )

            val totalCostMinor = unitCostMinor * quantityAdded
            if (addToSupplierPayable && supplierId != null && totalCostMinor > 0L) {
                supplierDao.adjustPayableBalance(supplierId, totalCostMinor, now)
                database.ledgerDao().insert(
                    LedgerEntryEntity(
                        entryType = LedgerEntryType.SUPPLIER_PAYABLE,
                        amountMinor = totalCostMinor,
                        direction = LedgerDirection.CREDIT,
                        referenceType = "STOCK_IN",
                        referenceId = productId,
                        partyId = supplierId,
                        description = "Stock-in payable for ${product.name} x$quantityAdded",
                        actorUserId = actorUserId,
                        createdAtEpochMs = now
                    )
                )
            }

            auditRepository.recordAction(
                actorUserId = actorUserId,
                actorName = actorName,
                actorRole = actorRole,
                action = "STOCK_IN_RECORDED",
                targetType = "PRODUCT",
                targetId = productId,
                details = "Added +$quantityAdded to ${product.name} at cost $unitCostMinor"
            )
        }
    }

    override suspend fun recordStockAdjustment(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        productId: Long,
        quantityDelta: Int,
        reason: String
    ) {
        requireAdmin(actorRole)
        if (quantityDelta == 0) throw ValidationException("Adjustment quantity cannot be zero.")
        if (reason.isBlank()) throw ValidationException("Adjustment reason is required.")

        val now = System.currentTimeMillis()
        database.withTransaction {
            val product = productDao.getById(productId)
                ?: throw ValidationException("Product not found.")
            val nextQty = product.stockQty + quantityDelta
            if (nextQty < 0) {
                throw ValidationException("Stock adjustment would result in negative stock ($nextQty).")
            }

            productDao.adjustStock(
                productId = productId,
                quantityDelta = quantityDelta,
                newCostMinor = null,
                updatedAtEpochMs = now
            )

            stockMovementDao.insert(
                StockMovementEntity(
                    productId = productId,
                    type = StockMovementType.ADJUSTMENT,
                    quantityDelta = quantityDelta,
                    unitCostMinor = product.costMinor,
                    supplierId = null,
                    reason = reason.trim(),
                    actorUserId = actorUserId,
                    createdAtEpochMs = now
                )
            )

            auditRepository.recordAction(
                actorUserId = actorUserId,
                actorName = actorName,
                actorRole = actorRole,
                action = "STOCK_ADJUSTED",
                targetType = "PRODUCT",
                targetId = productId,
                details = "Adjusted ${product.name} by $quantityDelta (reason: ${reason.trim()})"
            )
        }
    }

    override suspend fun createSupplier(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        name: String,
        phone: String?,
        notes: String?
    ): Long {
        requireAdmin(actorRole)
        if (name.isBlank()) throw ValidationException("Supplier name is required.")
        val now = System.currentTimeMillis()
        val id = supplierDao.insert(
            SupplierEntity(
                name = name.trim(),
                phone = phone?.trim()?.takeIf { it.isNotEmpty() },
                notes = notes?.trim()?.takeIf { it.isNotEmpty() },
                balancePayableMinor = 0L,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
        auditRepository.recordAction(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            action = "SUPPLIER_CREATED",
            targetType = "SUPPLIER",
            targetId = id,
            details = "Created supplier ${name.trim()}"
        )
        return id
    }

    override suspend fun createRestockOrder(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        productId: Long,
        requestedQty: Int,
        supplierId: Long?,
        notes: String?
    ): Long {
        if (requestedQty <= 0) throw ValidationException("Restock quantity must be positive.")
        val now = System.currentTimeMillis()
        return database.withTransaction {
            val product = productDao.getById(productId)
                ?: throw ValidationException("Product not found.")
            val orderId = restockOrderDao.insert(
                RestockOrderEntity(
                    productId = product.id,
                    productNameSnapshot = product.name,
                    supplierId = supplierId,
                    requestedQty = requestedQty,
                    unitCostMinor = product.costMinor,
                    status = RestockOrderStatus.DRAFT,
                    notes = notes?.trim(),
                    createdByUserId = actorUserId,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now
                )
            )
            auditRepository.recordAction(
                actorUserId = actorUserId,
                actorName = actorName,
                actorRole = actorRole,
                action = "RESTOCK_ORDER_CREATED",
                targetType = "RESTOCK_ORDER",
                targetId = orderId,
                details = "Created restock order for ${product.name} x$requestedQty"
            )
            orderId
        }
    }

    override suspend fun updateRestockOrderStatus(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        orderId: Long,
        status: RestockOrderStatus
    ) {
        requireAdmin(actorRole)
        val now = System.currentTimeMillis()
        database.withTransaction {
            val existing = restockOrderDao.getById(orderId)
                ?: throw ValidationException("Restock order not found.")
            restockOrderDao.updateStatus(orderId, status, now)
            if (status == RestockOrderStatus.RECEIVED && existing.status != RestockOrderStatus.RECEIVED) {
                productDao.adjustStock(
                    productId = existing.productId,
                    quantityDelta = existing.requestedQty,
                    newCostMinor = existing.unitCostMinor,
                    updatedAtEpochMs = now
                )
                stockMovementDao.insert(
                    StockMovementEntity(
                        productId = existing.productId,
                        type = StockMovementType.STOCK_IN,
                        quantityDelta = existing.requestedQty,
                        unitCostMinor = existing.unitCostMinor,
                        supplierId = existing.supplierId,
                        reason = "Restock order #$orderId received",
                        actorUserId = actorUserId,
                        createdAtEpochMs = now
                    )
                )
            }
            auditRepository.recordAction(
                actorUserId = actorUserId,
                actorName = actorName,
                actorRole = actorRole,
                action = "RESTOCK_ORDER_STATUS_UPDATED",
                targetType = "RESTOCK_ORDER",
                targetId = orderId,
                details = "Changed restock order #$orderId status to ${status.name}"
            )
        }
    }

    private fun requireAdmin(role: UserRole) {
        if (role != UserRole.ADMIN) {
            throw UnauthorizedActionException("Only an Admin can modify inventory or suppliers.")
        }
    }
}
