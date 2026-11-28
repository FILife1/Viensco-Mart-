package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.RestockOrderEntity
import com.example.data.local.entity.RestockOrderStatus
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.preferences.StoreSettings
import com.example.data.repository.InventoryRepository
import com.example.data.repository.SettingsRepository
import com.example.hardware.EscPosBluetoothPrinter
import com.example.hardware.ProductImageStorageHelper
import com.example.hardware.ReceiptExportHelper
import com.example.security.RoleGuard
import com.example.security.SessionManager
import com.example.ui.screen.buildPlainRestockInvoiceText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InventoryUiState(
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val showLowStockOnly: Boolean = false,
    val products: List<ProductEntity> = emptyList(),
    val totalActiveCount: Int = 0,
    val categories: List<String> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val restockOrders: List<RestockOrderEntity> = emptyList(),
    val selectedProductMovements: List<StockMovementEntity> = emptyList(),
    val settings: StoreSettings = StoreSettings(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class InventoryViewModel @Inject constructor(
    private val inventoryRepository: InventoryRepository,
    private val settingsRepository: SettingsRepository,
    private val productImageStorageHelper: ProductImageStorageHelper,
    private val escPosBluetoothPrinter: EscPosBluetoothPrinter,
    private val receiptExportHelper: ReceiptExportHelper,
    private val sessionManager: SessionManager,
    private val roleGuard: RoleGuard
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<String?>(null)
    private val showLowStockOnly = MutableStateFlow(false)
    private val selectedProductIdForMovements = MutableStateFlow<Long?>(null)
    private val isBusy = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val productsFlow = searchQuery.flatMapLatest { query ->
        if (query.isBlank()) {
            inventoryRepository.observeActiveProducts()
        } else {
            inventoryRepository.searchProductsByNameOrSku(query)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val movementsFlow = selectedProductIdForMovements.flatMapLatest { productId ->
        if (productId == null) flowOf(emptyList())
        else inventoryRepository.observeStockMovementsForProduct(productId)
    }

    val uiState: StateFlow<InventoryUiState> = combine(
        combine(
            productsFlow,
            inventoryRepository.observeActiveProducts(),
            searchQuery,
            selectedCategory,
            showLowStockOnly
        ) { products, allActive, query, cat, lowOnly ->
            val filtered = products.filter { p ->
                val catMatch = cat == null || p.category.equals(cat, ignoreCase = true)
                val lowMatch = !lowOnly || (p.lowStockThreshold > 0 && p.stockQty < p.lowStockThreshold)
                catMatch && lowMatch
            }
            listOf(filtered, allActive.size, query, cat, lowOnly)
        },
        combine(
            inventoryRepository.observeCategories(),
            inventoryRepository.observeSuppliers(),
            inventoryRepository.observeRestockOrders(),
            movementsFlow,
            settingsRepository.settings
        ) { categories, suppliers, orders, movements, settings ->
            listOf(categories, suppliers, orders, movements, settings)
        },
        combine(isBusy, statusMessage, errorMessage) { busy, status, err ->
            Triple(busy, status, err)
        }
    ) { filterBundle, meta, flags ->
        @Suppress("UNCHECKED_CAST")
        val filteredProducts = filterBundle[0] as List<ProductEntity>
        val totalActiveCount = filterBundle[1] as Int
        val query = filterBundle[2] as String
        val cat = filterBundle[3] as String?
        val lowOnly = filterBundle[4] as Boolean
        @Suppress("UNCHECKED_CAST")
        val categories = meta[0] as List<String>
        @Suppress("UNCHECKED_CAST")
        val suppliers = meta[1] as List<SupplierEntity>
        @Suppress("UNCHECKED_CAST")
        val orders = meta[2] as List<RestockOrderEntity>
        @Suppress("UNCHECKED_CAST")
        val movements = meta[3] as List<StockMovementEntity>
        val settings = meta[4] as StoreSettings

        InventoryUiState(
            searchQuery = query,
            selectedCategory = cat,
            showLowStockOnly = lowOnly,
            products = filteredProducts,
            totalActiveCount = totalActiveCount,
            categories = categories,
            suppliers = suppliers,
            restockOrders = orders,
            selectedProductMovements = movements,
            settings = settings,
            isBusy = flags.first,
            statusMessage = flags.second,
            errorMessage = flags.third
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = InventoryUiState()
    )

    fun setSearchQuery(query: String) {
        sessionManager.recordUserActivity()
        searchQuery.value = query
    }

    fun setCategoryFilter(category: String?) {
        sessionManager.recordUserActivity()
        selectedCategory.value = category
    }

    fun setLowStockOnly(enabled: Boolean) {
        sessionManager.recordUserActivity()
        showLowStockOnly.value = enabled
    }

    fun selectProductForMovements(productId: Long?) {
        sessionManager.recordUserActivity()
        selectedProductIdForMovements.value = productId
    }

    suspend fun findProductByBarcode(barcode: String): ProductEntity? {
        sessionManager.recordUserActivity()
        return inventoryRepository.getProductByBarcode(barcode)
    }

    suspend fun compressPickedPhoto(uri: Uri): String? {
        sessionManager.recordUserActivity()
        return productImageStorageHelper.saveFromUri(uri)
            .onFailure { errorMessage.value = it.message ?: "Failed to save selected photo." }
            .getOrNull()
    }

    suspend fun compressCapturedPhoto(bytes: ByteArray): String? {
        sessionManager.recordUserActivity()
        return productImageStorageHelper.saveJpegBytes(bytes)
            .onFailure { errorMessage.value = it.message ?: "Failed to save captured photo." }
            .getOrNull()
    }

    fun saveProduct(
        existingId: Long = 0L,
        name: String,
        sku: String,
        barcode: String?,
        category: String,
        priceMinor: Long,
        costMinor: Long,
        stockQty: Int,
        lowStockThreshold: Int,
        photoPath: String?
    ) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            try {
                val admin = roleGuard.requireAdmin()
                val now = System.currentTimeMillis()
                inventoryRepository.saveProduct(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    product = ProductEntity(
                        id = existingId,
                        name = name,
                        sku = sku,
                        barcode = barcode,
                        category = category,
                        priceMinor = priceMinor,
                        costMinor = costMinor,
                        stockQty = stockQty,
                        lowStockThreshold = lowStockThreshold,
                        photoPath = photoPath,
                        createdAtEpochMs = now,
                        updatedAtEpochMs = now
                    )
                )
                statusMessage.value = if (existingId == 0L) "Product created." else "Product updated."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to save product."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun deleteProduct(productId: Long) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                inventoryRepository.softDeleteProduct(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    productId = productId
                )
                statusMessage.value = "Product archived."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to archive product."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun recordStockIn(
        productId: Long,
        quantityAdded: Int,
        unitCostMinor: Long,
        supplierId: Long?,
        addToSupplierPayable: Boolean,
        notes: String
    ) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                inventoryRepository.recordStockIn(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    productId = productId,
                    quantityAdded = quantityAdded,
                    unitCostMinor = unitCostMinor,
                    supplierId = supplierId,
                    addToSupplierPayable = addToSupplierPayable,
                    notes = notes
                )
                statusMessage.value = "Recorded +$quantityAdded units."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to record stock-in."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun recordStockAdjustment(
        productId: Long,
        quantityDelta: Int,
        reason: String
    ) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                inventoryRepository.recordStockAdjustment(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    productId = productId,
                    quantityDelta = quantityDelta,
                    reason = reason
                )
                statusMessage.value = "Stock adjusted."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to adjust stock."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun createSupplier(name: String, phone: String?, notes: String?) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            try {
                val admin = roleGuard.requireAdmin()
                inventoryRepository.createSupplier(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    name = name,
                    phone = phone,
                    notes = notes
                )
                statusMessage.value = "Supplier '$name' added."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to create supplier."
            }
        }
    }

    fun updateRestockOrderStatus(orderId: Long, status: RestockOrderStatus) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            try {
                val admin = roleGuard.requireAdmin()
                inventoryRepository.updateRestockOrderStatus(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    orderId = orderId,
                    status = status
                )
                statusMessage.value = "Restock order #$orderId marked ${status.name}."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to update restock order."
            }
        }
    }

    fun printRestockInvoice(order: RestockOrderEntity, supplierName: String?) {
        sessionManager.recordUserActivity()
        val settings = uiState.value.settings
        val address = settings.selectedPrinterAddress
        if (address.isNullOrBlank()) {
            errorMessage.value = "No Bluetooth printer selected. Use Share PDF/Image or configure a printer in Settings."
            return
        }
        viewModelScope.launch {
            isBusy.value = true
            val invoiceText = buildPlainRestockInvoiceText(order, supplierName, settings)
            escPosBluetoothPrinter.printTextWithSignature(
                printerAddress = address,
                formattedText = invoiceText,
                includeSignature = true,
                signatureLabel = settings.signatureLabel,
                receiptWidth = settings.receiptWidth
            )
                .onSuccess {
                    statusMessage.value = "Invoice PO-${order.id} sent to ${settings.selectedPrinterName ?: address}."
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Bluetooth printing failed."
                }
            isBusy.value = false
        }
    }

    fun shareRestockInvoicePdf(
        activityContext: Context,
        order: RestockOrderEntity,
        supplierName: String?
    ) {
        sessionManager.recordUserActivity()
        val settings = uiState.value.settings
        viewModelScope.launch {
            receiptExportHelper.exportRestockInvoiceAsPdf(order, supplierName, settings)
                .onSuccess { uri ->
                    receiptExportHelper.launchShareUri(
                        activityContext = activityContext,
                        uri = uri,
                        mimeType = "application/pdf",
                        title = "Restock Invoice PO-${order.id}"
                    )
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Failed to generate PDF invoice."
                }
        }
    }

    fun shareRestockInvoiceImage(
        activityContext: Context,
        order: RestockOrderEntity,
        supplierName: String?
    ) {
        sessionManager.recordUserActivity()
        val settings = uiState.value.settings
        viewModelScope.launch {
            receiptExportHelper.exportRestockInvoiceAsImage(order, supplierName, settings)
                .onSuccess { uri ->
                    receiptExportHelper.launchShareUri(
                        activityContext = activityContext,
                        uri = uri,
                        mimeType = "image/png",
                        title = "Restock Invoice PO-${order.id}"
                    )
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Failed to generate invoice image."
                }
        }
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }
}
