package com.example.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.preferences.StoreSettings
import com.example.domain.util.MoneyMath
import com.example.ui.components.CameraPhotoCaptureDialog
import kotlinx.coroutines.launch
import java.io.File
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.pow

@Composable
fun ProductEditorDialog(
    existingProduct: ProductEntity?,
    initialBarcode: String?,
    settings: StoreSettings,
    onCompressPickedPhoto: suspend (Uri) -> String?,
    onCompressCapturedPhoto: suspend (ByteArray) -> String?,
    onSave: (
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
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val digits = settings.minorUnitDigits
    fun formatEditableAmount(minor: Long): String {
        val factor = BigDecimal(10.0.pow(digits.toDouble()).toLong())
        return BigDecimal(minor).divide(factor).stripTrailingZeros().toPlainString()
    }

    var name by remember(existingProduct) { mutableStateOf(existingProduct?.name.orEmpty()) }
    var sku by remember(existingProduct) { mutableStateOf(existingProduct?.sku.orEmpty()) }
    var barcode by remember(existingProduct, initialBarcode) {
        mutableStateOf(existingProduct?.barcode ?: initialBarcode.orEmpty())
    }
    var category by remember(existingProduct) { mutableStateOf(existingProduct?.category ?: "General") }
    var priceText by remember(existingProduct) {
        mutableStateOf(existingProduct?.let { formatEditableAmount(it.priceMinor) } ?: "")
    }
    var costText by remember(existingProduct) {
        mutableStateOf(existingProduct?.let { formatEditableAmount(it.costMinor) } ?: "0")
    }
    var stockQtyText by remember(existingProduct) {
        mutableStateOf((existingProduct?.stockQty ?: 0).toString())
    }
    var thresholdText by remember(existingProduct) {
        mutableStateOf((existingProduct?.lowStockThreshold ?: 5).toString())
    }
    var photoPath by remember(existingProduct) { mutableStateOf(existingProduct?.photoPath) }
    var showCameraCapture by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val savedPath = onCompressPickedPhoto(uri)
                if (savedPath != null) {
                    photoPath = savedPath
                }
            }
        }
    }

    if (showCameraCapture) {
        CameraPhotoCaptureDialog(
            onPhotoCapturedBytes = { bytes ->
                showCameraCapture = false
                scope.launch {
                    val savedPath = onCompressCapturedPhoto(bytes)
                    if (savedPath != null) {
                        photoPath = savedPath
                    }
                }
            },
            onDismiss = { showCameraCapture = false }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (existingProduct == null) {
                    stringResource(R.string.action_add_product)
                } else {
                    stringResource(R.string.action_edit)
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.label_product_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_name_input")
                )
                OutlinedTextField(
                    value = sku,
                    onValueChange = { sku = it },
                    label = { Text(stringResource(R.string.label_sku)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_sku_input")
                )
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text(stringResource(R.string.label_barcode)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(stringResource(R.string.label_category)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text(stringResource(R.string.label_selling_price)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_price_input")
                    )
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it },
                        label = { Text(stringResource(R.string.label_cost_price)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (existingProduct == null) {
                        OutlinedTextField(
                            value = stockQtyText,
                            onValueChange = { if (it.all { ch -> ch.isDigit() }) stockQtyText = it },
                            label = { Text(stringResource(R.string.label_opening_stock)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { if (it.all { ch -> ch.isDigit() }) thresholdText = it },
                        label = { Text(stringResource(R.string.label_low_stock_threshold)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!photoPath.isNullOrBlank()) {
                        AsyncImage(
                            model = File(photoPath!!).takeIf { it.exists() } ?: photoPath,
                            contentDescription = stringResource(R.string.cd_product_photo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Text(stringResource(R.string.action_pick_photo))
                    }
                    OutlinedButton(
                        onClick = { showCameraCapture = true },
                        modifier = Modifier.testTag("product_camera_photo_button")
                    ) {
                        Text(stringResource(R.string.action_take_photo))
                    }
                    if (!photoPath.isNullOrBlank()) {
                        TextButton(onClick = { photoPath = null }) {
                            Text(stringResource(R.string.action_remove_photo))
                        }
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val priceMinor = MoneyMath.parseMajorToMinor(priceText, digits)
                    val costMinor = MoneyMath.parseMajorToMinor(costText.ifBlank { "0" }, digits)
                    val qty = stockQtyText.toIntOrNull()
                    val threshold = thresholdText.toIntOrNull()
                    when {
                        name.isBlank() -> validationError = "Product name is required."
                        sku.isBlank() -> validationError = "SKU is required."
                        priceMinor == null -> validationError = "Enter a valid selling price."
                        costMinor == null -> validationError = "Enter a valid unit cost."
                        existingProduct == null && qty == null -> validationError = "Enter opening stock quantity."
                        threshold == null -> validationError = "Enter a valid low-stock threshold."
                        else -> onSave(
                            existingProduct?.id ?: 0L,
                            name,
                            sku,
                            barcode.takeIf { it.isNotBlank() },
                            category,
                            priceMinor,
                            costMinor,
                            qty ?: existingProduct?.stockQty ?: 0,
                            threshold,
                            photoPath
                        )
                    }
                },
                modifier = Modifier.testTag("product_save_button")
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

@Composable
fun StockInDialog(
    product: ProductEntity,
    suppliers: List<SupplierEntity>,
    settings: StoreSettings,
    onConfirm: (qtyAdded: Int, unitCostMinor: Long, supplierId: Long?, addToPayable: Boolean, notes: String) -> Unit,
    onDismiss: () -> Unit
) {
    var qtyText by remember { mutableStateOf("10") }
    var costText by remember {
        val factor = BigDecimal(10.0.pow(settings.minorUnitDigits.coerceIn(0, 3).toDouble()).toLong())
        mutableStateOf(BigDecimal(product.costMinor).divide(factor).stripTrailingZeros().toPlainString())
    }
    var selectedSupplierId by remember { mutableStateOf<Long?>(null) }
    var addToPayable by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.action_stock_in)}: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { if (it.all { ch -> ch.isDigit() }) qtyText = it },
                    label = { Text(stringResource(R.string.label_quantity_added)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = costText,
                    onValueChange = { costText = it },
                    label = { Text(stringResource(R.string.label_cost_price)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (suppliers.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.label_supplier_optional),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suppliers.forEach { supplier ->
                            FilterChip(
                                selected = selectedSupplierId == supplier.id,
                                onClick = {
                                    selectedSupplierId = if (selectedSupplierId == supplier.id) null else supplier.id
                                },
                                label = { Text(supplier.name) }
                            )
                        }
                    }
                    if (selectedSupplierId != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = addToPayable, onCheckedChange = { addToPayable = it })
                            Text(
                                text = stringResource(R.string.label_add_to_payable),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.label_notes)) },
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
                    val qty = qtyText.toIntOrNull()
                    val costMinor = MoneyMath.parseMajorToMinor(costText, settings.minorUnitDigits)
                    when {
                        qty == null || qty <= 0 -> error = "Quantity must be positive."
                        costMinor == null -> error = "Enter a valid unit cost."
                        else -> onConfirm(qty, costMinor, selectedSupplierId, addToPayable, notes)
                    }
                }
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun StockAdjustmentDialog(
    product: ProductEntity,
    onConfirm: (delta: Int, reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    var deltaText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.action_adjust_stock)}: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Current stock: ${product.stockQty}", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = deltaText,
                    onValueChange = { deltaText = it },
                    label = { Text(stringResource(R.string.label_quantity_delta)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(stringResource(R.string.label_reason)) },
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
                    val delta = deltaText.toIntOrNull()
                    when {
                        delta == null || delta == 0 -> error = "Enter a non-zero integer delta (e.g., -2 or 5)."
                        reason.isBlank() -> error = "Reason is required."
                        else -> onConfirm(delta, reason)
                    }
                }
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun StockMovementsDialog(
    product: ProductEntity,
    movements: List<StockMovementEntity>,
    settings: StoreSettings,
    onDismiss: () -> Unit
) {
    val formatter = remember {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.stock_movements_title)}: ${product.name}") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (movements.isEmpty()) {
                    Text(stringResource(R.string.stock_movements_empty))
                } else {
                    movements.forEach { move ->
                        val signedDelta = if (move.quantityDelta > 0) "+${move.quantityDelta}" else "${move.quantityDelta}"
                        Column {
                            Text(
                                text = "${move.type.name} ($signedDelta) • ${formatter.format(Instant.ofEpochMilli(move.createdAtEpochMs))}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "${move.reason} • Cost ${
                                    MoneyMath.formatMinor(
                                        move.unitCostMinor ?: 0L,
                                        settings.currencySymbol,
                                        settings.minorUnitDigits
                                    )
                                }",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
fun CreateSupplierDialog(
    onConfirm: (name: String, phone: String?, notes: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_add_supplier)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.label_supplier_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(stringResource(R.string.label_phone)) },
                    singleLine = true,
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
                onClick = { onConfirm(name, phone.ifBlank { null }, notes.ifBlank { null }) },
                enabled = name.isNotBlank()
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
