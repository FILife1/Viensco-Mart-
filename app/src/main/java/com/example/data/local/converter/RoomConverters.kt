package com.example.data.local.converter

import androidx.room.TypeConverter
import com.example.data.local.entity.LedgerDirection
import com.example.data.local.entity.LedgerEntryType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.RestockOrderStatus
import com.example.data.local.entity.SaleStatus
import com.example.data.local.entity.StockMovementType
import com.example.data.local.entity.UserRole

class RoomConverters {

    @TypeConverter
    fun fromUserRole(value: UserRole): String = value.name

    @TypeConverter
    fun toUserRole(value: String): UserRole = UserRole.valueOf(value)

    @TypeConverter
    fun fromPaymentMethod(value: PaymentMethod): String = value.name

    @TypeConverter
    fun toPaymentMethod(value: String): PaymentMethod = PaymentMethod.valueOf(value)

    @TypeConverter
    fun fromSaleStatus(value: SaleStatus): String = value.name

    @TypeConverter
    fun toSaleStatus(value: String): SaleStatus = SaleStatus.valueOf(value)

    @TypeConverter
    fun fromStockMovementType(value: StockMovementType): String = value.name

    @TypeConverter
    fun toStockMovementType(value: String): StockMovementType = StockMovementType.valueOf(value)

    @TypeConverter
    fun fromLedgerEntryType(value: LedgerEntryType): String = value.name

    @TypeConverter
    fun toLedgerEntryType(value: String): LedgerEntryType = LedgerEntryType.valueOf(value)

    @TypeConverter
    fun fromLedgerDirection(value: LedgerDirection): String = value.name

    @TypeConverter
    fun toLedgerDirection(value: String): LedgerDirection = LedgerDirection.valueOf(value)

    @TypeConverter
    fun fromRestockOrderStatus(value: RestockOrderStatus): String = value.name

    @TypeConverter
    fun toRestockOrderStatus(value: String): RestockOrderStatus = RestockOrderStatus.valueOf(value)
}
