package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.UserRole
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {

    @Query("SELECT COUNT(*) FROM users")
    suspend fun getUserCount(): Int

    @Query("SELECT COUNT(*) FROM users WHERE role = :role AND is_active = 1")
    suspend fun getActiveCountByRole(role: UserRole): Int

    @Query("SELECT * FROM users ORDER BY role ASC, display_name ASC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE is_active = 1 ORDER BY role ASC, display_name ASC")
    fun observeActiveUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): UserEntity?

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun getByUsername(username: String): UserEntity?

    @Query("SELECT * FROM users WHERE role = :role AND is_active = 1")
    suspend fun getActiveUsersByRole(role: UserRole): List<UserEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity): Long

    @Update
    suspend fun update(user: UserEntity)

    @Query(
        """
        UPDATE users
        SET failed_attempts = :failedAttempts,
            locked_until_epoch_ms = :lockedUntilEpochMs,
            updated_at_epoch_ms = :updatedAtEpochMs
        WHERE id = :userId
        """
    )
    suspend fun updateLockoutState(
        userId: Long,
        failedAttempts: Int,
        lockedUntilEpochMs: Long,
        updatedAtEpochMs: Long
    )

    @Query(
        """
        UPDATE users
        SET is_active = :isActive,
            updated_at_epoch_ms = :updatedAtEpochMs
        WHERE id = :userId
        """
    )
    suspend fun setActiveStatus(
        userId: Long,
        isActive: Boolean,
        updatedAtEpochMs: Long
    )
}
