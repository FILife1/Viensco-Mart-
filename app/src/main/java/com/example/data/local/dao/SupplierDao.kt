package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.SupplierEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SupplierDao {

    @Query("SELECT * FROM suppliers ORDER BY name ASC")
    fun observeAll(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SupplierEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(supplier: SupplierEntity): Long

    @Update
    suspend fun update(supplier: SupplierEntity)

    @Query(
        """
        UPDATE suppliers
        SET balance_payable_minor = balance_payable_minor + :deltaMinor,
            updated_at_epoch_ms = :updatedAtEpochMs
        WHERE id = :supplierId
        """
    )
    suspend fun adjustPayableBalance(
        supplierId: Long,
        deltaMinor: Long,
        updatedAtEpochMs: Long
    )
}
