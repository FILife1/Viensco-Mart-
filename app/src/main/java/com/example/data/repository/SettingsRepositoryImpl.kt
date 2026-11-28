package com.example.data.repository

import com.example.data.local.entity.ReceiptWidth
import com.example.data.local.entity.UserRole
import com.example.data.preferences.SettingsDataStore
import com.example.data.preferences.StoreSettings
import com.example.domain.model.UnauthorizedActionException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val auditRepository: AuditRepository
) : SettingsRepository {

    override val settings: Flow<StoreSettings> = settingsDataStore.settingsFlow

    override suspend fun getCurrentSettings(): StoreSettings = settings.first()

    override suspend fun updateStoreProfile(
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
    ) {
        requireAdmin(actorRole)
        settingsDataStore.updateStoreProfile(
            storeName = storeName,
            storeAddress = storeAddress,
            storePhone = storePhone,
            currencyCode = currencyCode,
            currencySymbol = currencySymbol,
            minorUnitDigits = minorUnitDigits,
            taxRateBps = taxRateBps
        )
        auditRepository.recordAction(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            action = "SETTINGS_STORE_UPDATED",
            targetType = "SETTINGS",
            details = "Updated store=$storeName, currency=$currencyCode ($currencySymbol), taxBps=$taxRateBps"
        )
    }

    override suspend fun updateReceiptPreferences(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        receiptWidth: ReceiptWidth,
        receiptHeader: String,
        receiptFooter: String,
        includeSignatureOnReceipts: Boolean,
        signatureLabel: String
    ) {
        requireAdmin(actorRole)
        settingsDataStore.updateReceiptPreferences(
            receiptWidth = receiptWidth,
            receiptHeader = receiptHeader,
            receiptFooter = receiptFooter,
            includeSignatureOnReceipts = includeSignatureOnReceipts,
            signatureLabel = signatureLabel
        )
        auditRepository.recordAction(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            action = "SETTINGS_RECEIPT_UPDATED",
            targetType = "SETTINGS",
            details = "Updated receipt width=${receiptWidth.paperWidthMm}mm, signature=${includeSignatureOnReceipts}"
        )
    }

    override suspend fun updateSelectedPrinter(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        name: String?,
        address: String?
    ) {
        requireAdmin(actorRole)
        settingsDataStore.updateSelectedPrinter(name, address)
        auditRepository.recordAction(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            action = "SETTINGS_PRINTER_UPDATED",
            targetType = "SETTINGS",
            details = "Selected printer=${name ?: "None"} (${address ?: "N/A"})"
        )
    }

    override suspend fun updateAutoLockMinutes(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        minutes: Int
    ) {
        requireAdmin(actorRole)
        settingsDataStore.updateAutoLockMinutes(minutes)
        auditRepository.recordAction(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            action = "SETTINGS_AUTOLOCK_UPDATED",
            targetType = "SETTINGS",
            details = "Updated auto-lock timeout to $minutes minutes"
        )
    }

    override suspend fun recordBackupCompleted(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole
    ) {
        requireAdmin(actorRole)
        val now = System.currentTimeMillis()
        settingsDataStore.recordBackupTimestamp(now)
        auditRepository.recordAction(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            action = "BACKUP_EXPORTED",
            targetType = "DATABASE",
            details = "Exported encrypted/offline backup archive"
        )
    }

    private fun requireAdmin(role: UserRole) {
        if (role != UserRole.ADMIN) {
            throw UnauthorizedActionException("Only an Admin can modify store settings.")
        }
    }
}
