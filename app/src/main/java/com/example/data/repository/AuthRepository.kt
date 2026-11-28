package com.example.data.repository

import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.UserRole
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    suspend fun hasAnyUser(): Boolean
    fun observeAllUsers(): Flow<List<UserEntity>>
    fun observeActiveUsers(): Flow<List<UserEntity>>
    suspend fun getUserById(userId: Long): UserEntity?
    suspend fun getPrimaryActiveAdmin(): UserEntity?
    suspend fun createInitialAdmin(username: String, displayName: String, pin: String): UserEntity
    suspend fun verifyPinForUser(userId: Long, pin: String): PinVerificationResult
    suspend fun verifyAnyAdminPin(pin: String): UserEntity?
    suspend fun createSalesRep(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        username: String,
        displayName: String,
        pin: String
    ): UserEntity
    suspend fun setUserActive(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        targetUserId: Long,
        isActive: Boolean
    )
    suspend fun resetUserPin(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        targetUserId: Long,
        newPin: String
    )
}

sealed class PinVerificationResult {
    data class Success(val user: UserEntity) : PinVerificationResult()
    data class InvalidPin(val remainingAttempts: Int) : PinVerificationResult()
    data class LockedOut(val lockedUntilEpochMs: Long) : PinVerificationResult()
    data object UserDisabledOrNotFound : PinVerificationResult()
}
