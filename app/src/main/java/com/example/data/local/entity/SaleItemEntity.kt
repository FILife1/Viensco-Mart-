package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sale_items",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["sale_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["product_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["sale_id"]),
        Index(value = ["product_id"])
    ]
)
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "sale_id")
    val saleId: Long,
    @ColumnInfo(name = "product_id")
    val productId: Long,
    @ColumnInfo(name = "product_name_snapshot")
    val productNameSnapshot: String,
    @ColumnInfo(name = "sku_snapshot")
    val skuSnapshot: String,
    @ColumnInfo(name = "unit_price_minor_snapshot")
    val unitPriceMinorSnapshot: Long,
    @ColumnInfo(name = "unit_cost_minor_snapshot")
    val unitCostMinorSnapshot: Long,
    @ColumnInfo(name = "quantity")
    val quantity: Int,
    @ColumnInfo(name = "item_discount_minor")
    val itemDiscountMinor: Long,
    @ColumnInfo(name = "line_total_minor")
    val lineTotalMinor: Long
)
