package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.LedgerEntryEntity
import com.example.data.local.entity.LedgerEntryType
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {

    @Query("SELECT * FROM ledger_entries ORDER BY created_at_epoch_ms DESC")
    fun observeAll(): Flow<List<LedgerEntryEntity>>

    @Query(
        """
        SELECT * FROM ledger_entries
        WHERE created_at_epoch_ms BETWEEN :startEpochMs AND :endEpochMs
        ORDER BY created_at_epoch_ms DESC
        """
    )
    fun observeByDateRange(startEpochMs: Long, endEpochMs: Long): Flow<List<LedgerEntryEntity>>

    @Query(
        """
        SELECT COALESCE(SUM(amount_minor), 0) FROM ledger_entries
        WHERE entry_type = :entryType
          AND created_at_epoch_ms BETWEEN :startEpochMs AND :endEpochMs
        """
    )
    fun observeSumByType(
        entryType: LedgerEntryType,
        startEpochMs: Long,
        endEpochMs: Long
    ): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: LedgerEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entries: List<LedgerEntryEntity>)
}
