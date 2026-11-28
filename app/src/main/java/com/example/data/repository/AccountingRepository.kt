package com.example.data.repository

import com.example.data.local.entity.CashReconciliationEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.LedgerEntryEntity
import com.example.data.local.entity.UserRole
import com.example.domain.model.AccountingPeriodSummary
import com.example.domain.model.TopSellerSummary
import kotlinx.coroutines.flow.Flow

interface AccountingRepository {
    fun observePeriodSummary(startEpochMs: Long, endEpochMs: Long): Flow<AccountingPeriodSummary>
    fun observeTopSellers(startEpochMs: Long, endEpochMs: Long, limit: Int = 10): Flow<List<TopSellerSummary>>
    fun observeLedgerEntries(startEpochMs: Long, endEpochMs: Long): Flow<List<LedgerEntryEntity>>
    fun observeCustomers(): Flow<List<CustomerEntity>>
    fun observeReconciliations(): Flow<List<CashReconciliationEntity>>

    suspend fun createCustomer(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        name: String,
        phone: String?,
        notes: String?
    ): Long

    suspend fun recordExpenseOrIncome(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        isExpense: Boolean,
        amountMinor: Long,
        description: String
    )

    suspend fun recordCustomerPayment(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        customerId: Long,
        amountMinor: Long,
        notes: String
    )

    suspend fun recordSupplierPayment(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        supplierId: Long,
        amountMinor: Long,
        notes: String
    )

    suspend fun closeDailyCashDrawer(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        businessDateIso: String,
        openingFloatMinor: Long,
        expectedCashMinor: Long,
        countedCashMinor: Long,
        notes: String?
    ): Long
}
