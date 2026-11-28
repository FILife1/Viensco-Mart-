package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.VienscoDatabase
import com.example.data.local.dao.CustomerDao
import com.example.data.local.dao.HeldCartDao
import com.example.data.local.dao.LedgerDao
import com.example.data.local.dao.ProductDao
import com.example.data.local.dao.SaleDao
import com.example.data.local.dao.StockMovementDao
import com.example.data.local.entity.HeldCartEntity
import com.example.data.local.entity.LedgerDirection
import com.example.data.local.entity.LedgerEntryEntity
import com.example.data.local.entity.LedgerEntryType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.SaleEntity
import com.example.data.local.entity.SaleItemEntity
import com.example.data.local.entity.SaleStatus
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.StockMovementType
import com.example.data.local.entity.UserRole
import com.example.domain.model.CartItemDraft
import com.example.domain.model.CheckoutRequest
import com.example.domain.model.InsufficientStockException
import com.example.domain.model.SaleWithItems
import com.example.domain.model.UnauthorizedActionException
import com.example.domain.model.ValidationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PosRepositoryImpl @Inject constructor(
    private val database: VienscoDatabase,
    private val productDao: ProductDao,
    private val saleDao: SaleDao,
    private val heldCartDao: HeldCartDao,
    private val customerDao: CustomerDao,
    private val stockMovementDao: StockMovementDao,
    private val ledgerDao: LedgerDao,
    private val auditRepository: AuditRepository
) : PosRepository {

    @Serializable
    private data class SerializedCartItem(
        val productId: Long,
        val productName: String,
        val sku: String,
        val unitPriceMinor: Long,
        val quantity: Int,
        val itemDiscountMinor: Long
    )

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeSalesHistory(): Flow<List<SaleWithItems>> =
        saleDao.observeAllSalesWithItems().map { rows ->
            rows.map { SaleWithItems(it.sale, it.items) }
        }

    override fun observeHeldCarts(): Flow<List<HeldCartEntity>> =
        heldCartDao.observeAll()

    override suspend fun getSaleWithItems(saleId: Long): SaleWithItems? =
        saleDao.getSaleWithItems(saleId)?.let { SaleWithItems(it.sale, it.items) }

    override suspend fun executeCheckout(request: CheckoutRequest): SaleWithItems {
        if (request.items.isEmpty()) {
            throw ValidationException("Cart cannot be empty.")
        }
        if (request.cartDiscountMinor < 0L) {
            throw ValidationException("Cart discount cannot be negative.")
        }
        if (request.paidMinor < 0L) {
            throw ValidationException("Paid amount cannot be negative.")
        }

        val now = System.currentTimeMillis()
        return database.withTransaction {
            val aggregatedLines = request.items
                .groupBy { it.productId }
                .map { (productId, lines) ->
                    val totalQty = lines.sumOf { it.quantity }
                    val totalItemDiscount = lines.sumOf { it.itemDiscountMinor.coerceAtLeast(0L) }
                    Triple(productId, totalQty, totalItemDiscount)
                }

            var subtotalMinor = 0L
            var itemDiscountTotalMinor = 0L
            var totalCogsMinor = 0L

            val pendingSaleItems = mutableListOf<SaleItemEntity>()
            val pendingMovements = mutableListOf<StockMovementEntity>()

            for ((productId, qty, requestedItemDiscount) in aggregatedLines) {
                if (qty <= 0) {
                    throw ValidationException("Item quantity must be at least 1.")
                }

                val product = productDao.getById(productId)
                    ?: throw ValidationException("Product #$productId not found.")
                if (product.isDeleted) {
                    throw ValidationException("Product ${product.name} has been archived.")
                }
                if (product.stockQty < qty) {
                    throw InsufficientStockException(
                        productName = product.name,
                        availableQty = product.stockQty,
                        requestedQty = qty
                    )
                }

                val updatedRows = productDao.decrementStockIfAvailable(
                    productId = product.id,
                    quantity = qty,
                    updatedAtEpochMs = now
                )
                if (updatedRows != 1) {
                    throw InsufficientStockException(
                        productName = product.name,
                        availableQty = product.stockQty,
                        requestedQty = qty
                    )
                }

                val lineGrossMinor = product.priceMinor * qty
                val clampedItemDiscount = requestedItemDiscount.coerceIn(0L, lineGrossMinor)
                val lineTotalMinor = lineGrossMinor - clampedItemDiscount

                subtotalMinor += lineGrossMinor
                itemDiscountTotalMinor += clampedItemDiscount
                totalCogsMinor += product.costMinor * qty

                pendingSaleItems += SaleItemEntity(
                    saleId = 0L,
                    productId = product.id,
                    productNameSnapshot = product.name,
                    skuSnapshot = product.sku,
                    unitPriceMinorSnapshot = product.priceMinor,
                    unitCostMinorSnapshot = product.costMinor,
                    quantity = qty,
                    itemDiscountMinor = clampedItemDiscount,
                    lineTotalMinor = lineTotalMinor
                )

                pendingMovements += StockMovementEntity(
                    productId = product.id,
                    type = StockMovementType.SALE,
                    quantityDelta = -qty,
                    unitCostMinor = product.costMinor,
                    supplierId = null,
                    reason = "POS checkout",
                    actorUserId = request.cashierId,
                    createdAtEpochMs = now
                )
            }

            val afterItemDiscounts = subtotalMinor - itemDiscountTotalMinor
            val clampedCartDiscount = request.cartDiscountMinor.coerceIn(0L, afterItemDiscounts)
            val taxableBase = afterItemDiscounts - clampedCartDiscount
            val taxMinor = if (request.taxRateBps > 0) {
                (taxableBase * request.taxRateBps + 5_000L) / 10_000L
            } else {
                0L
            }
            val totalMinor = taxableBase + taxMinor

            val changeMinor: Long
            val creditDueMinor: Long
            when (request.paymentMethod) {
                PaymentMethod.CASH -> {
                    if (request.paidMinor < totalMinor) {
                        throw ValidationException("Paid cash cannot be less than total amount.")
                    }
                    changeMinor = request.paidMinor - totalMinor
                    creditDueMinor = 0L
                }
                PaymentMethod.CARD, PaymentMethod.TRANSFER -> {
                    if (request.paidMinor < totalMinor) {
                        throw ValidationException("Paid amount must cover total for card/transfer sales.")
                    }
                    changeMinor = 0L
                    creditDueMinor = 0L
                }
                PaymentMethod.CREDIT -> {
                    val customerId = request.customerId
                        ?: throw ValidationException("Customer is required for credit sales.")
                    customerDao.getById(customerId)
                        ?: throw ValidationException("Selected customer does not exist.")
                    val effectivePaid = request.paidMinor.coerceIn(0L, totalMinor)
                    changeMinor = 0L
                    creditDueMinor = totalMinor - effectivePaid
                }
            }

            val receiptNumber = generateReceiptNumber(now)
            val sale = SaleEntity(
                receiptNumber = receiptNumber,
                cashierId = request.cashierId,
                cashierName = request.cashierName,
                customerId = request.customerId,
                subtotalMinor = subtotalMinor,
                itemDiscountTotalMinor = itemDiscountTotalMinor,
                cartDiscountMinor = clampedCartDiscount,
                taxMinor = taxMinor,
                totalMinor = totalMinor,
                paidMinor = request.paidMinor,
                changeMinor = changeMinor,
                paymentMethod = request.paymentMethod,
                status = SaleStatus.COMPLETED,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
            val saleId = saleDao.insertSale(sale)

            val savedItems = pendingSaleItems.map { it.copy(saleId = saleId) }
            saleDao.insertSaleItems(savedItems)
            stockMovementDao.insertAll(
                pendingMovements.map { it.copy(reason = "Sale $receiptNumber") }
            )

            val ledgerEntries = mutableListOf(
                LedgerEntryEntity(
                    entryType = LedgerEntryType.SALE_REVENUE,
                    amountMinor = totalMinor,
                    direction = LedgerDirection.CREDIT,
                    referenceType = "SALE",
                    referenceId = saleId,
                    partyId = request.customerId,
                    description = "Sale $receiptNumber (${request.paymentMethod.name})",
                    actorUserId = request.cashierId,
                    createdAtEpochMs = now
                )
            )
            if (totalCogsMinor > 0L) {
                ledgerEntries += LedgerEntryEntity(
                    entryType = LedgerEntryType.COGS,
                    amountMinor = totalCogsMinor,
                    direction = LedgerDirection.DEBIT,
                    referenceType = "SALE",
                    referenceId = saleId,
                    partyId = null,
                    description = "COGS for $receiptNumber",
                    actorUserId = request.cashierId,
                    createdAtEpochMs = now
                )
            }
            if (creditDueMinor > 0L && request.customerId != null) {
                customerDao.adjustCreditBalance(request.customerId, creditDueMinor, now)
                ledgerEntries += LedgerEntryEntity(
                    entryType = LedgerEntryType.CUSTOMER_CREDIT,
                    amountMinor = creditDueMinor,
                    direction = LedgerDirection.DEBIT,
                    referenceType = "SALE",
                    referenceId = saleId,
                    partyId = request.customerId,
                    description = "Credit balance from sale $receiptNumber",
                    actorUserId = request.cashierId,
                    createdAtEpochMs = now
                )
            }
            ledgerDao.insertAll(ledgerEntries)

            request.heldCartIdToRemove?.let { heldCartDao.deleteById(it) }

            auditRepository.recordAction(
                actorUserId = request.cashierId,
                actorName = request.cashierName,
                actorRole = request.cashierRole,
                action = "SALE_COMPLETED",
                targetType = "SALE",
                targetId = saleId,
                details = "Completed $receiptNumber total=$totalMinor method=${request.paymentMethod.name} items=${savedItems.size}"
            )

            SaleWithItems(sale = sale.copy(id = saleId), items = savedItems)
        }
    }

    override suspend fun holdCart(
        label: String,
        cashierId: Long,
        customerId: Long?,
        cartDiscountMinor: Long,
        paymentMethod: PaymentMethod,
        items: List<CartItemDraft>
    ): Long {
        if (items.isEmpty()) throw ValidationException("Cannot hold an empty cart.")
        val now = System.currentTimeMillis()
        val serialized = json.encodeToString(
            items.map {
                SerializedCartItem(
                    productId = it.productId,
                    productName = it.productName,
                    sku = it.sku,
                    unitPriceMinor = it.unitPriceMinor,
                    quantity = it.quantity,
                    itemDiscountMinor = it.itemDiscountMinor
                )
            }
        )
        return heldCartDao.upsert(
            HeldCartEntity(
                label = label.trim().ifEmpty { "Held Cart" },
                cashierId = cashierId,
                customerId = customerId,
                cartDiscountMinor = cartDiscountMinor,
                paymentMethod = paymentMethod,
                itemsJson = serialized,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
    }

    override suspend fun deleteHeldCart(heldCartId: Long) {
        heldCartDao.deleteById(heldCartId)
    }

    override suspend fun voidOrRefundSale(
        saleId: Long,
        newStatus: SaleStatus,
        reason: String,
        approvingAdminId: Long,
        approvingAdminName: String,
        approvingAdminRole: UserRole
    ) {
        if (approvingAdminRole != UserRole.ADMIN) {
            throw UnauthorizedActionException("Admin PIN approval is required to void or refund sales.")
        }
        if (newStatus != SaleStatus.VOIDED && newStatus != SaleStatus.REFUNDED) {
            throw ValidationException("Target status must be VOIDED or REFUNDED.")
        }
        if (reason.isBlank()) {
            throw ValidationException("Reason is required for void or refund.")
        }

        val now = System.currentTimeMillis()
        database.withTransaction {
            val sale = saleDao.getSaleById(saleId)
                ?: throw ValidationException("Sale not found.")
            if (sale.status != SaleStatus.COMPLETED) {
                throw ValidationException("Only completed sales can be voided or refunded.")
            }

            val items = saleDao.getItemsForSale(saleId)
            val restoreType = if (newStatus == SaleStatus.VOIDED) {
                StockMovementType.VOID_RESTORE
            } else {
                StockMovementType.REFUND_RESTORE
            }

            var totalCogsMinor = 0L
            for (item in items) {
                productDao.adjustStock(
                    productId = item.productId,
                    quantityDelta = item.quantity,
                    newCostMinor = null,
                    updatedAtEpochMs = now
                )
                totalCogsMinor += item.unitCostMinorSnapshot * item.quantity
                stockMovementDao.insert(
                    StockMovementEntity(
                        productId = item.productId,
                        type = restoreType,
                        quantityDelta = item.quantity,
                        unitCostMinor = item.unitCostMinorSnapshot,
                        supplierId = null,
                        reason = "${newStatus.name} ${sale.receiptNumber}: ${reason.trim()}",
                        actorUserId = approvingAdminId,
                        createdAtEpochMs = now
                    )
                )
            }

            saleDao.updateSaleStatus(
                saleId = saleId,
                newStatus = newStatus,
                reason = reason.trim(),
                approvedByAdminId = approvingAdminId,
                updatedAtEpochMs = now
            )

            val reversalType = if (newStatus == SaleStatus.VOIDED) {
                LedgerEntryType.VOID_REVERSAL
            } else {
                LedgerEntryType.REFUND
            }
            val ledgerEntries = mutableListOf(
                LedgerEntryEntity(
                    entryType = reversalType,
                    amountMinor = sale.totalMinor,
                    direction = LedgerDirection.DEBIT,
                    referenceType = "SALE_REVERSAL",
                    referenceId = saleId,
                    partyId = sale.customerId,
                    description = "${newStatus.name} ${sale.receiptNumber}: ${reason.trim()}",
                    actorUserId = approvingAdminId,
                    createdAtEpochMs = now
                )
            )
            if (totalCogsMinor > 0L) {
                ledgerEntries += LedgerEntryEntity(
                    entryType = LedgerEntryType.COGS,
                    amountMinor = -totalCogsMinor,
                    direction = LedgerDirection.CREDIT,
                    referenceType = "SALE_REVERSAL",
                    referenceId = saleId,
                    partyId = null,
                    description = "COGS reversal for ${sale.receiptNumber}",
                    actorUserId = approvingAdminId,
                    createdAtEpochMs = now
                )
            }
            if (sale.paymentMethod == PaymentMethod.CREDIT && sale.customerId != null) {
                val creditPortion = (sale.totalMinor - sale.paidMinor).coerceAtLeast(0L)
                if (creditPortion > 0L) {
                    customerDao.adjustCreditBalance(sale.customerId, -creditPortion, now)
                }
            }
            ledgerDao.insertAll(ledgerEntries)

            auditRepository.recordAction(
                actorUserId = approvingAdminId,
                actorName = approvingAdminName,
                actorRole = approvingAdminRole,
                action = if (newStatus == SaleStatus.VOIDED) "SALE_VOIDED" else "SALE_REFUNDED",
                targetType = "SALE",
                targetId = saleId,
                details = "${newStatus.name} ${sale.receiptNumber} total=${sale.totalMinor} reason=${reason.trim()}"
            )
        }
    }

    private fun generateReceiptNumber(epochMs: Long): String {
        val stamp = DateTimeFormatter.ofPattern("yyMMddHHmmss")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(epochMs))
        val suffix = (epochMs % 1000L).toString().padStart(3, '0')
        return "VM-$stamp-$suffix"
    }
}
