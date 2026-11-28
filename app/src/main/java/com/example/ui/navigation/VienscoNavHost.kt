package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.UserRole
import com.example.security.BiometricAuthHelper
import com.example.ui.components.AdminOverrideDialog
import com.example.ui.components.BarcodeLookupDialog
import com.example.ui.screen.AccountsScreen
import com.example.ui.screen.DashboardScreen
import com.example.ui.screen.InventoryScreen
import com.example.ui.screen.PosScreen
import com.example.ui.screen.SalesHistoryScreen
import com.example.ui.screen.SettingsScreen
import com.example.ui.screen.StaffScreen
import com.example.ui.viewmodel.AccountsViewModel
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.InventoryViewModel
import com.example.ui.viewmodel.PosViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.StaffViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VienscoNavHost(
    currentUser: UserEntity,
    activeUsers: List<UserEntity>,
    biometricAuthHelper: BiometricAuthHelper,
    highlightedRestockProductId: Long?,
    onSwitchToSalesRep: (Long) -> Unit,
    onSwitchToAdminWithPin: (String) -> Unit,
    onSwitchToAdminWithBiometric: () -> Unit,
    onLockSession: () -> Unit,
    onUserInteraction: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isAdmin = currentUser.role == UserRole.ADMIN
    val visibleDestinations = remember(currentUser.role) {
        VienscoDestinations.visibleForRole(currentUser.role)
    }

    var showQuickScanDialog by remember { mutableStateOf(false) }
    var showSwitchSalesDialog by remember { mutableStateOf(false) }
    var showSwitchAdminPrompt by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val dashboardViewModel: DashboardViewModel = hiltViewModel()
    val posViewModel: PosViewModel = hiltViewModel()
    val inventoryViewModel: InventoryViewModel = hiltViewModel()
    val accountsViewModel: AccountsViewModel = hiltViewModel()
    val staffViewModel: StaffViewModel = hiltViewModel()
    val settingsViewModel: SettingsViewModel = hiltViewModel()

    fun navigateTopLevel(route: Any) {
        onUserInteraction()
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (showQuickScanDialog) {
        BarcodeLookupDialog(
            onBarcodeSubmitted = { code ->
                showQuickScanDialog = false
                posViewModel.onBarcodeScanned(code)
                navigateTopLevel(PosRoute)
            },
            onDismiss = { showQuickScanDialog = false }
        )
    }

    if (showSwitchSalesDialog) {
        val activeSalesReps = activeUsers.filter { it.role == UserRole.SALES_REP && it.isActive }
        AlertDialog(
            onDismissRequest = { showSwitchSalesDialog = false },
            title = { Text(stringResource(R.string.dialog_switch_sales_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeSalesReps.isEmpty()) {
                        Text(stringResource(R.string.dialog_no_sales_rep))
                    } else {
                        activeSalesReps.forEach { rep ->
                            Button(
                                onClick = {
                                    showSwitchSalesDialog = false
                                    onSwitchToSalesRep(rep.id)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${rep.displayName} (@${rep.username})")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (activeSalesReps.isEmpty()) {
                    Button(
                        onClick = {
                            showSwitchSalesDialog = false
                            navigateTopLevel(StaffRoute)
                        }
                    ) {
                        Text(stringResource(R.string.nav_staff))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchSalesDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showSwitchAdminPrompt) {
        AdminOverrideDialog(
            actionLabel = stringResource(R.string.action_switch_to_admin),
            biometricAuthHelper = biometricAuthHelper,
            onConfirmPin = { pin ->
                showSwitchAdminPrompt = false
                onSwitchToAdminWithPin(pin)
            },
            onBiometricApproved = {
                showSwitchAdminPrompt = false
                onSwitchToAdminWithBiometric()
            },
            onDismiss = { showSwitchAdminPrompt = false }
        )
    }

    fun isSelected(dest: TopLevelDestination): Boolean = when (dest.route) {
        is DashboardRoute -> currentDestination?.hasRoute<DashboardRoute>() == true
        is PosRoute -> currentDestination?.hasRoute<PosRoute>() == true
        is InventoryRoute -> currentDestination?.hasRoute<InventoryRoute>() == true
        is SalesHistoryRoute -> currentDestination?.hasRoute<SalesHistoryRoute>() == true
        is AccountsRoute -> currentDestination?.hasRoute<AccountsRoute>() == true
        is StaffRoute -> currentDestination?.hasRoute<StaffRoute>() == true
        is SettingsRoute -> currentDestination?.hasRoute<SettingsRoute>() == true
        else -> false
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val bottomBarDestinations = remember(visibleDestinations) {
            if (visibleDestinations.size <= 5) {
                visibleDestinations
            } else {
                visibleDestinations.filter {
                    it.route !is StaffRoute && it.route !is SettingsRoute
                }
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.viensco_mart_v_logo_1795834363573),
                                contentDescription = stringResource(R.string.cd_app_logo),
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${currentUser.displayName} • ${
                                        if (isAdmin) {
                                            stringResource(R.string.dashboard_role_admin)
                                        } else {
                                            stringResource(R.string.dashboard_role_sales_rep)
                                        }
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                if (isAdmin) {
                                    showSwitchSalesDialog = true
                                } else {
                                    showSwitchAdminPrompt = true
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topbar_switch_mode_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SwapHoriz,
                                contentDescription = if (isAdmin) {
                                    stringResource(R.string.action_switch_to_sales)
                                } else {
                                    stringResource(R.string.action_switch_to_admin)
                                }
                            )
                        }
                        if (!useNavigationRail && isAdmin) {
                            IconButton(
                                onClick = { navigateTopLevel(StaffRoute) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topbar_staff_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Group,
                                    contentDescription = stringResource(R.string.nav_staff)
                                )
                            }
                            IconButton(
                                onClick = { navigateTopLevel(SettingsRoute) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topbar_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.nav_settings)
                                )
                            }
                        }
                        IconButton(
                            onClick = onLockSession,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topbar_lock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = stringResource(R.string.cd_lock_session)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        bottomBarDestinations.forEach { dest ->
                            val selected = isSelected(dest)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.weight(0.05f))
                        visibleDestinations.forEach { dest ->
                            val selected = isSelected(dest)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = DashboardRoute,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    composable<DashboardRoute> {
                        val state by dashboardViewModel.uiState.collectAsStateWithLifecycle()
                        DashboardScreen(
                            uiState = state,
                            biometricAuthHelper = biometricAuthHelper,
                            highlightedRestockProductId = highlightedRestockProductId,
                            onOpenPos = { navigateTopLevel(PosRoute) },
                            onOpenBarcodeLookup = { showQuickScanDialog = true },
                            onOpenSalesHistory = { navigateTopLevel(SalesHistoryRoute) },
                            onOpenInventory = {
                                if (isAdmin) navigateTopLevel(InventoryRoute)
                            },
                            onOpenSettingsBackup = {
                                if (isAdmin) navigateTopLevel(SettingsRoute)
                            },
                            onCreateRestockOrder = dashboardViewModel::createQuickRestockOrder,
                            onClearMessages = dashboardViewModel::clearMessages
                        )
                    }

                    composable<PosRoute> {
                        val state by posViewModel.uiState.collectAsStateWithLifecycle()
                        PosScreen(
                            uiState = state,
                            onSearchQueryChanged = posViewModel::onSearchQueryChanged,
                            onBarcodeScanned = posViewModel::onBarcodeScanned,
                            onAddProductToCart = posViewModel::addProductToCart,
                            onUpdateItemQuantity = posViewModel::updateItemQuantity,
                            onUpdateItemDiscount = posViewModel::updateItemDiscount,
                            onRemoveCartItem = posViewModel::removeCartItem,
                            onCartDiscountChanged = posViewModel::setCartDiscountMinor,
                            onPaymentMethodChanged = posViewModel::setPaymentMethod,
                            onPaidMinorChanged = posViewModel::setPaidMinor,
                            onSelectCustomer = posViewModel::selectCustomer,
                            onQuickCreateCustomer = posViewModel::quickCreateCustomer,
                            onHoldCart = posViewModel::holdCurrentCart,
                            onResumeHeldCart = posViewModel::resumeHeldCart,
                            onDeleteHeldCart = posViewModel::deleteHeldCart,
                            onClearCart = posViewModel::clearCart,
                            onCheckout = posViewModel::checkout,
                            onPrintReceipt = posViewModel::printReceipt,
                            onShareReceiptPdf = posViewModel::shareReceiptPdf,
                            onShareReceiptImage = posViewModel::shareReceiptImage,
                            onDismissCompletedSale = posViewModel::dismissLastCompletedSale,
                            onClearMessages = posViewModel::clearMessages
                        )
                    }

                    composable<SalesHistoryRoute> {
                        val state by posViewModel.uiState.collectAsStateWithLifecycle()
                        SalesHistoryScreen(
                            salesHistory = state.salesHistory,
                            settings = state.settings,
                            isCurrentUserAdmin = isAdmin,
                            biometricAuthHelper = biometricAuthHelper,
                            statusMessage = state.statusMessage,
                            errorMessage = state.errorMessage,
                            onVoidOrRefundSale = posViewModel::voidOrRefundSale,
                            onPrintReceipt = posViewModel::printReceipt,
                            onShareReceiptPdf = posViewModel::shareReceiptPdf,
                            onShareReceiptImage = posViewModel::shareReceiptImage,
                            onClearMessages = posViewModel::clearMessages
                        )
                    }

                    composable<InventoryRoute> {
                        if (isAdmin) {
                            val state by inventoryViewModel.uiState.collectAsStateWithLifecycle()
                            InventoryScreen(
                                uiState = state,
                                onSearchQueryChange = inventoryViewModel::setSearchQuery,
                                onCategoryFilterChange = inventoryViewModel::setCategoryFilter,
                                onLowStockOnlyChange = inventoryViewModel::setLowStockOnly,
                                onFindProductByBarcode = inventoryViewModel::findProductByBarcode,
                                onCompressPickedPhoto = inventoryViewModel::compressPickedPhoto,
                                onCompressCapturedPhoto = inventoryViewModel::compressCapturedPhoto,
                                onSelectProductMovements = inventoryViewModel::selectProductForMovements,
                                onSaveProduct = inventoryViewModel::saveProduct,
                                onDeleteProduct = inventoryViewModel::deleteProduct,
                                onRecordStockIn = inventoryViewModel::recordStockIn,
                                onRecordStockAdjustment = inventoryViewModel::recordStockAdjustment,
                                onCreateSupplier = inventoryViewModel::createSupplier,
                                onUpdateRestockOrderStatus = inventoryViewModel::updateRestockOrderStatus,
                                onPrintRestockInvoice = inventoryViewModel::printRestockInvoice,
                                onShareRestockInvoicePdf = inventoryViewModel::shareRestockInvoicePdf,
                                onShareRestockInvoiceImage = inventoryViewModel::shareRestockInvoiceImage,
                                onClearMessages = inventoryViewModel::clearMessages
                            )
                        }
                    }

                    composable<AccountsRoute> {
                        if (isAdmin) {
                            val state by accountsViewModel.uiState.collectAsStateWithLifecycle()
                            AccountsScreen(
                                uiState = state,
                                onPeriodFilterChanged = accountsViewModel::setPeriodFilter,
                                onRecordExpenseOrIncome = accountsViewModel::recordExpenseOrIncome,
                                onRecordCustomerPayment = accountsViewModel::recordCustomerPayment,
                                onRecordSupplierPayment = accountsViewModel::recordSupplierPayment,
                                onCloseDailyCashDrawer = accountsViewModel::closeDailyCashDrawer,
                                onGenerateAuditReport = accountsViewModel::generateAuditReport,
                                onPrintAuditReport = accountsViewModel::printAuditReport,
                                onDismissAuditReport = accountsViewModel::clearAuditReportPreview,
                                onClearMessages = accountsViewModel::clearMessages
                            )
                        }
                    }

                    composable<StaffRoute> {
                        if (isAdmin) {
                            val state by staffViewModel.uiState.collectAsStateWithLifecycle()
                            StaffScreen(
                                uiState = state,
                                onAddSalesRep = staffViewModel::addSalesRep,
                                onSetUserActive = staffViewModel::setUserActive,
                                onResetUserPin = staffViewModel::resetUserPin,
                                onClearMessages = staffViewModel::clearMessages
                            )
                        }
                    }

                    composable<SettingsRoute> {
                        if (isAdmin) {
                            val state by settingsViewModel.uiState.collectAsStateWithLifecycle()
                            SettingsScreen(
                                uiState = state,
                                onSaveStoreProfile = settingsViewModel::saveStoreProfile,
                                onSaveReceiptPreferences = settingsViewModel::saveReceiptPreferences,
                                onLoadPairedPrinters = settingsViewModel::loadPairedPrinters,
                                onSelectPrinter = settingsViewModel::selectBluetoothPrinter,
                                onTestPrint = settingsViewModel::testPrintSelectedPrinter,
                                onUpdateAutoLockMinutes = settingsViewModel::updateAutoLockMinutes,
                                onExportBackup = settingsViewModel::exportBackup,
                                onImportBackup = settingsViewModel::importBackup,
                                onClearMessages = settingsViewModel::clearMessages
                            )
                        }
                    }
                }
            }
        }
    }
}
