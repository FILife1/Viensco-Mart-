package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.CustomerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {

    @Query("SELECT * FROM customers ORDER BY name ASC")
    fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(customer: CustomerEntity): Long

    @Update
    suspend fun update(customer: CustomerEntity)

    @Query(
        """
        UPDATE customers
        SET credit_balance_minor = credit_balance_minor + :deltaMinor,
            updated_at_epoch_ms = :updatedAtEpochMs
        WHERE id = :customerId
        """
    )
    suspend fun adjustCreditBalance(
        customerId: Long,
        deltaMinor: Long,
        updatedAtEpochMs: Long
    )
}
