package com.example.ui.screen

import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.ReceiptWidth
import com.example.data.local.entity.RestockOrderEntity
import com.example.data.local.entity.RestockOrderStatus
import com.example.data.local.entity.SaleEntity
import com.example.data.local.entity.SaleItemEntity
import com.example.data.local.entity.SaleStatus
import com.example.data.preferences.StoreSettings
import com.example.domain.model.SaleWithItems
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptSignatureAndInvoiceTest {

    private fun sampleSaleWithItems(
        method: PaymentMethod = PaymentMethod.CASH,
        status: SaleStatus = SaleStatus.COMPLETED
    ): SaleWithItems {
        val now = 1_730_000_000_000L
        return SaleWithItems(
            sale = SaleEntity(
                id = 12L,
                receiptNumber = "VM-2026-0012",
                cashierId = 1L,
                cashierName = "Owner",
                customerId = if (method == PaymentMethod.CREDIT) 5L else null,
                subtotalMinor = 1_200L,
                itemDiscountTotalMinor = 0L,
                cartDiscountMinor = 0L,
                taxMinor = 0L,
                totalMinor = 1_200L,
                paidMinor = if (method == PaymentMethod.CREDIT) 0L else 1_200L,
                changeMinor = 0L,
                paymentMethod = method,
                status = status,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            ),
            items = listOf(
                SaleItemEntity(
                    id = 1L,
                    saleId = 12L,
                    productId = 3L,
                    productNameSnapshot = "Olive Oil 500ml",
                    skuSnapshot = "OIL-500",
                    quantity = 2,
                    unitPriceMinorSnapshot = 600L,
                    unitCostMinorSnapshot = 400L,
                    itemDiscountMinor = 0L,
                    lineTotalMinor = 1_200L
                )
            )
        )
    }

    @Test
    fun `shouldIncludeSignature includes signature when enabled or when invoice or reversal`() {
        val enabledSettings = StoreSettings(includeSignatureOnReceipts = true)
        val disabledSettings = StoreSettings(includeSignatureOnReceipts = false)

        val cashSale = sampleSaleWithItems(PaymentMethod.CASH, SaleStatus.COMPLETED)
        val creditInvoice = sampleSaleWithItems(PaymentMethod.CREDIT, SaleStatus.COMPLETED)
        val voidedSale = sampleSaleWithItems(PaymentMethod.CASH, SaleStatus.VOIDED)

        assertTrue(shouldIncludeSignature(cashSale, enabledSettings))
        assertFalse(shouldIncludeSignature(cashSale, disabledSettings))
        assertTrue(shouldIncludeSignature(creditInvoice, disabledSettings))
        assertTrue(shouldIncludeSignature(voidedSale, disabledSettings))
    }

    @Test
    fun `buildPlainReceiptText distinguishes sales receipt, credit invoice, and voided receipt`() {
        val settings = StoreSettings(storeName = "Viensco Mart", receiptWidth = ReceiptWidth.MM_58)

        val cashText = buildPlainReceiptText(sampleSaleWithItems(PaymentMethod.CASH), settings)
        val creditText = buildPlainReceiptText(sampleSaleWithItems(PaymentMethod.CREDIT), settings)
        val voidedText = buildPlainReceiptText(sampleSaleWithItems(PaymentMethod.CASH, SaleStatus.VOIDED), settings)

        assertTrue(cashText.contains("SALES RECEIPT"))
        assertTrue(creditText.contains("CREDIT INVOICE"))
        assertTrue(voidedText.contains("VOIDED RECEIPT"))
    }

    @Test
    fun `buildPlainRestockInvoiceText formats purchase order invoice details`() {
        val order = RestockOrderEntity(
            id = 42L,
            productId = 7L,
            productNameSnapshot = "Basmati Rice 5kg",
            supplierId = 2L,
            requestedQty = 10,
            unitCostMinor = 1_500L,
            status = RestockOrderStatus.ORDERED,
            notes = "Deliver to back door",
            createdByUserId = 1L,
            createdAtEpochMs = 1_730_000_000_000L,
            updatedAtEpochMs = 1_730_000_000_000L
        )
        val text = buildPlainRestockInvoiceText(
            order = order,
            supplierName = "Golden Harvest Foods",
            settings = StoreSettings(storeName = "Viensco Mart", receiptWidth = ReceiptWidth.MM_80)
        )

        assertTrue(text.contains("PURCHASE / RESTOCK INVOICE"))
        assertTrue(text.contains("Order #: PO-42"))
        assertTrue(text.contains("Golden Harvest Foods"))
        assertTrue(text.contains("Basmati Rice 5kg"))
        assertTrue(text.contains("$150.00"))
    }
}
