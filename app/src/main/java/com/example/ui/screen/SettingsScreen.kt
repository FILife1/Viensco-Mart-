package com.example.ui.screen

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.entity.ReceiptWidth
import com.example.ui.components.PermissionDeniedCard
import com.example.ui.components.StatusFeedbackBanner
import com.example.ui.viewmodel.SettingsUiState

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onSaveStoreProfile: (
        storeName: String,
        storeAddress: String,
        storePhone: String,
        currencyCode: String,
        currencySymbol: String,
        minorUnitDigits: Int,
        taxRateBps: Int
    ) -> Unit,
    onSaveReceiptPreferences: (
        receiptWidth: ReceiptWidth,
        receiptHeader: String,
        receiptFooter: String,
        includeSignatureOnReceipts: Boolean,
        signatureLabel: String
    ) -> Unit,
    onLoadPairedPrinters: () -> Unit,
    onSelectPrinter: (name: String?, address: String?) -> Unit,
    onTestPrint: () -> Unit,
    onUpdateAutoLockMinutes: (Int) -> Unit,
    onExportBackup: (Uri, String?) -> Unit,
    onImportBackup: (Uri, String?) -> Unit,
    onClearMessages: () -> Unit
) {
    val context = LocalContext.current
    val settings = uiState.settings

    var storeName by remember(settings.storeName) { mutableStateOf(settings.storeName) }
    var storeAddress by remember(settings.storeAddress) { mutableStateOf(settings.storeAddress) }
    var storePhone by remember(settings.storePhone) { mutableStateOf(settings.storePhone) }
    var currencyCode by remember(settings.currencyCode) { mutableStateOf(settings.currencyCode) }
    var currencySymbol by remember(settings.currencySymbol) { mutableStateOf(settings.currencySymbol) }
    var minorDigitsText by remember(settings.minorUnitDigits) {
        mutableStateOf(settings.minorUnitDigits.toString())
    }
    var taxPercentText by remember(settings.taxRateBps) {
        mutableStateOf((settings.taxRateBps / 100.0).toString())
    }

    var receiptWidth by remember(settings.receiptWidth) { mutableStateOf(settings.receiptWidth) }
    var receiptHeader by remember(settings.receiptHeader) { mutableStateOf(settings.receiptHeader) }
    var receiptFooter by remember(settings.receiptFooter) { mutableStateOf(settings.receiptFooter) }
    var includeSignature by remember(settings.includeSignatureOnReceipts) {
        mutableStateOf(settings.includeSignatureOnReceipts)
    }
    var signatureLabel by remember(settings.signatureLabel) { mutableStateOf(settings.signatureLabel) }

    var printerName by remember(settings.selectedPrinterName) {
        mutableStateOf(settings.selectedPrinterName.orEmpty())
    }
    var printerAddress by remember(settings.selectedPrinterAddress) {
        mutableStateOf(settings.selectedPrinterAddress.orEmpty())
    }
    var backupPassphrase by remember { mutableStateOf("") }

    var hasBtConnect by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasBtConnect = results[Manifest.permission.BLUETOOTH_CONNECT] == true ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        if (hasBtConnect) {
            onLoadPairedPrinters()
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            onExportBackup(uri, backupPassphrase.takeIf { it.isNotBlank() })
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportBackup(uri, backupPassphrase.takeIf { it.isNotBlank() })
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StatusFeedbackBanner(
                statusMessage = uiState.statusMessage,
                errorMessage = uiState.errorMessage,
                onDismiss = onClearMessages
            )
        }

        item {
            SettingsCard(title = stringResource(R.string.settings_store_profile)) {
                OutlinedTextField(
                    value = storeName,
                    onValueChange = { storeName = it },
                    label = { Text(stringResource(R.string.label_store_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = storeAddress,
                    onValueChange = { storeAddress = it },
                    label = { Text(stringResource(R.string.label_store_address)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = storePhone,
                    onValueChange = { storePhone = it },
                    label = { Text(stringResource(R.string.label_store_phone)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currencyCode,
                        onValueChange = { currencyCode = it },
                        label = { Text(stringResource(R.string.label_currency_code)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = currencySymbol,
                        onValueChange = { currencySymbol = it },
                        label = { Text(stringResource(R.string.label_currency_symbol)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minorDigitsText,
                        onValueChange = { if (it.all { ch -> ch.isDigit() }) minorDigitsText = it },
                        label = { Text(stringResource(R.string.label_minor_digits)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = taxPercentText,
                        onValueChange = { taxPercentText = it },
                        label = { Text(stringResource(R.string.label_tax_percent)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Button(
                    onClick = {
                        val digits = (minorDigitsText.toIntOrNull() ?: 2).coerceIn(0, 3)
                        val bps = ((taxPercentText.toDoubleOrNull() ?: 0.0) * 100.0).toInt().coerceAtLeast(0)
                        onSaveStoreProfile(
                            storeName,
                            storeAddress,
                            storePhone,
                            currencyCode,
                            currencySymbol,
                            digits,
                            bps
                        )
                    },
                    modifier = Modifier.testTag("settings_save_profile_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }

        item {
            SettingsCard(title = stringResource(R.string.settings_receipt_section)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReceiptWidth.entries.forEach { width ->
                        FilterChip(
                            selected = receiptWidth == width,
                            onClick = { receiptWidth = width },
                            label = { Text("${width.paperWidthMm}mm") }
                        )
                    }
                }
                OutlinedTextField(
                    value = receiptHeader,
                    onValueChange = { receiptHeader = it },
                    label = { Text(stringResource(R.string.label_receipt_header)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = receiptFooter,
                    onValueChange = { receiptFooter = it },
                    label = { Text(stringResource(R.string.label_receipt_footer)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.label_include_signature),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Switch(
                        checked = includeSignature,
                        onCheckedChange = { includeSignature = it },
                        modifier = Modifier.testTag("settings_include_signature_switch")
                    )
                }
                OutlinedTextField(
                    value = signatureLabel,
                    onValueChange = { signatureLabel = it },
                    label = { Text(stringResource(R.string.label_signature_caption)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                AuthorizedSignatureBlock(
                    signatureLabel = signatureLabel,
                    includeCustomerLine = false
                )
                Button(
                    onClick = {
                        onSaveReceiptPreferences(
                            receiptWidth,
                            receiptHeader,
                            receiptFooter,
                            includeSignature,
                            signatureLabel
                        )
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }

                if (!hasBtConnect && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PermissionDeniedCard(
                        message = stringResource(R.string.printer_not_connected),
                        onRequestPermission = {
                            btPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.BLUETOOTH_CONNECT,
                                    Manifest.permission.BLUETOOTH_SCAN
                                )
                            )
                        }
                    )
                }

                if (uiState.pairedPrinters.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.pairedPrinters.forEach { device ->
                            FilterChip(
                                selected = printerAddress == device.address,
                                onClick = {
                                    printerName = device.name
                                    printerAddress = device.address
                                    onSelectPrinter(device.name, device.address)
                                },
                                label = { Text("${device.name} (${device.address})") }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = printerName,
                    onValueChange = { printerName = it },
                    label = { Text(stringResource(R.string.label_printer_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = printerAddress,
                    onValueChange = { printerAddress = it },
                    label = { Text(stringResource(R.string.label_printer_address)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (hasBtConnect) {
                                onLoadPairedPrinters()
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                btPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.BLUETOOTH_CONNECT,
                                        Manifest.permission.BLUETOOTH_SCAN
                                    )
                                )
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_scan_printers))
                    }
                    OutlinedButton(
                        onClick = {
                            onSelectPrinter(
                                printerName.ifBlank { null },
                                printerAddress.ifBlank { null }
                            )
                        }
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                    OutlinedButton(
                        onClick = onTestPrint,
                        enabled = !uiState.isBusy
                    ) {
                        Text(stringResource(R.string.action_test_print))
                    }
                }
            }
        }

        item {
            SettingsCard(title = stringResource(R.string.settings_security_section)) {
                Text(
                    text = stringResource(R.string.label_auto_lock_minutes),
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 5, 10, 15, 30).forEach { mins ->
                        FilterChip(
                            selected = settings.autoLockMinutes == mins,
                            onClick = { onUpdateAutoLockMinutes(mins) },
                            label = { Text("${mins}m") }
                        )
                    }
                }
            }
        }

        item {
            SettingsCard(title = stringResource(R.string.settings_backup_section)) {
                Text(
                    text = if (uiState.isBackupOverdue) {
                        stringResource(R.string.dashboard_backup_never)
                    } else {
                        stringResource(R.string.backup_restore_warning)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = backupPassphrase,
                    onValueChange = { backupPassphrase = it },
                    label = { Text(stringResource(R.string.label_backup_passphrase)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_backup_passphrase_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            exportBackupLauncher.launch("viensco-mart-backup-${System.currentTimeMillis()}.zip")
                        },
                        enabled = !uiState.isBusy,
                        modifier = Modifier.testTag("settings_export_backup_button")
                    ) {
                        Text(stringResource(R.string.action_export_backup))
                    }
                    OutlinedButton(
                        onClick = {
                            importBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        enabled = !uiState.isBusy,
                        modifier = Modifier.testTag("settings_import_backup_button")
                    ) {
                        Text(stringResource(R.string.action_import_backup))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
