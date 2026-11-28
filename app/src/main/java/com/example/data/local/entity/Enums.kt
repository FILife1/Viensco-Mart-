package com.example.data.local.entity

enum class UserRole {
    ADMIN,
    SALES_REP
}

enum class PaymentMethod {
    CASH,
    CARD,
    TRANSFER,
    CREDIT
}

enum class SaleStatus {
    COMPLETED,
    VOIDED,
    REFUNDED
}

enum class StockMovementType {
    STOCK_IN,
    SALE,
    VOID_RESTORE,
    REFUND_RESTORE,
    ADJUSTMENT
}

enum class LedgerEntryType {
    SALE_REVENUE,
    COGS,
    EXPENSE,
    OTHER_INCOME,
    CUSTOMER_CREDIT,
    CUSTOMER_PAYMENT,
    SUPPLIER_PAYABLE,
    SUPPLIER_PAYMENT,
    REFUND,
    VOID_REVERSAL
}

enum class LedgerDirection {
    DEBIT,
    CREDIT
}

enum class RestockOrderStatus {
    DRAFT,
    ORDERED,
    RECEIVED,
    CANCELLED
}

enum class ReceiptWidth(val paperWidthMm: Int, val charactersPerLine: Int) {
    MM_58(58, 32),
    MM_80(80, 48)
}
