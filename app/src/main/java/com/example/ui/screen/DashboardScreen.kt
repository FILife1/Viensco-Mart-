package com.example.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.UserRole
import com.example.domain.model.LowStockAlertItem
import com.example.domain.util.MoneyMath
import com.example.security.BiometricAuthHelper
import com.example.ui.components.AdminOverrideDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusFeedbackBanner
import com.example.ui.viewmodel.DashboardUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    biometricAuthHelper: BiometricAuthHelper,
    highlightedRestockProductId: Long?,
    onOpenPos: () -> Unit,
    onOpenBarcodeLookup: () -> Unit,
    onOpenSalesHistory: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenSettingsBackup: () -> Unit,
    onCreateRestockOrder: (productId: Long, adminPinOverride: String?, biometricApproved: Boolean) -> Unit,
    onClearMessages: () -> Unit
) {
    var pendingRestockAlert by remember { mutableStateOf<LowStockAlertItem?>(null) }

    if (pendingRestockAlert != null) {
        val alert = pendingRestockAlert!!
        AdminOverrideDialog(
            actionLabel = "Create Restock Order for ${alert.product.name}",
            biometricAuthHelper = biometricAuthHelper,
            onConfirmPin = { pin ->
                onCreateRestockOrder(alert.product.id, pin, false)
                pendingRestockAlert = null
            },
            onBiometricApproved = {
                onCreateRestockOrder(alert.product.id, null, true)
                pendingRestockAlert = null
            },
            onDismiss = { pendingRestockAlert = null }
        )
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
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = uiState.settings.storeName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.dashboard_welcome, uiState.userName),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                if (uiState.userRole == UserRole.ADMIN) {
                                    stringResource(R.string.dashboard_role_admin)
                                } else {
                                    stringResource(R.string.dashboard_role_sales_rep)
                                }
                            )
                        }
                    )
                }
            }
        }

        if (uiState.isBackupOverdue && uiState.isAdmin) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Backup,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dashboard_backup_overdue_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = if (uiState.daysSinceLastBackup == null) {
                                    stringResource(R.string.dashboard_backup_never)
                                } else {
                                    stringResource(
                                        R.string.dashboard_backup_days_ago,
                                        uiState.daysSinceLastBackup
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenSettingsBackup,
                            modifier = Modifier.testTag("dashboard_backup_now_button")
                        ) {
                            Text(stringResource(R.string.action_go_to_backup))
                        }
                    }
                }
            }
        }

        if (uiState.isAdmin && uiState.todaySummary != null) {
            item {
                val summary = uiState.todaySummary
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    maxItemsInEachRow = 4
                ) {
                    DashboardMetricCard(
                        title = stringResource(R.string.dashboard_today_revenue),
                        value = MoneyMath.formatMinor(
                            summary.revenueMinor,
                            uiState.settings.currencySymbol,
                            uiState.settings.minorUnitDigits
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    DashboardMetricCard(
                        title = stringResource(R.string.dashboard_today_profit),
                        value = MoneyMath.formatMinor(
                            summary.grossProfitMinor,
                            uiState.settings.currencySymbol,
                            uiState.settings.minorUnitDigits
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    DashboardMetricCard(
                        title = stringResource(R.string.dashboard_sales_count),
                        value = summary.completedSalesCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    DashboardMetricCard(
                        title = stringResource(R.string.dashboard_held_carts),
                        value = uiState.heldCartsCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.dashboard_quick_actions),
                    style = MaterialTheme.typography.titleMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionButton(
                        icon = Icons.Outlined.PointOfSale,
                        label = stringResource(R.string.dashboard_action_open_pos),
                        onClick = onOpenPos,
                        testTag = "dashboard_quick_pos"
                    )
                    QuickActionButton(
                        icon = Icons.Outlined.QrCodeScanner,
                        label = stringResource(R.string.dashboard_action_scan_barcode),
                        onClick = onOpenBarcodeLookup,
                        testTag = "dashboard_quick_scan"
                    )
                    QuickActionButton(
                        icon = Icons.Outlined.ReceiptLong,
                        label = stringResource(R.string.dashboard_action_sales_history),
                        onClick = onOpenSalesHistory,
                        testTag = "dashboard_quick_sales"
                    )
                    if (uiState.isAdmin) {
                        QuickActionButton(
                            icon = Icons.Outlined.Inventory2,
                            label = stringResource(R.string.dashboard_action_inventory),
                            onClick = onOpenInventory,
                            testTag = "dashboard_quick_inventory"
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.dashboard_low_stock_title, uiState.lowStockAlerts.size),
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (uiState.lowStockAlerts.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Inventory2,
                    title = stringResource(R.string.dashboard_low_stock_title, 0),
                    subtitle = stringResource(R.string.dashboard_low_stock_empty)
                )
            }
        } else {
            items(uiState.lowStockAlerts, key = { it.product.id }) { alert ->
                val isHighlighted = highlightedRestockProductId == alert.product.id
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighlighted) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = alert.product.name,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "SKU ${alert.product.sku} • ${
                                    stringResource(
                                        R.string.dashboard_stock_badge,
                                        alert.product.stockQty,
                                        alert.product.lowStockThreshold
                                    )
                                }",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (alert.hasOpenRestockOrder) {
                            AssistChip(
                                onClick = {},
                                label = { Text(stringResource(R.string.dashboard_restock_ordered)) }
                            )
                        } else {
                            Button(
                                onClick = {
                                    if (uiState.isAdmin) {
                                        onCreateRestockOrder(alert.product.id, null, false)
                                    } else {
                                        pendingRestockAlert = alert
                                    }
                                },
                                modifier = Modifier.testTag("dashboard_restock_button_${alert.product.id}")
                            ) {
                                Text(stringResource(R.string.action_create_restock_order))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardMetricCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.testTag(testTag)
    ) {
        Icon(imageVector = icon, contentDescription = null)
        Text("  $label")
    }
}
