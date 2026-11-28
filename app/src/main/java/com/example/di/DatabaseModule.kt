package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.data.local.VienscoDatabase
import com.example.data.local.dao.AuditLogDao
import com.example.data.local.dao.CashReconciliationDao
import com.example.data.local.dao.CustomerDao
import com.example.data.local.dao.HeldCartDao
import com.example.data.local.dao.LedgerDao
import com.example.data.local.dao.ProductDao
import com.example.data.local.dao.RestockOrderDao
import com.example.data.local.dao.SaleDao
import com.example.data.local.dao.StockMovementDao
import com.example.data.local.dao.SupplierDao
import com.example.data.local.dao.UserDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideVienscoDatabase(
        @ApplicationContext context: Context
    ): VienscoDatabase =
        Room.databaseBuilder(
            context,
            VienscoDatabase::class.java,
            VienscoDatabase.DATABASE_NAME
        )
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.TRUNCATE)
            .build()

    @Provides
    fun provideUserDao(db: VienscoDatabase): UserDao = db.userDao()

    @Provides
    fun provideProductDao(db: VienscoDatabase): ProductDao = db.productDao()

    @Provides
    fun provideSupplierDao(db: VienscoDatabase): SupplierDao = db.supplierDao()

    @Provides
    fun provideCustomerDao(db: VienscoDatabase): CustomerDao = db.customerDao()

    @Provides
    fun provideSaleDao(db: VienscoDatabase): SaleDao = db.saleDao()

    @Provides
    fun provideHeldCartDao(db: VienscoDatabase): HeldCartDao = db.heldCartDao()

    @Provides
    fun provideStockMovementDao(db: VienscoDatabase): StockMovementDao = db.stockMovementDao()

    @Provides
    fun provideLedgerDao(db: VienscoDatabase): LedgerDao = db.ledgerDao()

    @Provides
    fun provideCashReconciliationDao(db: VienscoDatabase): CashReconciliationDao =
        db.cashReconciliationDao()

    @Provides
    fun provideAuditLogDao(db: VienscoDatabase): AuditLogDao = db.auditLogDao()

    @Provides
    fun provideRestockOrderDao(db: VienscoDatabase): RestockOrderDao = db.restockOrderDao()
}
