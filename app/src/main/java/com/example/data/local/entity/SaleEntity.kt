package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sales",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["cashier_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customer_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["receipt_number"], unique = true),
        Index(value = ["cashier_id"]),
        Index(value = ["customer_id"]),
        Index(value = ["created_at_epoch_ms"]),
        Index(value = ["status"])
    ]
)
data class SaleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "receipt_number")
    val receiptNumber: String,
    @ColumnInfo(name = "cashier_id")
    val cashierId: Long,
    @ColumnInfo(name = "cashier_name")
    val cashierName: String,
    @ColumnInfo(name = "customer_id")
    val customerId: Long? = null,
    @ColumnInfo(name = "subtotal_minor")
    val subtotalMinor: Long,
    @ColumnInfo(name = "item_discount_total_minor")
    val itemDiscountTotalMinor: Long,
    @ColumnInfo(name = "cart_discount_minor")
    val cartDiscountMinor: Long,
    @ColumnInfo(name = "tax_minor")
    val taxMinor: Long,
    @ColumnInfo(name = "total_minor")
    val totalMinor: Long,
    @ColumnInfo(name = "paid_minor")
    val paidMinor: Long,
    @ColumnInfo(name = "change_minor")
    val changeMinor: Long,
    @ColumnInfo(name = "payment_method")
    val paymentMethod: PaymentMethod,
    @ColumnInfo(name = "status")
    val status: SaleStatus = SaleStatus.COMPLETED,
    @ColumnInfo(name = "void_or_refund_reason")
    val voidOrRefundReason: String? = null,
    @ColumnInfo(name = "approved_by_admin_id")
    val approvedByAdminId: Long? = null,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long
)
