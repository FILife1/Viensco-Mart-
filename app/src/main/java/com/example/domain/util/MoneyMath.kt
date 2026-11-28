package com.example.domain.util

import com.example.domain.model.CartItemDraft
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.pow

data class CartTotals(
    val subtotalMinor: Long,
    val itemDiscountTotalMinor: Long,
    val cartDiscountMinor: Long,
    val taxableBaseMinor: Long,
    val taxMinor: Long,
    val totalMinor: Long
)

object MoneyMath {

    fun calculateLineGrossMinor(unitPriceMinor: Long, quantity: Int): Long {
        require(unitPriceMinor >= 0L) { "Unit price cannot be negative." }
        require(quantity >= 0) { "Quantity cannot be negative." }
        return unitPriceMinor * quantity
    }

    fun calculateLineTotalMinor(
        unitPriceMinor: Long,
        quantity: Int,
        itemDiscountMinor: Long
    ): Long {
        val gross = calculateLineGrossMinor(unitPriceMinor, quantity)
        val clampedDiscount = itemDiscountMinor.coerceIn(0L, gross)
        return gross - clampedDiscount
    }

    fun calculateTaxMinor(taxableBaseMinor: Long, taxRateBps: Int): Long {
        if (taxableBaseMinor <= 0L || taxRateBps <= 0) return 0L
        return (taxableBaseMinor * taxRateBps + 5_000L) / 10_000L
    }

    fun calculateCartTotals(
        items: List<CartItemDraft>,
        requestedCartDiscountMinor: Long,
        taxRateBps: Int
    ): CartTotals {
        var subtotal = 0L
        var itemDiscounts = 0L
        for (item in items) {
            val gross = calculateLineGrossMinor(item.unitPriceMinor, item.quantity)
            val discount = item.itemDiscountMinor.coerceIn(0L, gross)
            subtotal += gross
            itemDiscounts += discount
        }
        val afterItemDiscounts = subtotal - itemDiscounts
        val cartDiscount = requestedCartDiscountMinor.coerceIn(0L, afterItemDiscounts)
        val taxableBase = afterItemDiscounts - cartDiscount
        val tax = calculateTaxMinor(taxableBase, taxRateBps)
        val total = taxableBase + tax
        return CartTotals(
            subtotalMinor = subtotal,
            itemDiscountTotalMinor = itemDiscounts,
            cartDiscountMinor = cartDiscount,
            taxableBaseMinor = taxableBase,
            taxMinor = tax,
            totalMinor = total
        )
    }

    fun calculateChangeMinor(paidMinor: Long, totalMinor: Long): Long =
        (paidMinor - totalMinor).coerceAtLeast(0L)

    fun parseMajorToMinor(input: String, minorUnitDigits: Int): Long? {
        val sanitized = input.trim().replace(",", "")
        if (sanitized.isEmpty()) return null
        return try {
            val bd = BigDecimal(sanitized)
            if (bd < BigDecimal.ZERO) return null
            bd.movePointRight(minorUnitDigits.coerceIn(0, 3))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun formatMinor(
        amountMinor: Long,
        currencySymbol: String,
        minorUnitDigits: Int
    ): String {
        val digits = minorUnitDigits.coerceIn(0, 3)
        val negative = amountMinor < 0L
        val absMinor = if (negative) -amountMinor else amountMinor
        val factor = 10.0.pow(digits.toDouble())
        val majorValue = absMinor / factor
        val formatter = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }
        val prefix = if (negative) "-$currencySymbol" else currencySymbol
        return "$prefix${formatter.format(majorValue)}"
    }
}
