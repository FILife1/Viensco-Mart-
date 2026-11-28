package com.example.domain.util

import com.example.domain.model.CartItemDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyMathTest {

    @Test
    fun `line total clamps discount to line gross`() {
        assertEquals(2_500L, MoneyMath.calculateLineTotalMinor(1_000L, 3, 500L))
        assertEquals(0L, MoneyMath.calculateLineTotalMinor(1_000L, 2, 9_999L))
    }

    @Test
    fun `tax calculation rounds half-up on basis points`() {
        // 1000 minor units * 750 bps (7.5%) = 75 minor units
        assertEquals(75L, MoneyMath.calculateTaxMinor(1_000L, 750))
        // 100 minor units * 50 bps (0.5%) = 0.5 -> rounds half-up to 1
        assertEquals(1L, MoneyMath.calculateTaxMinor(100L, 50))
        // 0 or negative taxable base gives 0 tax
        assertEquals(0L, MoneyMath.calculateTaxMinor(0L, 1_500))
    }

    @Test
    fun `cart totals apply item discounts then cart discount then tax`() {
        val items = listOf(
            CartItemDraft(
                productId = 1L,
                productName = "Rice 5kg",
                sku = "RIC-05",
                unitPriceMinor = 1_200L,
                quantity = 2,
                itemDiscountMinor = 200L
            ),
            CartItemDraft(
                productId = 2L,
                productName = "Cooking Oil",
                sku = "OIL-01",
                unitPriceMinor = 800L,
                quantity = 1,
                itemDiscountMinor = 0L
            )
        )
        // Subtotal: 2400 + 800 = 3200; Item disc: 200; Cart disc: 500 -> Taxable: 2500
        // Tax @ 10% (1000 bps): 250 -> Total: 2750
        val totals = MoneyMath.calculateCartTotals(
            items = items,
            requestedCartDiscountMinor = 500L,
            taxRateBps = 1_000
        )

        assertEquals(3_200L, totals.subtotalMinor)
        assertEquals(200L, totals.itemDiscountTotalMinor)
        assertEquals(500L, totals.cartDiscountMinor)
        assertEquals(2_500L, totals.taxableBaseMinor)
        assertEquals(250L, totals.taxMinor)
        assertEquals(2_750L, totals.totalMinor)
    }

    @Test
    fun `change due never returns negative`() {
        assertEquals(250L, MoneyMath.calculateChangeMinor(3_000L, 2_750L))
        assertEquals(0L, MoneyMath.calculateChangeMinor(1_000L, 2_750L))
    }

    @Test
    fun `parseMajorToMinor converts decimals accurately and rejects negatives`() {
        assertEquals(1_250L, MoneyMath.parseMajorToMinor("12.50", 2))
        assertEquals(100L, MoneyMath.parseMajorToMinor("100", 0))
        assertNull(MoneyMath.parseMajorToMinor("-5.00", 2))
        assertNull(MoneyMath.parseMajorToMinor("abc", 2))
    }
}
