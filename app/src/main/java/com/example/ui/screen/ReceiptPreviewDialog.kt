package com.example.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.RestockOrderEntity
import com.example.data.local.entity.SaleStatus
import com.example.data.preferences.StoreSettings
import com.example.domain.model.SaleWithItems
import com.example.domain.util.MoneyMath
import com.example.ui.theme.JetBrainsMonoFamily
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun shouldIncludeSignature(saleWithItems: SaleWithItems, settings: StoreSettings): Boolean {
    return settings.includeSignatureOnReceipts ||
        saleWithItems.sale.paymentMethod == PaymentMethod.CREDIT ||
        saleWithItems.sale.status != SaleStatus.COMPLETED
}

@Composable
fun AuthorizedSignatureBlock(
    signatureLabel: String,
    includeCustomerLine: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.img_authorized_signature),
                contentDescription = stringResource(R.string.cd_authorized_signature),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .widthIn(max = 180.dp)
                    .height(52.dp)
            )
            HorizontalDivider(
                modifier = Modifier.widthIn(max = 200.dp),
                color = Color(0xFF44474E)
            )
            Text(
                text = signatureLabel.ifBlank { stringResource(R.string.label_authorized_signature) },
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF1A1C1E),
                fontWeight = FontWeight.Medium
            )
            if (includeCustomerLine) {
                HorizontalDivider(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .widthIn(max = 200.dp),
                    color = Color(0xFF74777F)
                )
                Text(
                    text = stringResource(R.string.label_customer_signature),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF44474E)
                )
            }
        }
    }
}

@Composable
fun ReceiptPreviewDialog(
    saleWithItems: SaleWithItems,
    settings: StoreSettings,
    onPrintClick: (SaleWithItems) -> Unit,
    onSharePdfClick: (SaleWithItems) -> Unit,
    onShareImageClick: (SaleWithItems) -> Unit,
    onDismiss: () -> Unit
) {
    val receiptText = remember(saleWithItems, settings) {
        buildPlainReceiptText(saleWithItems, settings)
    }
    val includeSignature = remember(saleWithItems, settings) {
        shouldIncludeSignature(saleWithItems, settings)
    }
    val isCreditInvoice = saleWithItems.sale.paymentMethod == PaymentMethod.CREDIT
    val hasPrinter = !settings.selectedPrinterAddress.isNullOrBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isCreditInvoice) {
                    stringResource(R.string.invoice_title)
                } else {
                    stringResource(R.string.receipt_title)
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = receiptText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFamily
                            )
                        )
                        if (includeSignature) {
                            AuthorizedSignatureBlock(
                                signatureLabel = settings.signatureLabel,
                                includeCustomerLine = isCreditInvoice,
                                modifier = Modifier.testTag("receipt_signature_block")
                            )
                        }
                    }
                }

                if (!hasPrinter) {
                    Text(
                        text = stringResource(R.string.printer_not_connected),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSharePdfClick(saleWithItems) },
                        modifier = Modifier.testTag("receipt_share_pdf_button")
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                        Text("  ${stringResource(R.string.action_share_pdf)}")
                    }
                    OutlinedButton(
                        onClick = { onShareImageClick(saleWithItems) },
                        modifier = Modifier.testTag("receipt_share_image_button")
                    ) {
                        Icon(Icons.Outlined.Image, contentDescription = null)
                        Text("  ${stringResource(R.string.action_share_image)}")
                    }
                }
            }
        },
        confirmButton = {
            if (hasPrinter) {
                Button(
                    onClick = { onPrintClick(saleWithItems) },
                    modifier = Modifier.testTag("receipt_print_button")
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null)
                    Text("  ${stringResource(R.string.action_print_receipt)}")
                }
            } else {
                Button(
                    onClick = { onSharePdfClick(saleWithItems) },
                    modifier = Modifier.testTag("receipt_fallback_pdf_button")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                    Text("  ${stringResource(R.string.action_share_pdf)}")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
fun RestockInvoicePreviewDialog(
    order: RestockOrderEntity,
    supplierName: String?,
    settings: StoreSettings,
    onPrintClick: () -> Unit,
    onSharePdfClick: () -> Unit,
    onShareImageClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val invoiceText = remember(order, supplierName, settings) {
        buildPlainRestockInvoiceText(order, supplierName, settings)
    }
    val hasPrinter = !settings.selectedPrinterAddress.isNullOrBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restock_invoice_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = invoiceText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFamily
                            )
                        )
                        AuthorizedSignatureBlock(
                            signatureLabel = settings.signatureLabel,
                            includeCustomerLine = false,
                            modifier = Modifier.testTag("restock_invoice_signature_block")
                        )
                    }
                }

                if (!hasPrinter) {
                    Text(
                        text = stringResource(R.string.printer_not_connected),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSharePdfClick,
                        modifier = Modifier.testTag("restock_invoice_share_pdf_button")
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                        Text("  ${stringResource(R.string.action_share_pdf)}")
                    }
                    OutlinedButton(
                        onClick = onShareImageClick,
                        modifier = Modifier.testTag("restock_invoice_share_image_button")
                    ) {
                        Icon(Icons.Outlined.Image, contentDescription = null)
                        Text("  ${stringResource(R.string.action_share_image)}")
                    }
                }
            }
        },
        confirmButton = {
            if (hasPrinter) {
                Button(
                    onClick = onPrintClick,
                    modifier = Modifier.testTag("restock_invoice_print_button")
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null)
                    Text("  ${stringResource(R.string.action_print_receipt)}")
                }
            } else {
                Button(
                    onClick = onSharePdfClick,
                    modifier = Modifier.testTag("restock_invoice_fallback_pdf_button")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                    Text("  ${stringResource(R.string.action_share_pdf)}")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

fun buildPlainReceiptText(
    saleWithItems: SaleWithItems,
    settings: StoreSettings
): String {
    val cols = settings.receiptWidth.charactersPerLine
    val divider = "-".repeat(cols)
    val sale = saleWithItems.sale
    val currency = settings.currencySymbol
    val digits = settings.minorUnitDigits
    val dateStr = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(sale.createdAtEpochMs))

    val docType = when {
        sale.status == SaleStatus.VOIDED -> "VOIDED RECEIPT"
        sale.status == SaleStatus.REFUNDED -> "REFUND RECEIPT"
        sale.paymentMethod == PaymentMethod.CREDIT -> "CREDIT INVOICE"
        else -> "SALES RECEIPT"
    }

    return buildString {
        appendLine(settings.storeName.take(cols))
        if (settings.storeAddress.isNotBlank()) appendLine(settings.storeAddress.take(cols))
        if (settings.storePhone.isNotBlank()) appendLine(settings.storePhone.take(cols))
        if (settings.receiptHeader.isNotBlank()) appendLine(settings.receiptHeader.take(cols))
        appendLine(docType.take(cols))
        appendLine(divider)
        appendLine("Receipt: ${sale.receiptNumber}")
        appendLine("Date:    $dateStr")
        appendLine("Cashier: ${sale.cashierName}")
        appendLine("Status:  ${sale.status.name}")
        appendLine(divider)
        saleWithItems.items.forEach { item ->
            appendLine(item.productNameSnapshot.take(cols))
            val qtyLine = "${item.quantity} x ${MoneyMath.formatMinor(item.unitPriceMinorSnapshot, currency, digits)}"
            val totalStr = MoneyMath.formatMinor(item.lineTotalMinor, currency, digits)
            appendLine(formatPairLine(qtyLine, totalStr, cols))
            if (item.itemDiscountMinor > 0L) {
                appendLine(
                    formatPairLine(
                        "  Item Disc",
                        "-${MoneyMath.formatMinor(item.itemDiscountMinor, currency, digits)}",
                        cols
                    )
                )
            }
        }
        appendLine(divider)
        appendLine(formatPairLine("Subtotal", MoneyMath.formatMinor(sale.subtotalMinor, currency, digits), cols))
        if (sale.itemDiscountTotalMinor + sale.cartDiscountMinor > 0L) {
            appendLine(
                formatPairLine(
                    "Discounts",
                    "-${MoneyMath.formatMinor(sale.itemDiscountTotalMinor + sale.cartDiscountMinor, currency, digits)}",
                    cols
                )
            )
        }
        appendLine(formatPairLine("Tax", MoneyMath.formatMinor(sale.taxMinor, currency, digits), cols))
        appendLine(formatPairLine("TOTAL", MoneyMath.formatMinor(sale.totalMinor, currency, digits), cols))
        appendLine(formatPairLine("Method", sale.paymentMethod.name, cols))
        appendLine(formatPairLine("Paid", MoneyMath.formatMinor(sale.paidMinor, currency, digits), cols))
        if (sale.changeMinor > 0L) {
            appendLine(formatPairLine("Change", MoneyMath.formatMinor(sale.changeMinor, currency, digits), cols))
        }
        appendLine(divider)
        if (settings.receiptFooter.isNotBlank()) {
            appendLine(settings.receiptFooter.take(cols))
        }
    }
}

fun buildPlainRestockInvoiceText(
    order: RestockOrderEntity,
    supplierName: String?,
    settings: StoreSettings
): String {
    val cols = settings.receiptWidth.charactersPerLine
    val divider = "-".repeat(cols)
    val currency = settings.currencySymbol
    val digits = settings.minorUnitDigits
    val dateStr = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(order.createdAtEpochMs))
    val estimatedTotal = order.unitCostMinor * order.requestedQty

    return buildString {
        appendLine(settings.storeName.take(cols))
        if (settings.storeAddress.isNotBlank()) appendLine(settings.storeAddress.take(cols))
        if (settings.storePhone.isNotBlank()) appendLine(settings.storePhone.take(cols))
        appendLine("PURCHASE / RESTOCK INVOICE")
        appendLine(divider)
        appendLine("Order #: PO-${order.id}")
        appendLine("Date:    $dateStr")
        appendLine("Status:  ${order.status.name}")
        if (!supplierName.isNullOrBlank()) {
            appendLine("Supplier:${supplierName.take((cols - 9).coerceAtLeast(8))}")
        }
        appendLine(divider)
        appendLine(order.productNameSnapshot.take(cols))
        val qtyLine = "${order.requestedQty} x ${MoneyMath.formatMinor(order.unitCostMinor, currency, digits)}"
        val totalStr = MoneyMath.formatMinor(estimatedTotal, currency, digits)
        appendLine(formatPairLine(qtyLine, totalStr, cols))
        if (!order.notes.isNullOrBlank()) {
            appendLine("Note: ${order.notes.take((cols - 6).coerceAtLeast(8))}")
        }
        appendLine(divider)
        appendLine(formatPairLine("EST. TOTAL", totalStr, cols))
        appendLine(divider)
    }
}

private fun formatPairLine(left: String, right: String, width: Int): String {
    val spaces = (width - left.length - right.length).coerceAtLeast(1)
    return left + " ".repeat(spaces) + right
}
