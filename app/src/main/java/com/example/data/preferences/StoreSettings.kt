package com.example.data.preferences

import com.example.data.local.entity.ReceiptWidth

data class StoreSettings(
    val storeName: String = "Viensco Mart",
    val storeAddress: String = "",
    val storePhone: String = "",
    val currencyCode: String = "USD",
    val currencySymbol: String = "$",
    val minorUnitDigits: Int = 2,
    val taxRateBps: Int = 0,
    val receiptWidth: ReceiptWidth = ReceiptWidth.MM_58,
    val receiptHeader: String = "Thank you for shopping at Viensco Mart!",
    val receiptFooter: String = "Goods sold in good condition are non-returnable without receipt.",
    val includeSignatureOnReceipts: Boolean = true,
    val signatureLabel: String = "Authorized Signature",
    val selectedPrinterName: String? = null,
    val selectedPrinterAddress: String? = null,
    val autoLockMinutes: Int = 5,
    val lastBackupEpochMs: Long = 0L,
    val backupReminderDays: Int = 7
)
