package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.AuditLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AuditLogDao {

    @Query("SELECT * FROM audit_logs ORDER BY created_at_epoch_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<AuditLogEntity>>

    @Query(
        """
        SELECT * FROM audit_logs
        WHERE created_at_epoch_ms BETWEEN :startEpochMs AND :endEpochMs
        ORDER BY created_at_epoch_ms ASC
        """
    )
    fun observeByDateRange(startEpochMs: Long, endEpochMs: Long): Flow<List<AuditLogEntity>>

    @Query(
        """
        SELECT * FROM audit_logs
        WHERE created_at_epoch_ms BETWEEN :startEpochMs AND :endEpochMs
        ORDER BY created_at_epoch_ms ASC
        """
    )
    suspend fun getByDateRange(startEpochMs: Long, endEpochMs: Long): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entry: AuditLogEntity): Long
}
