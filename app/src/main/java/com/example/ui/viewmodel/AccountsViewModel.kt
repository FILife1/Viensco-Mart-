package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CashReconciliationEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.LedgerEntryEntity
import com.example.data.local.entity.ReceiptWidth
import com.example.data.local.entity.SupplierEntity
import com.example.data.preferences.StoreSettings
import com.example.data.repository.AccountingRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.SettingsRepository
import com.example.domain.model.AccountingPeriodSummary
import com.example.domain.model.TopSellerSummary
import com.example.hardware.EscPosBluetoothPrinter
import com.example.security.RoleGuard
import com.example.security.SessionManager
import com.example.service.AuditLogReportGenerator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

enum class AccountingPeriodFilter {
    TODAY,
    THIS_MONTH,
    CUSTOM
}

data class AccountsUiState(
    val periodFilter: AccountingPeriodFilter = AccountingPeriodFilter.TODAY,
    val startEpochMs: Long = 0L,
    val endEpochMs: Long = 0L,
    val summary: AccountingPeriodSummary = AccountingPeriodSummary(0L, 0L, 0L, 0L, 0L, 0L, 0, 0L),
    val topSellers: List<TopSellerSummary> = emptyList(),
    val ledgerEntries: List<LedgerEntryEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val reconciliations: List<CashReconciliationEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val generatedAuditReport: String? = null,
    val settings: StoreSettings = StoreSettings(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val accountingRepository: AccountingRepository,
    private val inventoryRepository: InventoryRepository,
    private val auditRepository: AuditRepository,
    private val settingsRepository: SettingsRepository,
    private val auditLogReportGenerator: AuditLogReportGenerator,
    private val escPosBluetoothPrinter: EscPosBluetoothPrinter,
    private val sessionManager: SessionManager,
    private val roleGuard: RoleGuard
) : ViewModel() {

    private val periodFilter = MutableStateFlow(AccountingPeriodFilter.TODAY)
    private val customRange = MutableStateFlow(computeBoundsFor(AccountingPeriodFilter.TODAY))
    private val generatedAuditReport = MutableStateFlow<String?>(null)
    private val isBusy = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val activeRangeFlow = combine(periodFilter, customRange) { filter, custom ->
        when (filter) {
            AccountingPeriodFilter.TODAY -> computeBoundsFor(AccountingPeriodFilter.TODAY)
            AccountingPeriodFilter.THIS_MONTH -> computeBoundsFor(AccountingPeriodFilter.THIS_MONTH)
            AccountingPeriodFilter.CUSTOM -> custom
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val periodMetricsFlow = activeRangeFlow.flatMapLatest { (start, end) ->
        combine(
            accountingRepository.observePeriodSummary(start, end),
            accountingRepository.observeTopSellers(start, end, 10),
            accountingRepository.observeLedgerEntries(start, end),
            auditRepository.observeLogsByDateRange(start, end)
        ) { summary, topSellers, ledger, logs ->
            listOf(start, end, summary, topSellers, ledger, logs)
        }
    }

    val uiState: StateFlow<AccountsUiState> = combine(
        periodFilter,
        periodMetricsFlow,
        combine(
            accountingRepository.observeCustomers(),
            inventoryRepository.observeSuppliers(),
            accountingRepository.observeReconciliations(),
            settingsRepository.settings
        ) { customers, suppliers, reconciliations, settings ->
            listOf(customers, suppliers, reconciliations, settings)
        },
        combine(generatedAuditReport, isBusy, statusMessage, errorMessage) { report, busy, status, err ->
            listOf(report, busy, status, err)
        }
    ) { filter, metrics, parties, flags ->
        val start = metrics[0] as Long
        val end = metrics[1] as Long
        val summary = metrics[2] as AccountingPeriodSummary
        @Suppress("UNCHECKED_CAST")
        val topSellers = metrics[3] as List<TopSellerSummary>
        @Suppress("UNCHECKED_CAST")
        val ledger = metrics[4] as List<LedgerEntryEntity>
        @Suppress("UNCHECKED_CAST")
        val logs = metrics[5] as List<AuditLogEntity>

        @Suppress("UNCHECKED_CAST")
        val customers = parties[0] as List<CustomerEntity>
        @Suppress("UNCHECKED_CAST")
        val suppliers = parties[1] as List<SupplierEntity>
        @Suppress("UNCHECKED_CAST")
        val reconciliations = parties[2] as List<CashReconciliationEntity>
        val settings = parties[3] as StoreSettings

        AccountsUiState(
            periodFilter = filter,
            startEpochMs = start,
            endEpochMs = end,
            summary = summary,
            topSellers = topSellers,
            ledgerEntries = ledger,
            customers = customers,
            suppliers = suppliers,
            reconciliations = reconciliations,
            auditLogs = logs,
            generatedAuditReport = flags[0] as String?,
            settings = settings,
            isBusy = flags[1] as Boolean,
            statusMessage = flags[2] as String?,
            errorMessage = flags[3] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AccountsUiState()
    )

    fun setPeriodFilter(filter: AccountingPeriodFilter) {
        sessionManager.recordUserActivity()
        periodFilter.value = filter
    }

    fun setCustomDateRange(startEpochMs: Long, endEpochMs: Long) {
        sessionManager.recordUserActivity()
        customRange.value = minOf(startEpochMs, endEpochMs) to maxOf(startEpochMs, endEpochMs)
        periodFilter.value = AccountingPeriodFilter.CUSTOM
    }

    fun recordExpenseOrIncome(isExpense: Boolean, amountMinor: Long, description: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                accountingRepository.recordExpenseOrIncome(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    isExpense = isExpense,
                    amountMinor = amountMinor,
                    description = description
                )
                statusMessage.value = if (isExpense) "Expense recorded." else "Other income recorded."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to save entry."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun recordCustomerPayment(customerId: Long, amountMinor: Long, notes: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                accountingRepository.recordCustomerPayment(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    customerId = customerId,
                    amountMinor = amountMinor,
                    notes = notes
                )
                statusMessage.value = "Customer payment recorded."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to record customer payment."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun recordSupplierPayment(supplierId: Long, amountMinor: Long, notes: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                accountingRepository.recordSupplierPayment(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    supplierId = supplierId,
                    amountMinor = amountMinor,
                    notes = notes
                )
                statusMessage.value = "Supplier payment recorded."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to record supplier payment."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun closeDailyCashDrawer(
        openingFloatMinor: Long,
        countedCashMinor: Long,
        notes: String?
    ) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                val today = LocalDate.now(ZoneId.systemDefault()).toString()
                val expectedCash = openingFloatMinor + uiState.value.summary.cashSalesMinor
                accountingRepository.closeDailyCashDrawer(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    businessDateIso = today,
                    openingFloatMinor = openingFloatMinor,
                    expectedCashMinor = expectedCash,
                    countedCashMinor = countedCashMinor,
                    notes = notes
                )
                statusMessage.value = "End-of-day cash drawer closed."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to close cash drawer."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun generateAuditReport(widthOverride: ReceiptWidth? = null) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                roleGuard.requireAdmin()
                val state = uiState.value
                val report = auditLogReportGenerator.generateReport(
                    startEpochMs = state.startEpochMs,
                    endEpochMs = state.endEpochMs,
                    widthOverride = widthOverride
                )
                generatedAuditReport.value = report
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to generate audit report."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun printAuditReport(reportText: String) {
        sessionManager.recordUserActivity()
        val address = uiState.value.settings.selectedPrinterAddress
        if (address.isNullOrBlank()) {
            errorMessage.value = "No Bluetooth printer selected in Settings."
            return
        }
        viewModelScope.launch {
            isBusy.value = true
            try {
                roleGuard.requireAdmin()
                escPosBluetoothPrinter.printText(address, reportText)
                    .onSuccess { statusMessage.value = "Audit report printed." }
                    .onFailure { err -> errorMessage.value = err.message ?: "Bluetooth print failed." }
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Admin authorization required."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun clearAuditReportPreview() {
        generatedAuditReport.value = null
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }

    private fun computeBoundsFor(filter: AccountingPeriodFilter): Pair<Long, Long> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        return when (filter) {
            AccountingPeriodFilter.TODAY, AccountingPeriodFilter.CUSTOM -> {
                val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
                val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
                start to end
            }
            AccountingPeriodFilter.THIS_MONTH -> {
                val ym = YearMonth.from(today)
                val start = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val end = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
                start to end
            }
        }
    }
}
