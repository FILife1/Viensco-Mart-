package com.example.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.SaleStatus
import com.example.data.preferences.StoreSettings
import com.example.domain.model.SaleWithItems
import com.example.domain.util.MoneyMath
import com.example.security.BiometricAuthHelper
import com.example.ui.components.AdminOverrideDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusFeedbackBanner
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SalesHistoryScreen(
    salesHistory: List<SaleWithItems>,
    settings: StoreSettings,
    isCurrentUserAdmin: Boolean,
    biometricAuthHelper: BiometricAuthHelper,
    statusMessage: String?,
    errorMessage: String?,
    onVoidOrRefundSale: (
        saleId: Long,
        newStatus: SaleStatus,
        reason: String,
        adminPinOverride: String?,
        biometricAdminApproved: Boolean
    ) -> Unit,
    onPrintReceipt: (SaleWithItems) -> Unit,
    onShareReceiptPdf: (android.content.Context, SaleWithItems) -> Unit,
    onShareReceiptImage: (android.content.Context, SaleWithItems) -> Unit,
    onClearMessages: () -> Unit
) {
    val context = LocalContext.current
    var selectedReceiptSale by remember { mutableStateOf<SaleWithItems?>(null) }
    var pendingReversal by remember { mutableStateOf<Pair<SaleWithItems, SaleStatus>?>(null) }
    var pendingReversalReason by remember { mutableStateOf("") }
    var showOverridePrompt by remember { mutableStateOf(false) }

    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
    }

    if (selectedReceiptSale != null) {
        ReceiptPreviewDialog(
            saleWithItems = selectedReceiptSale!!,
            settings = settings,
            onPrintClick = onPrintReceipt,
            onSharePdfClick = { onShareReceiptPdf(context, it) },
            onShareImageClick = { onShareReceiptImage(context, it) },
            onDismiss = { selectedReceiptSale = null }
        )
    }

    if (pendingReversal != null && !showOverridePrompt) {
        val (saleWrapper, targetStatus) = pendingReversal!!
        AlertDialog(
            onDismissRequest = {
                pendingReversal = null
                pendingReversalReason = ""
            },
            title = {
                Text(
                    if (targetStatus == SaleStatus.VOIDED) {
                        "${stringResource(R.string.action_void)}: ${saleWrapper.sale.receiptNumber}"
                    } else {
                        "${stringResource(R.string.action_refund)}: ${saleWrapper.sale.receiptNumber}"
                    }
                )
            },
            text = {
                OutlinedTextField(
                    value = pendingReversalReason,
                    onValueChange = { pendingReversalReason = it },
                    label = { Text(stringResource(R.string.label_reason)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isCurrentUserAdmin) {
                            onVoidOrRefundSale(
                                saleWrapper.sale.id,
                                targetStatus,
                                pendingReversalReason,
                                null,
                                false
                            )
                            pendingReversal = null
                            pendingReversalReason = ""
                        } else {
                            showOverridePrompt = true
                        }
                    },
                    enabled = pendingReversalReason.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingReversal = null
                        pendingReversalReason = ""
                    }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showOverridePrompt && pendingReversal != null) {
        val (saleWrapper, targetStatus) = pendingReversal!!
        AdminOverrideDialog(
            actionLabel = "${targetStatus.name} ${saleWrapper.sale.receiptNumber}",
            biometricAuthHelper = biometricAuthHelper,
            onConfirmPin = { pin ->
                onVoidOrRefundSale(
                    saleWrapper.sale.id,
                    targetStatus,
                    pendingReversalReason,
                    pin,
                    false
                )
                showOverridePrompt = false
                pendingReversal = null
                pendingReversalReason = ""
            },
            onBiometricApproved = {
                onVoidOrRefundSale(
                    saleWrapper.sale.id,
                    targetStatus,
                    pendingReversalReason,
                    null,
                    true
                )
                showOverridePrompt = false
                pendingReversal = null
                pendingReversalReason = ""
            },
            onDismiss = {
                showOverridePrompt = false
                pendingReversal = null
                pendingReversalReason = ""
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        StatusFeedbackBanner(
            statusMessage = statusMessage,
            errorMessage = errorMessage,
            onDismiss = onClearMessages,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        if (salesHistory.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Outlined.ReceiptLong,
                title = stringResource(R.string.sales_history_title),
                subtitle = stringResource(R.string.sales_history_empty),
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(salesHistory, key = { it.sale.id }) { wrapper ->
                    val sale = wrapper.sale
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        modifier = Modifier.testTag("sale_history_card_${sale.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sale.receiptNumber, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${dateFormatter.format(Instant.ofEpochMilli(sale.createdAtEpochMs))} • ${sale.cashierName} • ${sale.paymentMethod.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = MoneyMath.formatMinor(
                                            sale.totalMinor,
                                            settings.currencySymbol,
                                            settings.minorUnitDigits
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    AssistChip(onClick = {}, label = { Text(sale.status.name) })
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { selectedReceiptSale = wrapper }) {
                                    Icon(Icons.Outlined.Print, contentDescription = null)
                                    Text("  ${stringResource(R.string.action_reprint)}")
                                }
                                if (sale.status == SaleStatus.COMPLETED) {
                                    TextButton(
                                        onClick = {
                                            pendingReversal = wrapper to SaleStatus.VOIDED
                                        }
                                    ) {
                                        Text(stringResource(R.string.action_void))
                                    }
                                    TextButton(
                                        onClick = {
                                            pendingReversal = wrapper to SaleStatus.REFUNDED
                                        }
                                    ) {
                                        Text(stringResource(R.string.action_refund))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
