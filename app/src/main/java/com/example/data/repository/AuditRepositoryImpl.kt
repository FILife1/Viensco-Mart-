package com.example.data.repository

import com.example.data.local.dao.AuditLogDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.UserRole
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuditRepositoryImpl @Inject constructor(
    private val auditLogDao: AuditLogDao
) : AuditRepository {

    override fun observeRecentLogs(limit: Int): Flow<List<AuditLogEntity>> =
        auditLogDao.observeRecent(limit)

    override fun observeLogsByDateRange(
        startEpochMs: Long,
        endEpochMs: Long
    ): Flow<List<AuditLogEntity>> =
        auditLogDao.observeByDateRange(startEpochMs, endEpochMs)

    override suspend fun getLogsByDateRange(
        startEpochMs: Long,
        endEpochMs: Long
    ): List<AuditLogEntity> =
        auditLogDao.getByDateRange(startEpochMs, endEpochMs)

    override suspend fun recordAction(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        action: String,
        targetType: String,
        targetId: Long?,
        details: String
    ) {
        auditLogDao.insert(
            AuditLogEntity(
                actorUserId = actorUserId,
                actorName = actorName,
                actorRole = actorRole,
                action = action,
                targetType = targetType,
                targetId = targetId,
                details = details,
                createdAtEpochMs = System.currentTimeMillis()
            )
        )
    }
}
