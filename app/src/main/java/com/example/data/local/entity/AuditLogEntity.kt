package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "audit_logs",
    indices = [
        Index(value = ["created_at_epoch_ms"]),
        Index(value = ["actor_user_id"]),
        Index(value = ["action"])
    ]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "actor_user_id")
    val actorUserId: Long,
    @ColumnInfo(name = "actor_name")
    val actorName: String,
    @ColumnInfo(name = "actor_role")
    val actorRole: UserRole,
    @ColumnInfo(name = "action")
    val action: String,
    @ColumnInfo(name = "target_type")
    val targetType: String,
    @ColumnInfo(name = "target_id")
    val targetId: Long? = null,
    @ColumnInfo(name = "details")
    val details: String,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long
)
