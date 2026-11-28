package com.example.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.data.local.entity.HeldCartEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.ProductEntity
import com.example.domain.model.CartItemDraft
import com.example.domain.util.MoneyMath
import com.example.ui.components.BarcodeLookupDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusFeedbackBanner
import com.example.ui.viewmodel.PosUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    uiState: PosUiState,
    onSearchQueryChanged: (String) -> Unit,
    onBarcodeScanned: (String) -> Unit,
    onAddProductToCart: (ProductEntity) -> Unit,
    onUpdateItemQuantity: (Long, Int) -> Unit,
    onUpdateItemDiscount: (Long, Long) -> Unit,
    onRemoveCartItem: (Long) -> Unit,
    onCartDiscountChanged: (Long) -> Unit,
    onPaymentMethodChanged: (PaymentMethod) -> Unit,
    onPaidMinorChanged: (Long) -> Unit,
    onSelectCustomer: (Long?) -> Unit,
    onQuickCreateCustomer: (String, String?) -> Unit,
    onHoldCart: (String) -> Unit,
    onResumeHeldCart: (HeldCartEntity) -> Unit,
    onDeleteHeldCart: (Long) -> Unit,
    onClearCart: () -> Unit,
    onCheckout: () -> Unit,
    onPrintReceipt: (com.example.domain.model.SaleWithItems) -> Unit,
    onShareReceiptPdf: (android.content.Context, com.example.domain.model.SaleWithItems) -> Unit,
    onShareReceiptImage: (android.content.Context, com.example.domain.model.SaleWithItems) -> Unit,
    onDismissCompletedSale: () -> Unit,
    onClearMessages: () -> Unit
) {
    val context = LocalContext.current
    var phoneTabIndex by remember { mutableIntStateOf(0) }
    var showBarcodeDialog by remember { mutableStateOf(false) }
    var showHoldDialog by remember { mutableStateOf(false) }
    var showHeldListDialog by remember { mutableStateOf(false) }
    var showCustomerDialog by remember { mutableStateOf(false) }

    if (showBarcodeDialog) {
        BarcodeLookupDialog(
            onBarcodeSubmitted = { code ->
                showBarcodeDialog = false
                onBarcodeScanned(code)
            },
            onDismiss = { showBarcodeDialog = false }
        )
    }

    if (uiState.lastCompletedSale != null) {
        ReceiptPreviewDialog(
            saleWithItems = uiState.lastCompletedSale,
            settings = uiState.settings,
            onPrintClick = onPrintReceipt,
            onSharePdfClick = { onShareReceiptPdf(context, it) },
            onShareImageClick = { onShareReceiptImage(context, it) },
            onDismiss = onDismissCompletedSale
        )
    }

    if (showHoldDialog) {
        var holdLabel by remember { mutableStateOf("Counter 1") }
        AlertDialog(
            onDismissRequest = { showHoldDialog = false },
            title = { Text(stringResource(R.string.action_hold_cart)) },
            text = {
                OutlinedTextField(
                    value = holdLabel,
                    onValueChange = { holdLabel = it },
                    label = { Text(stringResource(R.string.label_hold_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onHoldCart(holdLabel)
                        showHoldDialog = false
                    },
                    enabled = holdLabel.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showHoldDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showHeldListDialog) {
        AlertDialog(
            onDismissRequest = { showHeldListDialog = false },
            title = { Text(stringResource(R.string.action_held_carts, uiState.heldCarts.size)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.heldCarts.isEmpty()) {
                        Text(stringResource(R.string.pos_empty_cart))
                    } else {
                        uiState.heldCarts.forEach { held ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(held.label, style = MaterialTheme.typography.titleSmall)
                                    Row {
                                        TextButton(
                                            onClick = {
                                                onResumeHeldCart(held)
                                                showHeldListDialog = false
                                            }
                                        ) {
                                            Text(stringResource(R.string.action_resume))
                                        }
                                        IconButton(onClick = { onDeleteHeldCart(held.id) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHeldListDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showCustomerDialog) {
        var cName by remember { mutableStateOf("") }
        var cPhone by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCustomerDialog = false },
            title = { Text(stringResource(R.string.action_add_customer)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cName,
                        onValueChange = { cName = it },
                        label = { Text(stringResource(R.string.label_customer_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cPhone,
                        onValueChange = { cPhone = it },
                        label = { Text(stringResource(R.string.label_phone)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onQuickCreateCustomer(cName, cPhone.ifBlank { null })
                        showCustomerDialog = false
                    },
                    enabled = cName.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomerDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideTablet = maxWidth >= 800.dp

        Column(modifier = Modifier.fillMaxSize()) {
            StatusFeedbackBanner(
                statusMessage = uiState.statusMessage,
                errorMessage = uiState.errorMessage,
                onDismiss = onClearMessages,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )

            if (isWideTablet) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PosCatalogPane(
                        uiState = uiState,
                        onSearchQueryChanged = onSearchQueryChanged,
                        onOpenScanner = { showBarcodeDialog = true },
                        onAddProductToCart = onAddProductToCart,
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                    )
                    PosCartPane(
                        uiState = uiState,
                        onUpdateItemQuantity = onUpdateItemQuantity,
                        onUpdateItemDiscount = onUpdateItemDiscount,
                        onRemoveCartItem = onRemoveCartItem,
                        onCartDiscountChanged = onCartDiscountChanged,
                        onPaymentMethodChanged = onPaymentMethodChanged,
                        onPaidMinorChanged = onPaidMinorChanged,
                        onSelectCustomer = onSelectCustomer,
                        onOpenAddCustomer = { showCustomerDialog = true },
                        onOpenHoldCart = { showHoldDialog = true },
                        onOpenHeldCarts = { showHeldListDialog = true },
                        onClearCart = onClearCart,
                        onCheckout = onCheckout,
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                    )
                }
            } else {
                val totalQty = uiState.cartItems.sumOf { it.quantity }
                PrimaryTabRow(selectedTabIndex = phoneTabIndex) {
                    Tab(
                        selected = phoneTabIndex == 0,
                        onClick = { phoneTabIndex = 0 },
                        text = { Text(stringResource(R.string.pos_tab_catalog)) },
                        modifier = Modifier.testTag("pos_tab_catalog")
                    )
                    Tab(
                        selected = phoneTabIndex == 1,
                        onClick = { phoneTabIndex = 1 },
                        text = { Text(stringResource(R.string.pos_tab_cart, totalQty)) },
                        modifier = Modifier.testTag("pos_tab_cart")
                    )
                }

                if (phoneTabIndex == 0) {
                    PosCatalogPane(
                        uiState = uiState,
                        onSearchQueryChanged = onSearchQueryChanged,
                        onOpenScanner = { showBarcodeDialog = true },
                        onAddProductToCart = onAddProductToCart,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    PosCartPane(
                        uiState = uiState,
                        onUpdateItemQuantity = onUpdateItemQuantity,
                        onUpdateItemDiscount = onUpdateItemDiscount,
                        onRemoveCartItem = onRemoveCartItem,
                        onCartDiscountChanged = onCartDiscountChanged,
                        onPaymentMethodChanged = onPaymentMethodChanged,
                        onPaidMinorChanged = onPaidMinorChanged,
                        onSelectCustomer = onSelectCustomer,
                        onOpenAddCustomer = { showCustomerDialog = true },
                        onOpenHoldCart = { showHoldDialog = true },
                        onOpenHeldCarts = { showHeldListDialog = true },
                        onClearCart = onClearCart,
                        onCheckout = onCheckout,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun PosCatalogPane(
    uiState: PosUiState,
    onSearchQueryChanged: (String) -> Unit,
    onOpenScanner: () -> Unit,
    onAddProductToCart: (ProductEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChanged,
            singleLine = true,
            placeholder = { Text(stringResource(R.string.pos_search_placeholder)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                Row {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChanged("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_clear_search))
                        }
                    }
                    IconButton(
                        onClick = onOpenScanner,
                        modifier = Modifier.testTag("pos_scan_barcode_button")
                    ) {
                        Icon(
                            Icons.Outlined.QrCodeScanner,
                            contentDescription = stringResource(R.string.cd_scan_barcode)
                        )
                    }
                }
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pos_search_input")
        )

        if (uiState.catalogProducts.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Outlined.Inventory2,
                title = stringResource(R.string.pos_empty_catalog),
                subtitle = stringResource(R.string.pos_search_placeholder)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.catalogProducts, key = { it.id }) { product ->
                    val outOfStock = product.stockQty <= 0
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !outOfStock) { onAddProductToCart(product) }
                            .testTag("pos_catalog_item_${product.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(product.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "SKU ${product.sku} • Stock: ${product.stockQty}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (outOfStock) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Text(
                                text = MoneyMath.formatMinor(
                                    product.priceMinor,
                                    uiState.settings.currencySymbol,
                                    uiState.settings.minorUnitDigits
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosCartPane(
    uiState: PosUiState,
    onUpdateItemQuantity: (Long, Int) -> Unit,
    onUpdateItemDiscount: (Long, Long) -> Unit,
    onRemoveCartItem: (Long) -> Unit,
    onCartDiscountChanged: (Long) -> Unit,
    onPaymentMethodChanged: (PaymentMethod) -> Unit,
    onPaidMinorChanged: (Long) -> Unit,
    onSelectCustomer: (Long?) -> Unit,
    onOpenAddCustomer: () -> Unit,
    onOpenHoldCart: () -> Unit,
    onOpenHeldCarts: () -> Unit,
    onClearCart: () -> Unit,
    onCheckout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val digits = uiState.settings.minorUnitDigits
    val currency = uiState.settings.currencySymbol
    var cartDiscountInput by remember { mutableStateOf("") }
    var paidInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = onOpenHeldCarts, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_held_carts, uiState.heldCarts.size))
            }
            OutlinedButton(
                onClick = onOpenHoldCart,
                enabled = uiState.cartItems.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(" ${stringResource(R.string.action_hold_cart)}")
            }
            TextButton(
                onClick = {
                    cartDiscountInput = ""
                    paidInput = ""
                    onClearCart()
                },
                enabled = uiState.cartItems.isNotEmpty()
            ) {
                Text(stringResource(R.string.action_clear_cart))
            }
        }

        if (uiState.cartItems.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Outlined.ShoppingCart,
                title = stringResource(R.string.pos_tab_cart, 0),
                subtitle = stringResource(R.string.pos_empty_cart)
            )
        } else {
            uiState.cartItems.forEach { item ->
                CartLineRow(
                    item = item,
                    currencySymbol = currency,
                    minorUnitDigits = digits,
                    onDecrease = { onUpdateItemQuantity(item.productId, item.quantity - 1) },
                    onIncrease = { onUpdateItemQuantity(item.productId, item.quantity + 1) },
                    onDiscountChange = { disc -> onUpdateItemDiscount(item.productId, disc) },
                    onRemove = { onRemoveCartItem(item.productId) }
                )
            }

            OutlinedTextField(
                value = cartDiscountInput,
                onValueChange = { input ->
                    cartDiscountInput = input
                    val minor = MoneyMath.parseMajorToMinor(input.ifBlank { "0" }, digits) ?: 0L
                    onCartDiscountChanged(minor)
                },
                label = { Text(stringResource(R.string.pos_cart_discount)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        selected = uiState.paymentMethod == method,
                        onClick = { onPaymentMethodChanged(method) },
                        label = { Text(method.name) }
                    )
                }
            }

            if (uiState.paymentMethod == PaymentMethod.CASH) {
                OutlinedTextField(
                    value = paidInput,
                    onValueChange = { input ->
                        paidInput = input
                        val minor = MoneyMath.parseMajorToMinor(input.ifBlank { "0" }, digits) ?: 0L
                        onPaidMinorChanged(minor)
                    },
                    label = { Text(stringResource(R.string.pos_paid_amount)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pos_paid_amount_input")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = uiState.selectedCustomerId == null,
                    onClick = { onSelectCustomer(null) },
                    label = { Text(stringResource(R.string.pos_walk_in_customer)) }
                )
                uiState.customers.forEach { customer ->
                    FilterChip(
                        selected = uiState.selectedCustomerId == customer.id,
                        onClick = { onSelectCustomer(customer.id) },
                        label = { Text(customer.name) }
                    )
                }
                TextButton(onClick = onOpenAddCustomer) {
                    Text(stringResource(R.string.action_add_customer))
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TotalsRow(
                        label = stringResource(R.string.pos_subtotal),
                        value = MoneyMath.formatMinor(uiState.totals.subtotalMinor, currency, digits)
                    )
                    val totalDisc = uiState.totals.itemDiscountTotalMinor + uiState.totals.cartDiscountMinor
                    if (totalDisc > 0L) {
                        TotalsRow(
                            label = stringResource(R.string.pos_discounts),
                            value = "-${MoneyMath.formatMinor(totalDisc, currency, digits)}"
                        )
                    }
                    TotalsRow(
                        label = stringResource(R.string.pos_tax),
                        value = MoneyMath.formatMinor(uiState.totals.taxMinor, currency, digits)
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    TotalsRow(
                        label = stringResource(R.string.pos_total),
                        value = MoneyMath.formatMinor(uiState.totals.totalMinor, currency, digits),
                        emphasized = true
                    )
                    if (uiState.paymentMethod == PaymentMethod.CASH) {
                        TotalsRow(
                            label = stringResource(R.string.pos_change_due),
                            value = MoneyMath.formatMinor(uiState.changeMinor, currency, digits)
                        )
                    }
                }
            }

            Button(
                onClick = onCheckout,
                enabled = !uiState.isProcessing && uiState.cartItems.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("pos_checkout_button")
            ) {
                Text(stringResource(R.string.action_checkout))
            }
        }
    }
}

@Composable
private fun CartLineRow(
    item: CartItemDraft,
    currencySymbol: String,
    minorUnitDigits: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onDiscountChange: (Long) -> Unit,
    onRemove: () -> Unit
) {
    var discountInput by remember(item.productId) { mutableStateOf("") }
    val lineTotal = MoneyMath.calculateLineTotalMinor(
        unitPriceMinor = item.unitPriceMinor,
        quantity = item.quantity,
        itemDiscountMinor = item.itemDiscountMinor
    )

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.productName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = MoneyMath.formatMinor(lineTotal, currencySymbol, minorUnitDigits),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDecrease) {
                        Icon(Icons.Outlined.Remove, contentDescription = null)
                    }
                    Text("${item.quantity}", style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = onIncrease) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                    }
                    IconButton(onClick = onRemove) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                    }
                }
            }
            OutlinedTextField(
                value = discountInput,
                onValueChange = { input ->
                    discountInput = input
                    val minor = MoneyMath.parseMajorToMinor(input.ifBlank { "0" }, minorUnitDigits) ?: 0L
                    onDiscountChange(minor)
                },
                label = { Text(stringResource(R.string.label_item_discount)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun TotalsRow(
    label: String,
    value: String,
    emphasized: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (emphasized) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = value,
            style = if (emphasized) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}
