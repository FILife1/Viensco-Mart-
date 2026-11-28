package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.HeldCartEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SaleStatus
import com.example.data.preferences.StoreSettings
import com.example.data.repository.AccountingRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.PosRepository
import com.example.data.repository.SettingsRepository
import com.example.domain.model.CartItemDraft
import com.example.domain.model.CheckoutLineRequest
import com.example.domain.model.CheckoutRequest
import com.example.domain.model.SaleWithItems
import com.example.domain.util.CartTotals
import com.example.domain.util.MoneyMath
import com.example.hardware.EscPosBluetoothPrinter
import com.example.hardware.ReceiptExportHelper
import com.example.security.RoleGuard
import com.example.security.SessionManager
import com.example.ui.screen.buildPlainReceiptText
import com.example.ui.screen.shouldIncludeSignature
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject

data class PosUiState(
    val searchQuery: String = "",
    val catalogProducts: List<ProductEntity> = emptyList(),
    val cartItems: List<CartItemDraft> = emptyList(),
    val cartDiscountMinor: Long = 0L,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val paidMinor: Long = 0L,
    val selectedCustomerId: Long? = null,
    val activeHeldCartId: Long? = null,
    val customers: List<CustomerEntity> = emptyList(),
    val heldCarts: List<HeldCartEntity> = emptyList(),
    val salesHistory: List<SaleWithItems> = emptyList(),
    val settings: StoreSettings = StoreSettings(),
    val totals: CartTotals = CartTotals(0L, 0L, 0L, 0L, 0L, 0L),
    val changeMinor: Long = 0L,
    val lastCompletedSale: SaleWithItems? = null,
    val isProcessing: Boolean = false,
    val isCurrentUserAdmin: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class PosViewModel @Inject constructor(
    private val inventoryRepository: InventoryRepository,
    private val posRepository: PosRepository,
    private val accountingRepository: AccountingRepository,
    private val settingsRepository: SettingsRepository,
    private val escPosBluetoothPrinter: EscPosBluetoothPrinter,
    private val receiptExportHelper: ReceiptExportHelper,
    private val sessionManager: SessionManager,
    private val roleGuard: RoleGuard
) : ViewModel() {

    @Serializable
    private data class DeserializedCartItem(
        val productId: Long,
        val productName: String,
        val sku: String,
        val unitPriceMinor: Long,
        val quantity: Int,
        val itemDiscountMinor: Long
    )

    private val json = Json { ignoreUnknownKeys = true }

    private data class CartState(
        val searchQuery: String = "",
        val items: List<CartItemDraft> = emptyList(),
        val cartDiscountMinor: Long = 0L,
        val paymentMethod: PaymentMethod = PaymentMethod.CASH,
        val paidMinor: Long = 0L,
        val selectedCustomerId: Long? = null,
        val activeHeldCartId: Long? = null,
        val lastCompletedSale: SaleWithItems? = null,
        val isProcessing: Boolean = false,
        val statusMessage: String? = null,
        val errorMessage: String? = null
    )

    private val searchQueryFlow = MutableStateFlow("")
    private val cartState = MutableStateFlow(CartState())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val catalogFlow = searchQueryFlow.flatMapLatest { query ->
        if (query.isBlank()) {
            inventoryRepository.observeActiveProducts()
        } else {
            inventoryRepository.searchActiveProducts(query)
        }
    }

    val uiState: StateFlow<PosUiState> = combine(
        catalogFlow,
        cartState,
        accountingRepository.observeCustomers(),
        posRepository.observeHeldCarts(),
        posRepository.observeSalesHistory(),
        settingsRepository.settings
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val catalog = values[0] as List<ProductEntity>
        val cart = values[1] as CartState
        @Suppress("UNCHECKED_CAST")
        val customers = values[2] as List<CustomerEntity>
        @Suppress("UNCHECKED_CAST")
        val heldCarts = values[3] as List<HeldCartEntity>
        @Suppress("UNCHECKED_CAST")
        val salesHistory = values[4] as List<SaleWithItems>
        val settings = values[5] as StoreSettings

        val totals = MoneyMath.calculateCartTotals(
            items = cart.items,
            requestedCartDiscountMinor = cart.cartDiscountMinor,
            taxRateBps = settings.taxRateBps
        )
        val change = if (cart.paymentMethod == PaymentMethod.CASH) {
            MoneyMath.calculateChangeMinor(cart.paidMinor, totals.totalMinor)
        } else {
            0L
        }

        PosUiState(
            searchQuery = cart.searchQuery,
            catalogProducts = catalog,
            cartItems = cart.items,
            cartDiscountMinor = cart.cartDiscountMinor,
            paymentMethod = cart.paymentMethod,
            paidMinor = cart.paidMinor,
            selectedCustomerId = cart.selectedCustomerId,
            activeHeldCartId = cart.activeHeldCartId,
            customers = customers,
            heldCarts = heldCarts,
            salesHistory = salesHistory,
            settings = settings,
            totals = totals,
            changeMinor = change,
            lastCompletedSale = cart.lastCompletedSale,
            isProcessing = cart.isProcessing,
            isCurrentUserAdmin = roleGuard.isCurrentUserAdmin(),
            statusMessage = cart.statusMessage,
            errorMessage = cart.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PosUiState()
    )

    fun onSearchQueryChanged(query: String) {
        sessionManager.recordUserActivity()
        searchQueryFlow.value = query
        cartState.update { it.copy(searchQuery = query) }
    }

    fun onBarcodeScanned(barcode: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            val product = inventoryRepository.getProductByBarcode(barcode)
            if (product == null) {
                cartState.update {
                    it.copy(errorMessage = "No product found for barcode '$barcode'.")
                }
            } else {
                addProductToCart(product)
            }
        }
    }

    fun addProductToCart(product: ProductEntity) {
        sessionManager.recordUserActivity()
        cartState.update { state ->
            val existing = state.items.find { it.productId == product.id }
            val nextQty = (existing?.quantity ?: 0) + 1
            if (nextQty > product.stockQty) {
                return@update state.copy(
                    errorMessage = "Only ${product.stockQty} of ${product.name} in stock."
                )
            }
            val updatedItems = if (existing == null) {
                state.items + CartItemDraft(
                    productId = product.id,
                    productName = product.name,
                    sku = product.sku,
                    unitPriceMinor = product.priceMinor,
                    quantity = 1,
                    itemDiscountMinor = 0L
                )
            } else {
                state.items.map {
                    if (it.productId == product.id) it.copy(quantity = nextQty) else it
                }
            }
            state.copy(items = updatedItems, errorMessage = null, statusMessage = null)
        }
    }

    fun updateItemQuantity(productId: Long, newQuantity: Int) {
        sessionManager.recordUserActivity()
        if (newQuantity <= 0) {
            removeCartItem(productId)
            return
        }
        viewModelScope.launch {
            val product = inventoryRepository.getProductById(productId)
            if (product != null && newQuantity > product.stockQty) {
                cartState.update {
                    it.copy(errorMessage = "Only ${product.stockQty} of ${product.name} available.")
                }
                return@launch
            }
            cartState.update { state ->
                state.copy(
                    items = state.items.map {
                        if (it.productId == productId) it.copy(quantity = newQuantity) else it
                    },
                    errorMessage = null
                )
            }
        }
    }

    fun updateItemDiscount(productId: Long, discountMinor: Long) {
        sessionManager.recordUserActivity()
        cartState.update { state ->
            state.copy(
                items = state.items.map { item ->
                    if (item.productId == productId) {
                        val maxDiscount = item.unitPriceMinor * item.quantity
                        item.copy(itemDiscountMinor = discountMinor.coerceIn(0L, maxDiscount))
                    } else {
                        item
                    }
                },
                errorMessage = null
            )
        }
    }

    fun removeCartItem(productId: Long) {
        sessionManager.recordUserActivity()
        cartState.update { state ->
            state.copy(items = state.items.filterNot { it.productId == productId })
        }
    }

    fun setCartDiscountMinor(discountMinor: Long) {
        sessionManager.recordUserActivity()
        cartState.update { it.copy(cartDiscountMinor = discountMinor.coerceAtLeast(0L)) }
    }

    fun setPaymentMethod(method: PaymentMethod) {
        sessionManager.recordUserActivity()
        cartState.update { state ->
            val currentTotal = uiState.value.totals.totalMinor
            val defaultPaid = when (method) {
                PaymentMethod.CARD, PaymentMethod.TRANSFER -> currentTotal
                PaymentMethod.CREDIT -> 0L
                PaymentMethod.CASH -> state.paidMinor
            }
            state.copy(paymentMethod = method, paidMinor = defaultPaid, errorMessage = null)
        }
    }

    fun setPaidMinor(amountMinor: Long) {
        sessionManager.recordUserActivity()
        cartState.update { it.copy(paidMinor = amountMinor.coerceAtLeast(0L), errorMessage = null) }
    }

    fun selectCustomer(customerId: Long?) {
        sessionManager.recordUserActivity()
        cartState.update { it.copy(selectedCustomerId = customerId, errorMessage = null) }
    }

    fun clearCart() {
        sessionManager.recordUserActivity()
        cartState.update {
            CartState(searchQuery = it.searchQuery)
        }
    }

    fun holdCurrentCart(label: String) {
        sessionManager.recordUserActivity()
        val state = cartState.value
        if (state.items.isEmpty()) {
            cartState.update { it.copy(errorMessage = "Add items before holding a cart.") }
            return
        }
        viewModelScope.launch {
            try {
                val user = roleGuard.requireAuthenticated()
                posRepository.holdCart(
                    label = label,
                    cashierId = user.id,
                    customerId = state.selectedCustomerId,
                    cartDiscountMinor = state.cartDiscountMinor,
                    paymentMethod = state.paymentMethod,
                    items = state.items
                )
                cartState.update {
                    CartState(
                        searchQuery = it.searchQuery,
                        statusMessage = "Cart held as '$label'."
                    )
                }
            } catch (e: Exception) {
                cartState.update { it.copy(errorMessage = e.message ?: "Failed to hold cart.") }
            }
        }
    }

    fun resumeHeldCart(heldCart: HeldCartEntity) {
        sessionManager.recordUserActivity()
        try {
            val decoded = json.decodeFromString<List<DeserializedCartItem>>(heldCart.itemsJson)
                .map {
                    CartItemDraft(
                        productId = it.productId,
                        productName = it.productName,
                        sku = it.sku,
                        unitPriceMinor = it.unitPriceMinor,
                        quantity = it.quantity,
                        itemDiscountMinor = it.itemDiscountMinor
                    )
                }
            cartState.update {
                it.copy(
                    items = decoded,
                    cartDiscountMinor = heldCart.cartDiscountMinor,
                    paymentMethod = heldCart.paymentMethod,
                    selectedCustomerId = heldCart.customerId,
                    activeHeldCartId = heldCart.id,
                    paidMinor = 0L,
                    errorMessage = null,
                    statusMessage = "Resumed '${heldCart.label}'."
                )
            }
        } catch (e: Exception) {
            cartState.update { it.copy(errorMessage = "Could not restore held cart: ${e.message}") }
        }
    }

    fun deleteHeldCart(heldCartId: Long) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            posRepository.deleteHeldCart(heldCartId)
        }
    }

    fun checkout() {
        sessionManager.recordUserActivity()
        val currentUi = uiState.value
        val state = cartState.value
        if (state.items.isEmpty()) {
            cartState.update { it.copy(errorMessage = "Cart is empty.") }
            return
        }

        viewModelScope.launch {
            cartState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val user = roleGuard.requireAuthenticated()
                val effectivePaid = when (state.paymentMethod) {
                    PaymentMethod.CARD, PaymentMethod.TRANSFER ->
                        if (state.paidMinor == 0L) currentUi.totals.totalMinor else state.paidMinor
                    else -> state.paidMinor
                }
                val request = CheckoutRequest(
                    cashierId = user.id,
                    cashierName = user.displayName,
                    cashierRole = user.role,
                    customerId = state.selectedCustomerId,
                    items = state.items.map {
                        CheckoutLineRequest(
                            productId = it.productId,
                            quantity = it.quantity,
                            itemDiscountMinor = it.itemDiscountMinor
                        )
                    },
                    cartDiscountMinor = state.cartDiscountMinor,
                    taxRateBps = currentUi.settings.taxRateBps,
                    paidMinor = effectivePaid,
                    paymentMethod = state.paymentMethod,
                    heldCartIdToRemove = state.activeHeldCartId
                )
                val completed = posRepository.executeCheckout(request)
                cartState.update {
                    CartState(
                        searchQuery = it.searchQuery,
                        lastCompletedSale = completed,
                        statusMessage = "Sale ${completed.sale.receiptNumber} completed."
                    )
                }
            } catch (e: Exception) {
                cartState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.message ?: "Checkout failed."
                    )
                }
            }
        }
    }

    fun voidOrRefundSale(
        saleId: Long,
        newStatus: SaleStatus,
        reason: String,
        adminPinOverride: String? = null,
        biometricAdminApproved: Boolean = false
    ) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            cartState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                roleGuard.executeAsAdminOrWithOverride(
                    adminPinOverride = adminPinOverride,
                    biometricAdminApproved = biometricAdminApproved,
                    actionLabel = "${newStatus.name} Sale #$saleId"
                ) { approvingAdmin ->
                    posRepository.voidOrRefundSale(
                        saleId = saleId,
                        newStatus = newStatus,
                        reason = reason,
                        approvingAdminId = approvingAdmin.id,
                        approvingAdminName = approvingAdmin.displayName,
                        approvingAdminRole = approvingAdmin.role
                    )
                }
                cartState.update {
                    it.copy(
                        isProcessing = false,
                        statusMessage = "Sale updated to ${newStatus.name} and stock restored."
                    )
                }
            } catch (e: Exception) {
                cartState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.message ?: "Unable to process ${newStatus.name}."
                    )
                }
            }
        }
    }

    fun quickCreateCustomer(name: String, phone: String?) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            try {
                val user = roleGuard.requireAuthenticated()
                val customerId = accountingRepository.createCustomer(
                    actorUserId = user.id,
                    actorName = user.displayName,
                    actorRole = user.role,
                    name = name,
                    phone = phone,
                    notes = null
                )
                cartState.update {
                    it.copy(selectedCustomerId = customerId, statusMessage = "Customer '$name' added.")
                }
            } catch (e: Exception) {
                cartState.update { it.copy(errorMessage = e.message ?: "Failed to add customer.") }
            }
        }
    }

    fun printReceipt(saleWithItems: SaleWithItems) {
        sessionManager.recordUserActivity()
        val settings = uiState.value.settings
        val address = settings.selectedPrinterAddress
        if (address.isNullOrBlank()) {
            cartState.update {
                it.copy(errorMessage = "No Bluetooth printer selected. Use Share PDF/Image or select a printer in Settings.")
            }
            return
        }
        viewModelScope.launch {
            cartState.update { it.copy(isProcessing = true, errorMessage = null) }
            val receiptText = buildPlainReceiptText(saleWithItems, settings)
            escPosBluetoothPrinter.printTextWithSignature(
                printerAddress = address,
                formattedText = receiptText,
                includeSignature = shouldIncludeSignature(saleWithItems, settings),
                signatureLabel = settings.signatureLabel,
                receiptWidth = settings.receiptWidth
            )
                .onSuccess {
                    cartState.update {
                        it.copy(
                            isProcessing = false,
                            statusMessage = "Receipt sent to ${settings.selectedPrinterName ?: address}."
                        )
                    }
                }
                .onFailure { err ->
                    cartState.update {
                        it.copy(
                            isProcessing = false,
                            errorMessage = err.message ?: "Bluetooth printing failed."
                        )
                    }
                }
        }
    }

    fun shareReceiptPdf(activityContext: Context, saleWithItems: SaleWithItems) {
        sessionManager.recordUserActivity()
        val settings = uiState.value.settings
        viewModelScope.launch {
            receiptExportHelper.exportReceiptAsPdf(saleWithItems, settings)
                .onSuccess { uri ->
                    receiptExportHelper.launchShareUri(
                        activityContext = activityContext,
                        uri = uri,
                        mimeType = "application/pdf",
                        title = "Receipt ${saleWithItems.sale.receiptNumber}"
                    )
                }
                .onFailure { err ->
                    cartState.update { it.copy(errorMessage = err.message ?: "Failed to generate PDF receipt.") }
                }
        }
    }

    fun shareReceiptImage(activityContext: Context, saleWithItems: SaleWithItems) {
        sessionManager.recordUserActivity()
        val settings = uiState.value.settings
        viewModelScope.launch {
            receiptExportHelper.exportReceiptAsImage(saleWithItems, settings)
                .onSuccess { uri ->
                    receiptExportHelper.launchShareUri(
                        activityContext = activityContext,
                        uri = uri,
                        mimeType = "image/png",
                        title = "Receipt ${saleWithItems.sale.receiptNumber}"
                    )
                }
                .onFailure { err ->
                    cartState.update { it.copy(errorMessage = err.message ?: "Failed to generate receipt image.") }
                }
        }
    }

    fun dismissLastCompletedSale() {
        cartState.update { it.copy(lastCompletedSale = null) }
    }

    fun clearMessages() {
        cartState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
