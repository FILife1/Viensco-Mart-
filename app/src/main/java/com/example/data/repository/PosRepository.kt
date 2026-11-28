package com.example.data.repository

import com.example.data.local.entity.HeldCartEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.SaleStatus
import com.example.data.local.entity.UserRole
import com.example.domain.model.CartItemDraft
import com.example.domain.model.CheckoutRequest
import com.example.domain.model.SaleWithItems
import kotlinx.coroutines.flow.Flow

interface PosRepository {
    fun observeSalesHistory(): Flow<List<SaleWithItems>>
    fun observeHeldCarts(): Flow<List<HeldCartEntity>>
    suspend fun getSaleWithItems(saleId: Long): SaleWithItems?

    suspend fun executeCheckout(request: CheckoutRequest): SaleWithItems

    suspend fun holdCart(
        label: String,
        cashierId: Long,
        customerId: Long?,
        cartDiscountMinor: Long,
        paymentMethod: PaymentMethod,
        items: List<CartItemDraft>
    ): Long

    suspend fun deleteHeldCart(heldCartId: Long)

    suspend fun voidOrRefundSale(
        saleId: Long,
        newStatus: SaleStatus,
        reason: String,
        approvingAdminId: Long,
        approvingAdminName: String,
        approvingAdminRole: UserRole
    )
}
