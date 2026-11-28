package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.data.local.converter.RoomConverters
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
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CashReconciliationEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.HeldCartEntity
import com.example.data.local.entity.LedgerEntryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.RestockOrderEntity
import com.example.data.local.entity.SaleEntity
import com.example.data.local.entity.SaleItemEntity
import com.example.data.local.entity.StockMovementEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.local.entity.UserEntity

@Database(
    entities = [
        UserEntity::class,
        ProductEntity::class,
        SupplierEntity::class,
        CustomerEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        HeldCartEntity::class,
        StockMovementEntity::class,
        LedgerEntryEntity::class,
        CashReconciliationEntity::class,
        AuditLogEntity::class,
        RestockOrderEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(RoomConverters::class)
abstract class VienscoDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun productDao(): ProductDao
    abstract fun supplierDao(): SupplierDao
    abstract fun customerDao(): CustomerDao
    abstract fun saleDao(): SaleDao
    abstract fun heldCartDao(): HeldCartDao
    abstract fun stockMovementDao(): StockMovementDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun cashReconciliationDao(): CashReconciliationDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun restockOrderDao(): RestockOrderDao

    companion object {
        const val DATABASE_NAME = "viensco_mart.db"
    }
}
