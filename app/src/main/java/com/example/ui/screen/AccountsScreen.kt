package com.example.ui.screen

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.ReceiptWidth
import com.example.domain.util.MoneyMath
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusFeedbackBanner
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.AccountingPeriodFilter
import com.example.ui.viewmodel.AccountsUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    uiState: AccountsUiState,
    onPeriodFilterChanged: (AccountingPeriodFilter) -> Unit,
    onRecordExpenseOrIncome: (isExpense: Boolean, amountMinor: Long, description: String) -> Unit,
    onRecordCustomerPayment: (customerId: Long, amountMinor: Long, notes: String) -> Unit,
    onRecordSupplierPayment: (supplierId: Long, amountMinor: Long, notes: String) -> Unit,
    onCloseDailyCashDrawer: (openingFloatMinor: Long, countedCashMinor: Long, notes: String?) -> Unit,
    onGenerateAuditReport: (ReceiptWidth?) -> Unit,
    onPrintAuditReport: (String) -> Unit,
    onDismissAuditReport: () -> Unit,
    onClearMessages: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) }
    var ledgerEntryModeIsExpense by remember { mutableStateOf<Boolean?>(null) }
    var payingCustomerId by remember { mutableStateOf<Long?>(null) }
    var payingSupplierId by remember { mutableStateOf<Long?>(null) }
    var showCloseDrawerDialog by remember { mutableStateOf(false) }

    val currency = uiState.settings.currencySymbol
    val digits = uiState.settings.minorUnitDigits
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
    }

    if (ledgerEntryModeIsExpense != null) {
        val isExp = ledgerEntryModeIsExpense!!
        AmountNotesDialog(
            title = if (isExp) stringResource(R.string.action_add_expense) else stringResource(R.string.action_add_income),
            primaryLabel = stringResource(R.string.label_selling_price),
            secondaryLabel = stringResource(R.string.label_reason),
            minorUnitDigits = digits,
            onConfirm = { amountMinor, desc ->
                onRecordExpenseOrIncome(isExp, amountMinor, desc)
                ledgerEntryModeIsExpense = null
            },
            onDismiss = { ledgerEntryModeIsExpense = null }
        )
    }

    if (payingCustomerId != null) {
        AmountNotesDialog(
            title = stringResource(R.string.action_record_payment),
            primaryLabel = stringResource(R.string.pos_paid_amount),
            secondaryLabel = stringResource(R.string.label_notes),
            minorUnitDigits = digits,
            onConfirm = { amountMinor, notes ->
                onRecordCustomerPayment(payingCustomerId!!, amountMinor, notes)
                payingCustomerId = null
            },
            onDismiss = { payingCustomerId = null }
        )
    }

    if (payingSupplierId != null) {
        AmountNotesDialog(
            title = stringResource(R.string.action_record_payment),
            primaryLabel = stringResource(R.string.pos_paid_amount),
            secondaryLabel = stringResource(R.string.label_notes),
            minorUnitDigits = digits,
            onConfirm = { amountMinor, notes ->
                onRecordSupplierPayment(payingSupplierId!!, amountMinor, notes)
                payingSupplierId = null
            },
            onDismiss = { payingSupplierId = null }
        )
    }

    if (showCloseDrawerDialog) {
        var openingText by remember { mutableStateOf("0") }
        var countedText by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCloseDrawerDialog = false },
            title = { Text(stringResource(R.string.accounts_eod_cash)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = openingText,
                        onValueChange = { openingText = it },
                        label = { Text(stringResource(R.string.label_opening_float)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = countedText,
                        onValueChange = { countedText = it },
                        label = { Text(stringResource(R.string.label_counted_cash)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(stringResource(R.string.label_notes)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val opening = MoneyMath.parseMajorToMinor(openingText.ifBlank { "0" }, digits) ?: 0L
                        val counted = MoneyMath.parseMajorToMinor(countedText, digits) ?: 0L
                        onCloseDailyCashDrawer(opening, counted, notes.ifBlank { null })
                        showCloseDrawerDialog = false
                    },
                    enabled = countedText.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloseDrawerDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (uiState.generatedAuditReport != null) {
        val report = uiState.generatedAuditReport
        AlertDialog(
            onDismissRequest = onDismissAuditReport,
            title = { Text(stringResource(R.string.audit_report_title)) },
            text = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    Text(
                        text = report,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!uiState.settings.selectedPrinterAddress.isNullOrBlank()) {
                        OutlinedButton(onClick = { onPrintAuditReport(report) }) {
                            Icon(Icons.Outlined.Print, contentDescription = null)
                            Text("  ${stringResource(R.string.action_print_receipt)}")
                        }
                    }
                    Button(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Viensco Mart Audit Report")
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, null))
                        }
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null)
                        Text("  ${stringResource(R.string.action_share_receipt)}")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAuditReport) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        StatusFeedbackBanner(
            statusMessage = uiState.statusMessage,
            errorMessage = uiState.errorMessage,
            onDismiss = onClearMessages,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = uiState.periodFilter == AccountingPeriodFilter.TODAY,
                onClick = { onPeriodFilterChanged(AccountingPeriodFilter.TODAY) },
                label = { Text(stringResource(R.string.period_today)) }
            )
            FilterChip(
                selected = uiState.periodFilter == AccountingPeriodFilter.THIS_MONTH,
                onClick = { onPeriodFilterChanged(AccountingPeriodFilter.THIS_MONTH) },
                label = { Text(stringResource(R.string.period_this_month)) }
            )
        }

        PrimaryTabRow(selectedTabIndex = activeTab) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text(stringResource(R.string.accounts_tab_overview)) }
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = { Text(stringResource(R.string.accounts_tab_balances)) }
            )
            Tab(
                selected = activeTab == 2,
                onClick = { activeTab = 2 },
                text = { Text(stringResource(R.string.accounts_tab_audit)) }
            )
        }

        when (activeTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            maxItemsInEachRow = 2
                        ) {
                            AccountMetricTile(
                                label = stringResource(R.string.accounts_revenue),
                                value = MoneyMath.formatMinor(uiState.summary.revenueMinor, currency, digits),
                                modifier = Modifier.weight(1f)
                            )
                            AccountMetricTile(
                                label = stringResource(R.string.accounts_cogs),
                                value = MoneyMath.formatMinor(uiState.summary.cogsMinor, currency, digits),
                                modifier = Modifier.weight(1f)
                            )
                            AccountMetricTile(
                                label = stringResource(R.string.accounts_gross_profit),
                                value = MoneyMath.formatMinor(uiState.summary.grossProfitMinor, currency, digits),
                                modifier = Modifier.weight(1f)
                            )
                            AccountMetricTile(
                                label = stringResource(R.string.accounts_net_profit),
                                value = MoneyMath.formatMinor(uiState.summary.netProfitMinor, currency, digits),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { ledgerEntryModeIsExpense = true },
                                modifier = Modifier.testTag("accounts_add_expense_button")
                            ) {
                                Text(stringResource(R.string.action_add_expense))
                            }
                            OutlinedButton(
                                onClick = { ledgerEntryModeIsExpense = false },
                                modifier = Modifier.testTag("accounts_add_income_button")
                            ) {
                                Text(stringResource(R.string.action_add_income))
                            }
                        }
                    }

                    item {
                        Text(
                            text = stringResource(R.string.accounts_top_sellers),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    items(uiState.topSellers, key = { it.productId }) { seller ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(seller.productName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${seller.totalQuantitySold} sold • ${
                                        MoneyMath.formatMinor(seller.totalRevenueMinor, currency, digits)
                                    }",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    item {
                        Text(
                            text = stringResource(R.string.accounts_ledger),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    items(uiState.ledgerEntries, key = { it.id }) { entry ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.entryType.name, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        text = entry.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = MoneyMath.formatMinor(entry.amountMinor, currency, digits),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Button(
                            onClick = { showCloseDrawerDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.action_close_drawer))
                        }
                    }

                    item {
                        Text(
                            text = stringResource(R.string.accounts_receivables),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    items(uiState.customers, key = { "cust_${it.id}" }) { customer ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(customer.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = MoneyMath.formatMinor(customer.creditBalanceMinor, currency, digits),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (customer.creditBalanceMinor > 0L) {
                                    OutlinedButton(onClick = { payingCustomerId = customer.id }) {
                                        Text(stringResource(R.string.action_record_payment))
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = stringResource(R.string.accounts_payables),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    items(uiState.suppliers, key = { "sup_${it.id}" }) { supplier ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(supplier.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = MoneyMath.formatMinor(supplier.balancePayableMinor, currency, digits),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                if (supplier.balancePayableMinor > 0L) {
                                    OutlinedButton(onClick = { payingSupplierId = supplier.id }) {
                                        Text(stringResource(R.string.action_record_payment))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onGenerateAuditReport(ReceiptWidth.MM_58) },
                                modifier = Modifier.testTag("audit_report_58mm_button")
                            ) {
                                Text("58mm ${stringResource(R.string.action_generate_audit_report)}")
                            }
                            OutlinedButton(
                                onClick = { onGenerateAuditReport(ReceiptWidth.MM_80) },
                                modifier = Modifier.testTag("audit_report_80mm_button")
                            ) {
                                Text("80mm")
                            }
                        }
                    }

                    if (uiState.auditLogs.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Outlined.Description,
                                title = stringResource(R.string.accounts_tab_audit),
                                subtitle = stringResource(R.string.audit_logs_empty)
                            )
                        }
                    } else {
                        items(uiState.auditLogs, key = { it.id }) { log ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${log.action} • ${log.actorName}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = log.details,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = dateFormatter.format(Instant.ofEpochMilli(log.createdAtEpochMs)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun AmountNotesDialog(
    title: String,
    primaryLabel: String,
    secondaryLabel: String,
    minorUnitDigits: Int,
    onConfirm: (amountMinor: Long, text: String) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(primaryLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(secondaryLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val minor = MoneyMath.parseMajorToMinor(amountText, minorUnitDigits)
                    if (minor == null || minor <= 0L) {
                        error = "Enter a positive amount."
                    } else {
                        onConfirm(minor, text)
                    }
                }
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
