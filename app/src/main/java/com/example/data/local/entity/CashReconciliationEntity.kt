package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cash_reconciliations",
    indices = [
        Index(value = ["business_date_iso"]),
        Index(value = ["closed_at_epoch_ms"])
    ]
)
data class CashReconciliationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "business_date_iso")
    val businessDateIso: String,
    @ColumnInfo(name = "opening_float_minor")
    val openingFloatMinor: Long,
    @ColumnInfo(name = "expected_cash_minor")
    val expectedCashMinor: Long,
    @ColumnInfo(name = "counted_cash_minor")
    val countedCashMinor: Long,
    @ColumnInfo(name = "variance_minor")
    val varianceMinor: Long,
    @ColumnInfo(name = "notes")
    val notes: String? = null,
    @ColumnInfo(name = "closed_by_user_id")
    val closedByUserId: Long,
    @ColumnInfo(name = "closed_at_epoch_ms")
    val closedAtEpochMs: Long
)
