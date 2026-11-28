package com.example.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.VienscoDatabase
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SaleStatus
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.UserRole
import com.example.domain.model.CheckoutLineRequest
import com.example.domain.model.CheckoutRequest
import com.example.domain.model.InsufficientStockException
import com.example.domain.model.UnauthorizedActionException
import com.example.domain.model.ValidationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CheckoutAndInventoryTransactionTest {

    private lateinit var db: VienscoDatabase
    private lateinit var auditRepository: AuditRepository
    private lateinit var inventoryRepository: InventoryRepositoryImpl
    private lateinit var posRepository: PosRepositoryImpl
    private var adminUserId: Long = 0L

    @Before
    fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VienscoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        auditRepository = AuditRepositoryImpl(db.auditLogDao())
        inventoryRepository = InventoryRepositoryImpl(
            database = db,
            productDao = db.productDao(),
            supplierDao = db.supplierDao(),
            stockMovementDao = db.stockMovementDao(),
            restockOrderDao = db.restockOrderDao(),
            auditRepository = auditRepository
        )
        posRepository = PosRepositoryImpl(
            database = db,
            productDao = db.productDao(),
            saleDao = db.saleDao(),
            heldCartDao = db.heldCartDao(),
            customerDao = db.customerDao(),
            stockMovementDao = db.stockMovementDao(),
            ledgerDao = db.ledgerDao(),
            auditRepository = auditRepository
        )

        val now = System.currentTimeMillis()
        adminUserId = db.userDao().insert(
            UserEntity(
                username = "admin",
                displayName = "Owner",
                role = UserRole.ADMIN,
                pinHash = "hash",
                pinSalt = "salt",
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `checkout transaction decrements stock, snapshots product price and name, and writes audit`() = runTest {
        val productId = inventoryRepository.saveProduct(
            actorUserId = adminUserId,
            actorName = "Owner",
            actorRole = UserRole.ADMIN,
            product = ProductEntity(
                name = "Whole Milk 1L",
                sku = "MLK-001",
                category = "Dairy",
                priceMinor = 450L,
                costMinor = 300L,
                stockQty = 10,
                lowStockThreshold = 3,
                createdAtEpochMs = 0L,
                updatedAtEpochMs = 0L
            )
        )

        val result = posRepository.executeCheckout(
            CheckoutRequest(
                cashierId = adminUserId,
                cashierName = "Owner",
                cashierRole = UserRole.ADMIN,
                items = listOf(CheckoutLineRequest(productId = productId, quantity = 3, itemDiscountMinor = 50L)),
                cartDiscountMinor = 0L,
                taxRateBps = 0,
                paidMinor = 1_500L,
                paymentMethod = PaymentMethod.CASH
            )
        )

        assertEquals(1_300L, result.sale.totalMinor)
        assertEquals(200L, result.sale.changeMinor)
        assertEquals("Whole Milk 1L", result.items.first().productNameSnapshot)
        assertEquals(450L, result.items.first().unitPriceMinorSnapshot)

        val updatedProduct = db.productDao().getById(productId)!!
        assertEquals(7, updatedProduct.stockQty)

        // Subsequent price/name update does not mutate historical sale snapshot
        inventoryRepository.saveProduct(
            actorUserId = adminUserId,
            actorName = "Owner",
            actorRole = UserRole.ADMIN,
            product = updatedProduct.copy(name = "Milk Premium", priceMinor = 900L)
        )
        val savedSale = posRepository.getSaleWithItems(result.sale.id)!!
        assertEquals("Whole Milk 1L", savedSale.items.first().productNameSnapshot)
        assertEquals(450L, savedSale.items.first().unitPriceMinorSnapshot)

        val logs = db.auditLogDao().getByDateRange(0L, Long.MAX_VALUE)
        assertTrue(logs.any { it.action == "SALE_COMPLETED" })
    }

    @Test
    fun `checkout rolls back completely when any item lacks stock so stock never goes negative`() = runTest {
        val productA = inventoryRepository.saveProduct(
            actorUserId = adminUserId,
            actorName = "Owner",
            actorRole = UserRole.ADMIN,
            product = ProductEntity(
                name = "Sugar 1kg",
                sku = "SUG-01",
                category = "Pantry",
                priceMinor = 300L,
                costMinor = 200L,
                stockQty = 5,
                lowStockThreshold = 2,
                createdAtEpochMs = 0L,
                updatedAtEpochMs = 0L
            )
        )
        val productB = inventoryRepository.saveProduct(
            actorUserId = adminUserId,
            actorName = "Owner",
            actorRole = UserRole.ADMIN,
            product = ProductEntity(
                name = "Coffee Jar",
                sku = "COF-01",
                category = "Beverages",
                priceMinor = 1_000L,
                costMinor = 600L,
                stockQty = 1,
                lowStockThreshold = 2,
                createdAtEpochMs = 0L,
                updatedAtEpochMs = 0L
            )
        )

        try {
            posRepository.executeCheckout(
                CheckoutRequest(
                    cashierId = adminUserId,
                    cashierName = "Owner",
                    cashierRole = UserRole.ADMIN,
                    items = listOf(
                        CheckoutLineRequest(productId = productA, quantity = 2),
                        CheckoutLineRequest(productId = productB, quantity = 4)
                    ),
                    taxRateBps = 0,
                    paidMinor = 5_000L,
                    paymentMethod = PaymentMethod.CASH
                )
            )
            fail("Expected InsufficientStockException")
        } catch (_: InsufficientStockException) {
            // Expected rollback
        }

        // Neither product A nor B changed stock, and no sales were written
        assertEquals(5, db.productDao().getById(productA)!!.stockQty)
        assertEquals(1, db.productDao().getById(productB)!!.stockQty)
        assertTrue(posRepository.observeSalesHistory().first().isEmpty())
    }

    @Test
    fun `voiding a sale requires admin role and restores stock`() = runTest {
        val productId = inventoryRepository.saveProduct(
            actorUserId = adminUserId,
            actorName = "Owner",
            actorRole = UserRole.ADMIN,
            product = ProductEntity(
                name = "Soap Bar",
                sku = "SOP-01",
                category = "Care",
                priceMinor = 250L,
                costMinor = 100L,
                stockQty = 8,
                lowStockThreshold = 2,
                createdAtEpochMs = 0L,
                updatedAtEpochMs = 0L
            )
        )

        val sale = posRepository.executeCheckout(
            CheckoutRequest(
                cashierId = adminUserId,
                cashierName = "Owner",
                cashierRole = UserRole.ADMIN,
                items = listOf(CheckoutLineRequest(productId = productId, quantity = 3)),
                taxRateBps = 0,
                paidMinor = 750L,
                paymentMethod = PaymentMethod.CASH
            )
        )
        assertEquals(5, db.productDao().getById(productId)!!.stockQty)

        try {
            posRepository.voidOrRefundSale(
                saleId = sale.sale.id,
                newStatus = SaleStatus.VOIDED,
                reason = "Customer changed mind",
                approvingAdminId = 99L,
                approvingAdminName = "Cashier",
                approvingAdminRole = UserRole.SALES_REP
            )
            fail("Expected UnauthorizedActionException for Sales Rep")
        } catch (_: UnauthorizedActionException) {
            // Expected guard failure
        }

        posRepository.voidOrRefundSale(
            saleId = sale.sale.id,
            newStatus = SaleStatus.VOIDED,
            reason = "Customer changed mind",
            approvingAdminId = adminUserId,
            approvingAdminName = "Owner",
            approvingAdminRole = UserRole.ADMIN
        )

        assertEquals(8, db.productDao().getById(productId)!!.stockQty)
        assertEquals(SaleStatus.VOIDED, db.saleDao().getSaleById(sale.sale.id)!!.status)
    }

    @Test
    fun `stock rules reject negative adjustments and global search filters active name or SKU`() = runTest {
        val teaId = inventoryRepository.saveProduct(
            actorUserId = adminUserId,
            actorName = "Owner",
            actorRole = UserRole.ADMIN,
            product = ProductEntity(
                name = "Green Tea Box",
                sku = "TEA-101",
                category = "Beverages",
                priceMinor = 500L,
                costMinor = 250L,
                stockQty = 4,
                lowStockThreshold = 2,
                createdAtEpochMs = 0L,
                updatedAtEpochMs = 0L
            )
        )
        val deletedId = inventoryRepository.saveProduct(
            actorUserId = adminUserId,
            actorName = "Owner",
            actorRole = UserRole.ADMIN,
            product = ProductEntity(
                name = "Green Apple Juice",
                sku = "JUC-999",
                category = "Beverages",
                priceMinor = 400L,
                costMinor = 200L,
                stockQty = 6,
                lowStockThreshold = 2,
                createdAtEpochMs = 0L,
                updatedAtEpochMs = 0L
            )
        )

        try {
            inventoryRepository.recordStockAdjustment(
                actorUserId = adminUserId,
                actorName = "Owner",
                actorRole = UserRole.ADMIN,
                productId = teaId,
                quantityDelta = -10,
                reason = "Broken jar"
            )
            fail("Expected ValidationException when adjustment drops stock below zero")
        } catch (_: ValidationException) {
            assertEquals(4, db.productDao().getById(teaId)!!.stockQty)
        }

        inventoryRepository.softDeleteProduct(adminUserId, "Owner", UserRole.ADMIN, deletedId)
        val byName = inventoryRepository.searchProductsByNameOrSku("Green").first()
        assertEquals(1, byName.size)
        assertEquals(teaId, byName.first().id)

        val bySku = inventoryRepository.searchProductsByNameOrSku("TEA-101").first()
        assertEquals(1, bySku.size)
        assertNotNull(db.productDao().getById(deletedId))
    }
}
