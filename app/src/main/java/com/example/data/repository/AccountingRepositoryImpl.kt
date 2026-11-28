package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.VienscoDatabase
import com.example.data.local.dao.CashReconciliationDao
import com.example.data.local.dao.CustomerDao
import com.example.data.local.dao.LedgerDao
import com.example.data.local.dao.SaleDao
import com.example.data.local.dao.SupplierDao
import com.example.data.local.entity.CashReconciliationEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.LedgerDirection
import com.example.data.local.entity.LedgerEntryEntity
import com.example.data.local.entity.LedgerEntryType
import com.example.data.local.entity.UserRole
import com.example.domain.model.AccountingPeriodSummary
import com.example.domain.model.TopSellerSummary
import com.example.domain.model.UnauthorizedActionException
import com.example.domain.model.ValidationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountingRepositoryImpl @Inject constructor(
    private val database: VienscoDatabase,
    private val saleDao: SaleDao,
    private val ledgerDao: LedgerDao,
    private val customerDao: CustomerDao,
    private val supplierDao: SupplierDao,
    private val cashReconciliationDao: CashReconciliationDao,
    private val auditRepository: AuditRepository
) : AccountingRepository {

    override fun observePeriodSummary(
        startEpochMs: Long,
        endEpochMs: Long
    ): Flow<AccountingPeriodSummary> {
        val grossRevenueFlow = ledgerDao.observeSumByType(
            LedgerEntryType.SALE_REVENUE, startEpochMs, endEpochMs
        )
        val refundsFlow = ledgerDao.observeSumByType(
            LedgerEntryType.REFUND, startEpochMs, endEpochMs
        )
        val voidsFlow = ledgerDao.observeSumByType(
            LedgerEntryType.VOID_REVERSAL, startEpochMs, endEpochMs
        )
        val cogsFlow = ledgerDao.observeSumByType(
            LedgerEntryType.COGS, startEpochMs, endEpochMs
        )
        val expensesFlow = ledgerDao.observeSumByType(
            LedgerEntryType.EXPENSE, startEpochMs, endEpochMs
        )
        val otherIncomeFlow = ledgerDao.observeSumByType(
            LedgerEntryType.OTHER_INCOME, startEpochMs, endEpochMs
        )
        val salesCountFlow = saleDao.observeCompletedSalesCount(startEpochMs, endEpochMs)
        val cashSalesFlow = saleDao.observeCashSalesTotal(startEpochMs, endEpochMs)

        return combine(
            combine(grossRevenueFlow, refundsFlow, voidsFlow, cogsFlow) { rev, ref, voidAmt, cogs ->
                val netRevenue = (rev - ref - voidAmt).coerceAtLeast(0L)
                Pair(netRevenue, cogs.coerceAtLeast(0L))
            },
            combine(expensesFlow, otherIncomeFlow, salesCountFlow, cashSalesFlow) { exp, inc, count, cash ->
                listOf(exp, inc, count.toLong(), cash)
            }
        ) { (netRevenue, cogs), metrics ->
            val expenses = metrics[0]
            val otherIncome = metrics[1]
            val salesCount = metrics[2].toInt()
            val cashSales = metrics[3]
            val grossProfit = netRevenue - cogs
            val netProfit = grossProfit + otherIncome - expenses
            AccountingPeriodSummary(
                revenueMinor = netRevenue,
                cogsMinor = cogs,
                grossProfitMinor = grossProfit,
                expensesMinor = expenses,
                otherIncomeMinor = otherIncome,
                netProfitMinor = netProfit,
                completedSalesCount = salesCount,
                cashSalesMinor = cashSales
            )
        }
    }

    override fun observeTopSellers(
        startEpochMs: Long,
        endEpochMs: Long,
        limit: Int
    ): Flow<List<TopSellerSummary>> =
        saleDao.observeTopSellers(startEpochMs, endEpochMs, limit).map { rows ->
            rows.map {
                TopSellerSummary(
                    productId = it.productId,
                    productName = it.productName,
                    totalQuantitySold = it.totalQuantitySold,
                    totalRevenueMinor = it.totalRevenueMinor
                )
            }
        }

    override fun observeLedgerEntries(
        startEpochMs: Long,
        endEpochMs: Long
    ): Flow<List<LedgerEntryEntity>> =
        ledgerDao.observeByDateRange(startEpochMs, endEpochMs)

    override fun observeCustomers(): Flow<List<CustomerEntity>> =
        customerDao.observeAll()

    override fun observeReconciliations(): Flow<List<CashReconciliationEntity>> =
        cashReconciliationDao.observeAll()

    override suspend fun createCustomer(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        name: String,
        phone: String?,
        notes: String?
    ): Long {
        if (name.isBlank()) throw ValidationException("Customer name is required.")
        val now = System.currentTimeMillis()
        val id = customerDao.insert(
            CustomerEntity(
                name = name.trim(),
                phone = phone?.trim()?.takeIf { it.isNotEmpty() },
                notes = notes?.trim()?.takeIf { it.isNotEmpty() },
                creditBalanceMinor = 0L,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
        auditRepository.recordAction(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            action = "CUSTOMER_CREATED",
            targetType = "CUSTOMER",
            targetId = id,
            details = "Created customer ${name.trim()}"
        )
        return id
    }

    override suspend fun recordExpenseOrIncome(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        isExpense: Boolean,
        amountMinor: Long,
        description: String
    ) {
        requireAdmin(actorRole)
        if (amountMinor <= 0L) throw ValidationException("Amount must be greater than zero.")
        if (description.isBlank()) throw ValidationException("Description is required.")

        val now = System.currentTimeMillis()
        database.withTransaction {
            val type = if (isExpense) LedgerEntryType.EXPENSE else LedgerEntryType.OTHER_INCOME
            val direction = if (isExpense) LedgerDirection.DEBIT else LedgerDirection.CREDIT
            val id = ledgerDao.insert(
                LedgerEntryEntity(
                    entryType = type,
                    amountMinor = amountMinor,
                    direction = direction,
                    referenceType = "MANUAL_ENTRY",
                    referenceId = null,
                    partyId = null,
                    description = description.trim(),
                    actorUserId = actorUserId,
                    createdAtEpochMs = now
                )
            )
            auditRepository.recordAction(
                actorUserId = actorUserId,
                actorName = actorName,
                actorRole = actorRole,
                action = if (isExpense) "EXPENSE_RECORDED" else "OTHER_INCOME_RECORDED",
                targetType = "LEDGER",
                targetId = id,
                details = "${type.name} amount=$amountMinor desc=${description.trim()}"
            )
        }
    }

    override suspend fun recordCustomerPayment(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        customerId: Long,
        amountMinor: Long,
        notes: String
    ) {
        requireAdmin(actorRole)
        if (amountMinor <= 0L) throw ValidationException("Payment amount must be positive.")

        val now = System.currentTimeMillis()
        database.withTransaction {
            val customer = customerDao.getById(customerId)
                ?: throw ValidationException("Customer not found.")
            if (amountMinor > customer.creditBalanceMinor) {
                throw ValidationException("Payment exceeds outstanding receivable balance.")
            }

            customerDao.adjustCreditBalance(customerId, -amountMinor, now)
            ledgerDao.insert(
                LedgerEntryEntity(
                    entryType = LedgerEntryType.CUSTOMER_PAYMENT,
                    amountMinor = amountMinor,
                    direction = LedgerDirection.CREDIT,
                    referenceType = "CUSTOMER_PAYMENT",
                    referenceId = customerId,
                    partyId = customerId,
                    description = notes.trim().ifEmpty { "Customer credit payment from ${customer.name}" },
                    actorUserId = actorUserId,
                    createdAtEpochMs = now
                )
            )
            auditRepository.recordAction(
                actorUserId = actorUserId,
                actorName = actorName,
                actorRole = actorRole,
                action = "CUSTOMER_PAYMENT_RECORDED",
                targetType = "CUSTOMER",
                targetId = customerId,
                details = "Recorded customer payment amount=$amountMinor for ${customer.name}"
            )
        }
    }

    override suspend fun recordSupplierPayment(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        supplierId: Long,
        amountMinor: Long,
        notes: String
    ) {
        requireAdmin(actorRole)
        if (amountMinor <= 0L) throw ValidationException("Payment amount must be positive.")

        val now = System.currentTimeMillis()
        database.withTransaction {
            val supplier = supplierDao.getById(supplierId)
                ?: throw ValidationException("Supplier not found.")
            if (amountMinor > supplier.balancePayableMinor) {
                throw ValidationException("Payment exceeds outstanding payable balance.")
            }

            supplierDao.adjustPayableBalance(supplierId, -amountMinor, now)
            ledgerDao.insert(
                LedgerEntryEntity(
                    entryType = LedgerEntryType.SUPPLIER_PAYMENT,
                    amountMinor = amountMinor,
                    direction = LedgerDirection.DEBIT,
                    referenceType = "SUPPLIER_PAYMENT",
                    referenceId = supplierId,
                    partyId = supplierId,
                    description = notes.trim().ifEmpty { "Supplier payment to ${supplier.name}" },
                    actorUserId = actorUserId,
                    createdAtEpochMs = now
                )
            )
            auditRepository.recordAction(
                actorUserId = actorUserId,
                actorName = actorName,
                actorRole = actorRole,
                action = "SUPPLIER_PAYMENT_RECORDED",
                targetType = "SUPPLIER",
                targetId = supplierId,
                details = "Recorded supplier payment amount=$amountMinor to ${supplier.name}"
            )
        }
    }

    override suspend fun closeDailyCashDrawer(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        businessDateIso: String,
        openingFloatMinor: Long,
        expectedCashMinor: Long,
        countedCashMinor: Long,
        notes: String?
    ): Long {
        requireAdmin(actorRole)
        if (openingFloatMinor < 0L || countedCashMinor < 0L) {
            throw ValidationException("Cash amounts cannot be negative.")
        }
        val now = System.currentTimeMillis()
        val variance = countedCashMinor - expectedCashMinor
        return database.withTransaction {
            val id = cashReconciliationDao.insert(
                CashReconciliationEntity(
                    businessDateIso = businessDateIso,
                    openingFloatMinor = openingFloatMinor,
                    expectedCashMinor = expectedCashMinor,
                    countedCashMinor = countedCashMinor,
                    varianceMinor = variance,
                    notes = notes?.trim()?.takeIf { it.isNotEmpty() },
                    closedByUserId = actorUserId,
                    closedAtEpochMs = now
                )
            )
            auditRepository.recordAction(
                actorUserId = actorUserId,
                actorName = actorName,
                actorRole = actorRole,
                action = "CASH_RECONCILIATION_CLOSED",
                targetType = "CASH_RECONCILIATION",
                targetId = id,
                details = "Closed EOD cash for $businessDateIso expected=$expectedCashMinor counted=$countedCashMinor variance=$variance"
            )
            id
        }
    }

    private fun requireAdmin(role: UserRole) {
        if (role != UserRole.ADMIN) {
            throw UnauthorizedActionException("Only an Admin can access accounting operations.")
        }
    }
}
