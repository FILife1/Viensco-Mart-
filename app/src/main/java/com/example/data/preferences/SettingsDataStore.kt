package com.example.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.data.local.entity.ReceiptWidth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val STORE_NAME = stringPreferencesKey("store_name")
        val STORE_ADDRESS = stringPreferencesKey("store_address")
        val STORE_PHONE = stringPreferencesKey("store_phone")
        val CURRENCY_CODE = stringPreferencesKey("currency_code")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val MINOR_UNIT_DIGITS = intPreferencesKey("minor_unit_digits")
        val TAX_RATE_BPS = intPreferencesKey("tax_rate_bps")
        val RECEIPT_WIDTH = stringPreferencesKey("receipt_width")
        val RECEIPT_HEADER = stringPreferencesKey("receipt_header")
        val RECEIPT_FOOTER = stringPreferencesKey("receipt_footer")
        val INCLUDE_SIGNATURE = booleanPreferencesKey("include_signature_on_receipts")
        val SIGNATURE_LABEL = stringPreferencesKey("signature_label")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val PRINTER_ADDRESS = stringPreferencesKey("printer_address")
        val AUTO_LOCK_MINUTES = intPreferencesKey("auto_lock_minutes")
        val LAST_BACKUP_EPOCH_MS = longPreferencesKey("last_backup_epoch_ms")
        val BACKUP_REMINDER_DAYS = intPreferencesKey("backup_reminder_days")
    }

    val settingsFlow: Flow<StoreSettings> = dataStore.data.map { prefs ->
        val widthName = prefs[Keys.RECEIPT_WIDTH]
        val receiptWidth = widthName
            ?.let { runCatching { ReceiptWidth.valueOf(it) }.getOrNull() }
            ?: ReceiptWidth.MM_58
        StoreSettings(
            storeName = prefs[Keys.STORE_NAME] ?: "Viensco Mart",
            storeAddress = prefs[Keys.STORE_ADDRESS] ?: "",
            storePhone = prefs[Keys.STORE_PHONE] ?: "",
            currencyCode = prefs[Keys.CURRENCY_CODE] ?: "USD",
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "$",
            minorUnitDigits = prefs[Keys.MINOR_UNIT_DIGITS] ?: 2,
            taxRateBps = prefs[Keys.TAX_RATE_BPS] ?: 0,
            receiptWidth = receiptWidth,
            receiptHeader = prefs[Keys.RECEIPT_HEADER] ?: "Thank you for shopping at Viensco Mart!",
            receiptFooter = prefs[Keys.RECEIPT_FOOTER]
                ?: "Goods sold in good condition are non-returnable without receipt.",
            includeSignatureOnReceipts = prefs[Keys.INCLUDE_SIGNATURE] ?: true,
            signatureLabel = prefs[Keys.SIGNATURE_LABEL] ?: "Authorized Signature",
            selectedPrinterName = prefs[Keys.PRINTER_NAME],
            selectedPrinterAddress = prefs[Keys.PRINTER_ADDRESS],
            autoLockMinutes = prefs[Keys.AUTO_LOCK_MINUTES] ?: 5,
            lastBackupEpochMs = prefs[Keys.LAST_BACKUP_EPOCH_MS] ?: 0L,
            backupReminderDays = prefs[Keys.BACKUP_REMINDER_DAYS] ?: 7
        )
    }

    suspend fun updateStoreProfile(
        storeName: String,
        storeAddress: String,
        storePhone: String,
        currencyCode: String,
        currencySymbol: String,
        minorUnitDigits: Int,
        taxRateBps: Int
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.STORE_NAME] = storeName.trim().ifEmpty { "Viensco Mart" }
            prefs[Keys.STORE_ADDRESS] = storeAddress.trim()
            prefs[Keys.STORE_PHONE] = storePhone.trim()
            prefs[Keys.CURRENCY_CODE] = currencyCode.trim().uppercase().ifEmpty { "USD" }
            prefs[Keys.CURRENCY_SYMBOL] = currencySymbol.trim().ifEmpty { "$" }
            prefs[Keys.MINOR_UNIT_DIGITS] = minorUnitDigits.coerceIn(0, 3)
            prefs[Keys.TAX_RATE_BPS] = taxRateBps.coerceIn(0, 5000)
        }
    }

    suspend fun updateReceiptPreferences(
        receiptWidth: ReceiptWidth,
        receiptHeader: String,
        receiptFooter: String,
        includeSignatureOnReceipts: Boolean,
        signatureLabel: String
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.RECEIPT_WIDTH] = receiptWidth.name
            prefs[Keys.RECEIPT_HEADER] = receiptHeader.trim()
            prefs[Keys.RECEIPT_FOOTER] = receiptFooter.trim()
            prefs[Keys.INCLUDE_SIGNATURE] = includeSignatureOnReceipts
            prefs[Keys.SIGNATURE_LABEL] = signatureLabel.trim().ifEmpty { "Authorized Signature" }
        }
    }

    suspend fun updateSelectedPrinter(name: String?, address: String?) {
        dataStore.edit { prefs ->
            if (name.isNullOrBlank() || address.isNullOrBlank()) {
                prefs.remove(Keys.PRINTER_NAME)
                prefs.remove(Keys.PRINTER_ADDRESS)
            } else {
                prefs[Keys.PRINTER_NAME] = name
                prefs[Keys.PRINTER_ADDRESS] = address
            }
        }
    }

    suspend fun updateAutoLockMinutes(minutes: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.AUTO_LOCK_MINUTES] = minutes.coerceIn(1, 120)
        }
    }

    suspend fun recordBackupTimestamp(epochMs: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_EPOCH_MS] = epochMs
        }
    }
}
