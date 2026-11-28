package com.example.data.repository

import com.example.data.local.entity.ReceiptWidth
import com.example.data.local.entity.UserRole
import com.example.data.preferences.StoreSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<StoreSettings>
    suspend fun getCurrentSettings(): StoreSettings
    suspend fun updateStoreProfile(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        storeName: String,
        storeAddress: String,
        storePhone: String,
        currencyCode: String,
        currencySymbol: String,
        minorUnitDigits: Int,
        taxRateBps: Int
    )
    suspend fun updateReceiptPreferences(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        receiptWidth: ReceiptWidth,
        receiptHeader: String,
        receiptFooter: String,
        includeSignatureOnReceipts: Boolean = true,
        signatureLabel: String = "Authorized Signature"
    )
    suspend fun updateSelectedPrinter(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        name: String?,
        address: String?
    )
    suspend fun updateAutoLockMinutes(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        minutes: Int
    )
    suspend fun recordBackupCompleted(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole
    )
}
