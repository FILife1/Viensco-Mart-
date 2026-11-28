package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ledger_entries",
    indices = [
        Index(value = ["entry_type"]),
        Index(value = ["created_at_epoch_ms"]),
        Index(value = ["party_id"]),
        Index(value = ["reference_type", "reference_id"])
    ]
)
data class LedgerEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "entry_type")
    val entryType: LedgerEntryType,
    @ColumnInfo(name = "amount_minor")
    val amountMinor: Long,
    @ColumnInfo(name = "direction")
    val direction: LedgerDirection,
    @ColumnInfo(name = "reference_type")
    val referenceType: String,
    @ColumnInfo(name = "reference_id")
    val referenceId: Long? = null,
    @ColumnInfo(name = "party_id")
    val partyId: Long? = null,
    @ColumnInfo(name = "description")
    val description: String,
    @ColumnInfo(name = "actor_user_id")
    val actorUserId: Long,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long
)
