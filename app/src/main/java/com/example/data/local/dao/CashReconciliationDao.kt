package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.CashReconciliationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CashReconciliationDao {

    @Query("SELECT * FROM cash_reconciliations ORDER BY closed_at_epoch_ms DESC")
    fun observeAll(): Flow<List<CashReconciliationEntity>>

    @Query("SELECT * FROM cash_reconciliations WHERE business_date_iso = :dateIso ORDER BY closed_at_epoch_ms DESC LIMIT 1")
    suspend fun getLatestForDate(dateIso: String): CashReconciliationEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(reconciliation: CashReconciliationEntity): Long
}
