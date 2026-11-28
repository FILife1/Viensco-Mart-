package com.example.domain.model

import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SaleEntity
import com.example.data.local.entity.SaleItemEntity
import com.example.data.local.entity.UserRole

data class CheckoutLineRequest(
    val productId: Long,
    val quantity: Int,
    val itemDiscountMinor: Long = 0L
)

data class CheckoutRequest(
    val cashierId: Long,
    val cashierName: String,
    val cashierRole: UserRole,
    val customerId: Long? = null,
    val items: List<CheckoutLineRequest>,
    val cartDiscountMinor: Long = 0L,
    val taxRateBps: Int,
    val paidMinor: Long,
    val paymentMethod: PaymentMethod,
    val heldCartIdToRemove: Long? = null
)

data class SaleWithItems(
    val sale: SaleEntity,
    val items: List<SaleItemEntity>
)

data class TopSellerSummary(
    val productId: Long,
    val productName: String,
    val totalQuantitySold: Int,
    val totalRevenueMinor: Long
)

data class AccountingPeriodSummary(
    val revenueMinor: Long,
    val cogsMinor: Long,
    val grossProfitMinor: Long,
    val expensesMinor: Long,
    val otherIncomeMinor: Long,
    val netProfitMinor: Long,
    val completedSalesCount: Int,
    val cashSalesMinor: Long
)

data class LowStockAlertItem(
    val product: ProductEntity,
    val hasOpenRestockOrder: Boolean,
    val suggestedOrderQty: Int
)

data class CartItemDraft(
    val productId: Long,
    val productName: String,
    val sku: String,
    val unitPriceMinor: Long,
    val quantity: Int,
    val itemDiscountMinor: Long = 0L
)
