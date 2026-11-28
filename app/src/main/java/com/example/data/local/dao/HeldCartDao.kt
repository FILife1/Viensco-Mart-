package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.HeldCartEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HeldCartDao {

    @Query("SELECT * FROM held_carts ORDER BY updated_at_epoch_ms DESC")
    fun observeAll(): Flow<List<HeldCartEntity>>

    @Query("SELECT * FROM held_carts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): HeldCartEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(heldCart: HeldCartEntity): Long

    @Query("DELETE FROM held_carts WHERE id = :id")
    suspend fun deleteById(id: Long)
}
