package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.data.local.entity.UserRole
import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

@Serializable
data object PosRoute

@Serializable
data object InventoryRoute

@Serializable
data object SalesHistoryRoute

@Serializable
data object AccountsRoute

@Serializable
data object StaffRoute

@Serializable
data object SettingsRoute

data class TopLevelDestination(
    val route: Any,
    val routeKey: String,
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val adminOnly: Boolean,
    val testTag: String
)

object VienscoDestinations {
    val all = listOf(
        TopLevelDestination(
            route = DashboardRoute,
            routeKey = "DashboardRoute",
            labelRes = R.string.nav_dashboard,
            selectedIcon = Icons.Filled.Dashboard,
            unselectedIcon = Icons.Outlined.Dashboard,
            adminOnly = false,
            testTag = "nav_dashboard"
        ),
        TopLevelDestination(
            route = PosRoute,
            routeKey = "PosRoute",
            labelRes = R.string.nav_pos,
            selectedIcon = Icons.Filled.PointOfSale,
            unselectedIcon = Icons.Outlined.PointOfSale,
            adminOnly = false,
            testTag = "nav_pos"
        ),
        TopLevelDestination(
            route = InventoryRoute,
            routeKey = "InventoryRoute",
            labelRes = R.string.nav_inventory,
            selectedIcon = Icons.Filled.Inventory2,
            unselectedIcon = Icons.Outlined.Inventory2,
            adminOnly = true,
            testTag = "nav_inventory"
        ),
        TopLevelDestination(
            route = SalesHistoryRoute,
            routeKey = "SalesHistoryRoute",
            labelRes = R.string.nav_sales,
            selectedIcon = Icons.Filled.ReceiptLong,
            unselectedIcon = Icons.Outlined.ReceiptLong,
            adminOnly = false,
            testTag = "nav_sales"
        ),
        TopLevelDestination(
            route = AccountsRoute,
            routeKey = "AccountsRoute",
            labelRes = R.string.nav_accounts,
            selectedIcon = Icons.Filled.AccountBalance,
            unselectedIcon = Icons.Outlined.AccountBalance,
            adminOnly = true,
            testTag = "nav_accounts"
        ),
        TopLevelDestination(
            route = StaffRoute,
            routeKey = "StaffRoute",
            labelRes = R.string.nav_staff,
            selectedIcon = Icons.Filled.Group,
            unselectedIcon = Icons.Outlined.Group,
            adminOnly = true,
            testTag = "nav_staff"
        ),
        TopLevelDestination(
            route = SettingsRoute,
            routeKey = "SettingsRoute",
            labelRes = R.string.nav_settings,
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            adminOnly = true,
            testTag = "nav_settings"
        )
    )

    fun visibleForRole(role: UserRole): List<TopLevelDestination> =
        if (role == UserRole.ADMIN) all else all.filter { !it.adminOnly }
}
