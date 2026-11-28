package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["sku"]),
        Index(value = ["barcode"]),
        Index(value = ["category"]),
        Index(value = ["is_deleted"])
    ]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "sku")
    val sku: String,
    @ColumnInfo(name = "barcode")
    val barcode: String? = null,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "price_minor")
    val priceMinor: Long,
    @ColumnInfo(name = "cost_minor")
    val costMinor: Long,
    @ColumnInfo(name = "stock_qty")
    val stockQty: Int,
    @ColumnInfo(name = "low_stock_threshold")
    val lowStockThreshold: Int,
    @ColumnInfo(name = "photo_path")
    val photoPath: String? = null,
    @ColumnInfo(name = "is_deleted")
    val isDeleted: Boolean = false,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long
)
