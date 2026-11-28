package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.UserRole
import com.example.data.preferences.StoreSettings
import com.example.data.repository.AccountingRepository
import com.example.data.repository.PosRepository
import com.example.data.repository.SettingsRepository
import com.example.domain.model.AccountingPeriodSummary
import com.example.domain.model.LowStockAlertItem
import com.example.security.RoleGuard
import com.example.security.SessionManager
import com.example.security.SessionState
import com.example.service.LowStockAlertService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class DashboardUiState(
    val userName: String = "",
    val userRole: UserRole = UserRole.SALES_REP,
    val isAdmin: Boolean = false,
    val settings: StoreSettings = StoreSettings(),
    val todaySummary: AccountingPeriodSummary? = null,
    val lowStockAlerts: List<LowStockAlertItem> = emptyList(),
    val heldCartsCount: Int = 0,
    val isBackupOverdue: Boolean = false,
    val daysSinceLastBackup: Int? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val roleGuard: RoleGuard,
    private val lowStockAlertService: LowStockAlertService,
    private val accountingRepository: AccountingRepository,
    private val posRepository: PosRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val todayBounds: Pair<Long, Long>
        get() {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            return start to end
        }

    val uiState: StateFlow<DashboardUiState> = combine(
        sessionManager.sessionState,
        settingsRepository.settings,
        lowStockAlertService.alerts,
        accountingRepository.observePeriodSummary(todayBounds.first, todayBounds.second),
        posRepository.observeHeldCarts(),
        statusMessage,
        errorMessage
    ) { values ->
        val session = values[0] as SessionState
        val settings = values[1] as StoreSettings
        @Suppress("UNCHECKED_CAST")
        val alerts = values[2] as List<LowStockAlertItem>
        val todaySummary = values[3] as AccountingPeriodSummary
        @Suppress("UNCHECKED_CAST")
        val heldCarts = values[4] as List<*>
        val status = values[5] as String?
        val error = values[6] as String?

        val user = (session as? SessionState.Unlocked)?.user
        val isAdmin = user?.role == UserRole.ADMIN
        val now = System.currentTimeMillis()
        val millisPerDay = 86_400_000L
        val daysSinceBackup = if (settings.lastBackupEpochMs > 0L) {
            ((now - settings.lastBackupEpochMs) / millisPerDay).toInt().coerceAtLeast(0)
        } else {
            null
        }
        val backupOverdue = isAdmin && (
            settings.lastBackupEpochMs == 0L ||
                (now - settings.lastBackupEpochMs) >= settings.backupReminderDays * millisPerDay
            )

        DashboardUiState(
            userName = user?.displayName.orEmpty(),
            userRole = user?.role ?: UserRole.SALES_REP,
            isAdmin = isAdmin,
            settings = settings,
            todaySummary = if (isAdmin) todaySummary else null,
            lowStockAlerts = alerts,
            heldCartsCount = heldCarts.size,
            isBackupOverdue = backupOverdue,
            daysSinceLastBackup = daysSinceBackup,
            statusMessage = status,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState()
    )

    fun createQuickRestockOrder(
        productId: Long,
        adminPinOverride: String? = null,
        biometricAdminApproved: Boolean = false
    ) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            try {
                val orderId = roleGuard.executeAsAdminOrWithOverride(
                    adminPinOverride = adminPinOverride,
                    biometricAdminApproved = biometricAdminApproved,
                    actionLabel = "Create Restock Order"
                ) { admin ->
                    lowStockAlertService.createQuickRestockOrder(
                        productId = productId,
                        actorUserId = admin.id,
                        actorName = admin.displayName,
                        actorRole = admin.role
                    )
                }
                statusMessage.value = "Restock order #$orderId created."
                errorMessage.value = null
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Unable to create restock order."
            }
        }
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }
}
