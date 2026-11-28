package com.example.data.repository

import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.UserRole
import kotlinx.coroutines.flow.Flow

interface AuditRepository {
    fun observeRecentLogs(limit: Int = 200): Flow<List<AuditLogEntity>>
    fun observeLogsByDateRange(startEpochMs: Long, endEpochMs: Long): Flow<List<AuditLogEntity>>
    suspend fun getLogsByDateRange(startEpochMs: Long, endEpochMs: Long): List<AuditLogEntity>
    suspend fun recordAction(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        action: String,
        targetType: String,
        targetId: Long? = null,
        details: String
    )
}
