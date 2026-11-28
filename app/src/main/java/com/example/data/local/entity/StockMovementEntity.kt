package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "stock_movements",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["product_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplier_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["product_id"]),
        Index(value = ["supplier_id"]),
        Index(value = ["created_at_epoch_ms"])
    ]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "product_id")
    val productId: Long,
    @ColumnInfo(name = "type")
    val type: StockMovementType,
    @ColumnInfo(name = "quantity_delta")
    val quantityDelta: Int,
    @ColumnInfo(name = "unit_cost_minor")
    val unitCostMinor: Long? = null,
    @ColumnInfo(name = "supplier_id")
    val supplierId: Long? = null,
    @ColumnInfo(name = "reason")
    val reason: String,
    @ColumnInfo(name = "actor_user_id")
    val actorUserId: Long,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long
)
