package com.example.ui.screen

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.RestockOrderEntity
import com.example.data.local.entity.RestockOrderStatus
import com.example.domain.util.MoneyMath
import com.example.ui.components.BarcodeLookupDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InventoryGlobalSearchBar
import com.example.ui.components.StatusFeedbackBanner
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.InventoryUiState
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    uiState: InventoryUiState,
    onSearchQueryChange: (String) -> Unit,
    onCategoryFilterChange: (String?) -> Unit,
    onLowStockOnlyChange: (Boolean) -> Unit,
    onFindProductByBarcode: suspend (String) -> ProductEntity?,
    onCompressPickedPhoto: suspend (Uri) -> String?,
    onCompressCapturedPhoto: suspend (ByteArray) -> String?,
    onSelectProductMovements: (Long?) -> Unit,
    onSaveProduct: (
        existingId: Long,
        name: String,
        sku: String,
        barcode: String?,
        category: String,
        priceMinor: Long,
        costMinor: Long,
        stockQty: Int,
        lowStockThreshold: Int,
        photoPath: String?
    ) -> Unit,
    onDeleteProduct: (Long) -> Unit,
    onRecordStockIn: (
        productId: Long,
        quantityAdded: Int,
        unitCostMinor: Long,
        supplierId: Long?,
        addToSupplierPayable: Boolean,
        notes: String
    ) -> Unit,
    onRecordStockAdjustment: (productId: Long, quantityDelta: Int, reason: String) -> Unit,
    onCreateSupplier: (name: String, phone: String?, notes: String?) -> Unit,
    onUpdateRestockOrderStatus: (orderId: Long, status: RestockOrderStatus) -> Unit,
    onPrintRestockInvoice: (RestockOrderEntity, String?) -> Unit,
    onShareRestockInvoicePdf: (Context, RestockOrderEntity, String?) -> Unit,
    onShareRestockInvoiceImage: (Context, RestockOrderEntity, String?) -> Unit,
    onClearMessages: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(0) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showCreateProductDialog by remember { mutableStateOf(false) }
    var prefillBarcodeForNewProduct by remember { mutableStateOf<String?>(null) }
    var stockInProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var adjustProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var movementsProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showCreateSupplierDialog by remember { mutableStateOf(false) }
    var showBarcodeLookup by remember { mutableStateOf(false) }
    var previewInvoiceOrder by remember { mutableStateOf<RestockOrderEntity?>(null) }

    if (showBarcodeLookup) {
        BarcodeLookupDialog(
            onBarcodeSubmitted = { code ->
                showBarcodeLookup = false
                scope.launch {
                    val found = onFindProductByBarcode(code)
                    if (found != null) {
                        onSearchQueryChange(found.sku)
                        editingProduct = found
                    } else {
                        prefillBarcodeForNewProduct = code
                        showCreateProductDialog = true
                    }
                }
            },
            onDismiss = { showBarcodeLookup = false }
        )
    }

    if (showCreateProductDialog || editingProduct != null) {
        ProductEditorDialog(
            existingProduct = editingProduct,
            initialBarcode = prefillBarcodeForNewProduct,
            settings = uiState.settings,
            onCompressPickedPhoto = onCompressPickedPhoto,
            onCompressCapturedPhoto = onCompressCapturedPhoto,
            onSave = { existingId, name, sku, barcode, category, priceMinor, costMinor, stockQty, threshold, photoPath ->
                onSaveProduct(
                    existingId,
                    name,
                    sku,
                    barcode,
                    category,
                    priceMinor,
                    costMinor,
                    stockQty,
                    threshold,
                    photoPath
                )
                showCreateProductDialog = false
                editingProduct = null
                prefillBarcodeForNewProduct = null
            },
            onDismiss = {
                showCreateProductDialog = false
                editingProduct = null
                prefillBarcodeForNewProduct = null
            }
        )
    }

    if (stockInProduct != null) {
        StockInDialog(
            product = stockInProduct!!,
            suppliers = uiState.suppliers,
            settings = uiState.settings,
            onConfirm = { qty, costMinor, supplierId, addPayable, notes ->
                onRecordStockIn(stockInProduct!!.id, qty, costMinor, supplierId, addPayable, notes)
                stockInProduct = null
            },
            onDismiss = { stockInProduct = null }
        )
    }

    if (adjustProduct != null) {
        StockAdjustmentDialog(
            product = adjustProduct!!,
            onConfirm = { delta, reason ->
                onRecordStockAdjustment(adjustProduct!!.id, delta, reason)
                adjustProduct = null
            },
            onDismiss = { adjustProduct = null }
        )
    }

    if (movementsProduct != null) {
        StockMovementsDialog(
            product = movementsProduct!!,
            movements = uiState.selectedProductMovements,
            settings = uiState.settings,
            onDismiss = {
                onSelectProductMovements(null)
                movementsProduct = null
            }
        )
    }

    if (showCreateSupplierDialog) {
        CreateSupplierDialog(
            onConfirm = { name, phone, notes ->
                onCreateSupplier(name, phone, notes)
                showCreateSupplierDialog = false
            },
            onDismiss = { showCreateSupplierDialog = false }
        )
    }

    if (previewInvoiceOrder != null) {
        val order = previewInvoiceOrder!!
        val supplierName = uiState.suppliers.find { it.id == order.supplierId }?.name
        RestockInvoicePreviewDialog(
            order = order,
            supplierName = supplierName,
            settings = uiState.settings,
            onPrintClick = { onPrintRestockInvoice(order, supplierName) },
            onSharePdfClick = { onShareRestockInvoicePdf(context, order, supplierName) },
            onShareImageClick = { onShareRestockInvoiceImage(context, order, supplierName) },
            onDismiss = { previewInvoiceOrder = null }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Global Search Component always accessible at top of Inventory UI
            InventoryGlobalSearchBar(
                query = uiState.searchQuery,
                matchingCount = uiState.products.size,
                totalActiveCount = uiState.totalActiveCount,
                onQueryChange = onSearchQueryChange,
                onScanBarcodeClick = { showBarcodeLookup = true },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )

            StatusFeedbackBanner(
                statusMessage = uiState.statusMessage,
                errorMessage = uiState.errorMessage,
                onDismiss = onClearMessages,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            PrimaryTabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("${stringResource(R.string.inventory_tab_products)} (${uiState.products.size})") },
                    modifier = Modifier.testTag("inventory_tab_products")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("${stringResource(R.string.inventory_tab_restock)} (${uiState.restockOrders.size})") },
                    modifier = Modifier.testTag("inventory_tab_restock")
                )
            }

            if (activeTab == 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = uiState.selectedCategory == null && !uiState.showLowStockOnly,
                        onClick = {
                            onCategoryFilterChange(null)
                            onLowStockOnlyChange(false)
                        },
                        label = { Text(stringResource(R.string.inventory_filter_all)) }
                    )
                    FilterChip(
                        selected = uiState.showLowStockOnly,
                        onClick = { onLowStockOnlyChange(!uiState.showLowStockOnly) },
                        label = { Text(stringResource(R.string.inventory_filter_low_stock)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    uiState.categories.forEach { category ->
                        FilterChip(
                            selected = uiState.selectedCategory.equals(category, ignoreCase = true),
                            onClick = {
                                val next = if (uiState.selectedCategory.equals(category, ignoreCase = true)) {
                                    null
                                } else {
                                    category
                                }
                                onCategoryFilterChange(next)
                            },
                            label = { Text(category) }
                        )
                    }
                    OutlinedButton(
                        onClick = { showCreateSupplierDialog = true },
                        modifier = Modifier.testTag("inventory_add_supplier_button")
                    ) {
                        Text(stringResource(R.string.action_add_supplier))
                    }
                }

                if (uiState.products.isEmpty()) {
                    val isFiltering = uiState.searchQuery.isNotBlank() ||
                        uiState.selectedCategory != null ||
                        uiState.showLowStockOnly
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = if (isFiltering) Icons.Outlined.SearchOff else Icons.Outlined.Inventory2,
                            title = if (isFiltering) {
                                stringResource(R.string.inventory_empty_search_title)
                            } else {
                                stringResource(R.string.inventory_empty_title)
                            },
                            subtitle = if (isFiltering) {
                                stringResource(R.string.inventory_empty_search_body)
                            } else {
                                stringResource(R.string.inventory_empty_body)
                            },
                            actionLabel = if (isFiltering) {
                                stringResource(R.string.action_clear)
                            } else {
                                stringResource(R.string.action_add_product)
                            },
                            onActionClick = {
                                if (isFiltering) {
                                    onSearchQueryChange("")
                                    onCategoryFilterChange(null)
                                    onLowStockOnlyChange(false)
                                } else {
                                    showCreateProductDialog = true
                                }
                            }
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.products, key = { it.id }) { product ->
                            InventoryProductCard(
                                product = product,
                                currencySymbol = uiState.settings.currencySymbol,
                                minorUnitDigits = uiState.settings.minorUnitDigits,
                                onEdit = { editingProduct = product },
                                onStockIn = { stockInProduct = product },
                                onAdjust = { adjustProduct = product },
                                onHistory = {
                                    onSelectProductMovements(product.id)
                                    movementsProduct = product
                                },
                                onArchive = { onDeleteProduct(product.id) }
                            )
                        }
                    }
                }
            } else {
                if (uiState.restockOrders.isEmpty()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Outlined.LocalShipping,
                            title = stringResource(R.string.inventory_tab_restock),
                            subtitle = stringResource(R.string.restock_orders_empty)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.restockOrders, key = { it.id }) { order ->
                            RestockOrderCard(
                                order = order,
                                onUpdateStatus = { status ->
                                    onUpdateRestockOrderStatus(order.id, status)
                                },
                                onViewInvoice = { previewInvoiceOrder = order }
                            )
                        }
                    }
                }
            }
        }

        if (activeTab == 0) {
            FloatingActionButton(
                onClick = { showCreateProductDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("inventory_fab_add_product")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.action_add_product)
                )
            }
        }
    }
}

@Composable
private fun InventoryProductCard(
    product: ProductEntity,
    currencySymbol: String,
    minorUnitDigits: Int,
    onEdit: () -> Unit,
    onStockIn: () -> Unit,
    onAdjust: () -> Unit,
    onHistory: () -> Unit,
    onArchive: () -> Unit
) {
    val isLowStock = product.lowStockThreshold > 0 && product.stockQty < product.lowStockThreshold

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.testTag("inventory_product_card_${product.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!product.photoPath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(product.photoPath).takeIf { it.exists() } ?: product.photoPath,
                        contentDescription = stringResource(R.string.cd_product_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(56.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Inventory2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "SKU: ${product.sku} • ${product.category}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = MoneyMath.formatMinor(product.priceMinor, currencySymbol, minorUnitDigits),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isLowStock) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Text(
                                text = "Stock: ${product.stockQty}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isLowStock) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = onStockIn) {
                    Text(stringResource(R.string.action_stock_in))
                }
                OutlinedButton(onClick = onAdjust) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("  ${stringResource(R.string.action_adjust_stock)}")
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit))
                }
                IconButton(onClick = onHistory) {
                    Icon(Icons.Outlined.History, contentDescription = stringResource(R.string.action_movements))
                }
                IconButton(onClick = onArchive) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun RestockOrderCard(
    order: RestockOrderEntity,
    onUpdateStatus: (RestockOrderStatus) -> Unit,
    onViewInvoice: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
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
                    Text(
                        text = "#${order.id} • ${order.productNameSnapshot}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Requested qty: ${order.requestedQty}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AssistChip(onClick = {}, label = { Text(order.status.name) })
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onViewInvoice,
                    modifier = Modifier.testTag("restock_invoice_button_${order.id}")
                ) {
                    Icon(Icons.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("  ${stringResource(R.string.action_view_invoice)}")
                }
                if (order.status == RestockOrderStatus.DRAFT || order.status == RestockOrderStatus.ORDERED) {
                    if (order.status == RestockOrderStatus.DRAFT) {
                        OutlinedButton(onClick = { onUpdateStatus(RestockOrderStatus.ORDERED) }) {
                            Text(stringResource(R.string.action_mark_ordered))
                        }
                    }
                    Button(onClick = { onUpdateStatus(RestockOrderStatus.RECEIVED) }) {
                        Text(stringResource(R.string.action_mark_received))
                    }
                    TextButton(onClick = { onUpdateStatus(RestockOrderStatus.CANCELLED) }) {
                        Text(stringResource(R.string.action_cancel_order))
                    }
                }
            }
        }
    }
}
