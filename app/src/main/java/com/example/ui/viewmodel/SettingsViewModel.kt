package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.ReceiptWidth
import com.example.data.preferences.StoreSettings
import com.example.data.repository.AuditRepository
import com.example.data.repository.SettingsRepository
import com.example.hardware.BackupRestoreManager
import com.example.hardware.EscPosBluetoothPrinter
import com.example.hardware.PairedPrinterDevice
import com.example.security.RoleGuard
import com.example.security.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: StoreSettings = StoreSettings(),
    val pairedPrinters: List<PairedPrinterDevice> = emptyList(),
    val isBackupOverdue: Boolean = false,
    val isBusy: Boolean = false,
    val restoreCompletedNeedsRestart: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val auditRepository: AuditRepository,
    private val escPosBluetoothPrinter: EscPosBluetoothPrinter,
    private val backupRestoreManager: BackupRestoreManager,
    private val sessionManager: SessionManager,
    private val roleGuard: RoleGuard
) : ViewModel() {

    private val pairedPrinters = MutableStateFlow<List<PairedPrinterDevice>>(emptyList())
    private val isBusy = MutableStateFlow(false)
    private val restoreCompletedNeedsRestart = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        pairedPrinters,
        combine(isBusy, restoreCompletedNeedsRestart, statusMessage, errorMessage) { busy, restored, status, err ->
            listOf(busy, restored, status, err)
        }
    ) { settings, printers, flags ->
        val now = System.currentTimeMillis()
        val overdueThresholdMs = settings.backupReminderDays * 86_400_000L
        val overdue = settings.lastBackupEpochMs == 0L ||
            (now - settings.lastBackupEpochMs) >= overdueThresholdMs

        SettingsUiState(
            settings = settings,
            pairedPrinters = printers,
            isBackupOverdue = overdue,
            isBusy = flags[0] as Boolean,
            restoreCompletedNeedsRestart = flags[1] as Boolean,
            statusMessage = flags[2] as String?,
            errorMessage = flags[3] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState()
    )

    fun saveStoreProfile(
        storeName: String,
        storeAddress: String,
        storePhone: String,
        currencyCode: String,
        currencySymbol: String,
        minorUnitDigits: Int,
        taxRateBps: Int
    ) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                settingsRepository.updateStoreProfile(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    storeName = storeName,
                    storeAddress = storeAddress,
                    storePhone = storePhone,
                    currencyCode = currencyCode,
                    currencySymbol = currencySymbol,
                    minorUnitDigits = minorUnitDigits,
                    taxRateBps = taxRateBps
                )
                statusMessage.value = "Store settings saved."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to save store settings."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun saveReceiptPreferences(
        receiptWidth: ReceiptWidth,
        receiptHeader: String,
        receiptFooter: String,
        includeSignatureOnReceipts: Boolean,
        signatureLabel: String
    ) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                settingsRepository.updateReceiptPreferences(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    receiptWidth = receiptWidth,
                    receiptHeader = receiptHeader,
                    receiptFooter = receiptFooter,
                    includeSignatureOnReceipts = includeSignatureOnReceipts,
                    signatureLabel = signatureLabel
                )
                statusMessage.value = "Receipt settings saved."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to save receipt settings."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun loadPairedPrinters() {
        sessionManager.recordUserActivity()
        escPosBluetoothPrinter.listPairedDevices()
            .onSuccess { devices ->
                pairedPrinters.value = devices
                statusMessage.value = if (devices.isEmpty()) {
                    "No paired Bluetooth printers found. Pair a printer in Android Bluetooth settings first."
                } else {
                    "Loaded ${devices.size} paired Bluetooth device(s)."
                }
            }
            .onFailure { err ->
                errorMessage.value = err.message ?: "Unable to list Bluetooth devices."
            }
    }

    fun selectBluetoothPrinter(name: String?, address: String?) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            try {
                val admin = roleGuard.requireAdmin()
                settingsRepository.updateSelectedPrinter(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    name = name,
                    address = address
                )
                statusMessage.value = if (name != null) "Printer '$name' selected." else "Printer cleared."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to update printer selection."
            }
        }
    }

    fun testPrintSelectedPrinter() {
        sessionManager.recordUserActivity()
        val settings = uiState.value.settings
        val address = settings.selectedPrinterAddress
        if (address.isNullOrBlank()) {
            errorMessage.value = "Select or enter a Bluetooth printer MAC address first."
            return
        }
        viewModelScope.launch {
            isBusy.value = true
            val cols = settings.receiptWidth.charactersPerLine
            val sample = buildString {
                appendLine(settings.storeName.take(cols))
                appendLine("-".repeat(cols))
                appendLine("ESC/POS TEST PRINT OK")
                appendLine("Width: ${settings.receiptWidth.paperWidthMm}mm ($cols cols)")
                appendLine("-".repeat(cols))
            }
            escPosBluetoothPrinter.printText(address, sample)
                .onSuccess { statusMessage.value = "Test print sent successfully." }
                .onFailure { err -> errorMessage.value = err.message ?: "Test print failed." }
            isBusy.value = false
        }
    }

    fun updateAutoLockMinutes(minutes: Int) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            try {
                val admin = roleGuard.requireAdmin()
                settingsRepository.updateAutoLockMinutes(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    minutes = minutes
                )
                statusMessage.value = "Auto-lock updated to $minutes minute(s)."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to update auto-lock timeout."
            }
        }
    }

    fun exportBackup(destinationUri: Uri, passphrase: String?) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                backupRestoreManager.exportBackupToUri(destinationUri, passphrase).getOrThrow()
                settingsRepository.recordBackupCompleted(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role
                )
                statusMessage.value = if (passphrase.isNullOrBlank()) {
                    "Backup ZIP exported successfully."
                } else {
                    "Encrypted backup ZIP exported successfully."
                }
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Backup export failed."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun importBackup(sourceUri: Uri, passphrase: String?) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                auditRepository.recordAction(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    action = "BACKUP_RESTORE_STARTED",
                    targetType = "SYSTEM",
                    targetId = null,
                    details = "Started offline ZIP database restore"
                )
                backupRestoreManager.importBackupFromUri(sourceUri, passphrase).getOrThrow()
                restoreCompletedNeedsRestart.value = true
                statusMessage.value = "Backup restored! Restart Viensco Mart to reload the restored database."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Backup restore failed."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }
}
