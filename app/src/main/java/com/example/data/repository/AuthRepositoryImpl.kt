package com.example.data.repository

import com.example.data.local.dao.UserDao
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.UserRole
import com.example.domain.model.UnauthorizedActionException
import com.example.domain.model.ValidationException
import com.example.security.PinHasher
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val userDao: UserDao,
    private val auditRepository: AuditRepository
) : AuthRepository {

    companion object {
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MS = 30_000L
    }

    override suspend fun hasAnyUser(): Boolean = userDao.getUserCount() > 0

    override fun observeAllUsers(): Flow<List<UserEntity>> = userDao.observeAllUsers()

    override fun observeActiveUsers(): Flow<List<UserEntity>> = userDao.observeActiveUsers()

    override suspend fun getUserById(userId: Long): UserEntity? = userDao.getById(userId)

    override suspend fun getPrimaryActiveAdmin(): UserEntity? =
        userDao.getActiveUsersByRole(UserRole.ADMIN).firstOrNull()

    override suspend fun createInitialAdmin(
        username: String,
        displayName: String,
        pin: String
    ): UserEntity {
        if (hasAnyUser()) {
            throw ValidationException("Initial Admin account has already been configured.")
        }
        validateUsernameAndDisplayName(username, displayName)
        validatePinFormat(pin)

        val now = System.currentTimeMillis()
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hashPin(pin, salt)
        val user = UserEntity(
            username = username.trim().lowercase(),
            displayName = displayName.trim(),
            role = UserRole.ADMIN,
            pinHash = hash,
            pinSalt = salt,
            isActive = true,
            failedAttempts = 0,
            lockedUntilEpochMs = 0L,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        val newId = userDao.insert(user)
        val saved = user.copy(id = newId)
        auditRepository.recordAction(
            actorUserId = newId,
            actorName = saved.displayName,
            actorRole = saved.role,
            action = "INITIAL_ADMIN_CREATED",
            targetType = "USER",
            targetId = newId,
            details = "Created initial Admin account (${saved.username})"
        )
        return saved
    }

    override suspend fun verifyPinForUser(userId: Long, pin: String): PinVerificationResult {
        val user = userDao.getById(userId)
        if (user == null || !user.isActive) {
            return PinVerificationResult.UserDisabledOrNotFound
        }

        val now = System.currentTimeMillis()
        if (user.lockedUntilEpochMs > now) {
            return PinVerificationResult.LockedOut(user.lockedUntilEpochMs)
        }

        val isMatch = PinHasher.verifyPin(pin, user.pinSalt, user.pinHash)

        return if (isMatch) {
            if (user.failedAttempts != 0 || user.lockedUntilEpochMs != 0L) {
                userDao.updateLockoutState(
                    userId = user.id,
                    failedAttempts = 0,
                    lockedUntilEpochMs = 0L,
                    updatedAtEpochMs = now
                )
            }
            auditRepository.recordAction(
                actorUserId = user.id,
                actorName = user.displayName,
                actorRole = user.role,
                action = "USER_LOGIN_SUCCESS",
                targetType = "USER",
                targetId = user.id,
                details = "Authenticated via PIN"
            )
            PinVerificationResult.Success(
                user.copy(failedAttempts = 0, lockedUntilEpochMs = 0L)
            )
        } else {
            val nextFailed = user.failedAttempts + 1
            if (nextFailed >= MAX_FAILED_ATTEMPTS) {
                val lockedUntil = now + LOCKOUT_DURATION_MS
                userDao.updateLockoutState(
                    userId = user.id,
                    failedAttempts = 0,
                    lockedUntilEpochMs = lockedUntil,
                    updatedAtEpochMs = now
                )
                auditRepository.recordAction(
                    actorUserId = user.id,
                    actorName = user.displayName,
                    actorRole = user.role,
                    action = "USER_LOCKED_OUT",
                    targetType = "USER",
                    targetId = user.id,
                    details = "Locked out for 30s after $MAX_FAILED_ATTEMPTS failed PIN attempts"
                )
                PinVerificationResult.LockedOut(lockedUntil)
            } else {
                userDao.updateLockoutState(
                    userId = user.id,
                    failedAttempts = nextFailed,
                    lockedUntilEpochMs = 0L,
                    updatedAtEpochMs = now
                )
                PinVerificationResult.InvalidPin(MAX_FAILED_ATTEMPTS - nextFailed)
            }
        }
    }

    override suspend fun verifyAnyAdminPin(pin: String): UserEntity? {
        val admins = userDao.getActiveUsersByRole(UserRole.ADMIN)
        val now = System.currentTimeMillis()
        for (admin in admins) {
            if (admin.lockedUntilEpochMs > now) continue
            if (PinHasher.verifyPin(pin, admin.pinSalt, admin.pinHash)) {
                if (admin.failedAttempts != 0 || admin.lockedUntilEpochMs != 0L) {
                    userDao.updateLockoutState(admin.id, 0, 0L, now)
                }
                return admin
            }
        }
        return null
    }

    override suspend fun createSalesRep(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        username: String,
        displayName: String,
        pin: String
    ): UserEntity {
        requireAdmin(actorRole)
        validateUsernameAndDisplayName(username, displayName)
        validatePinFormat(pin)

        val normalizedUsername = username.trim().lowercase()
        if (userDao.getByUsername(normalizedUsername) != null) {
            throw ValidationException("Username '$normalizedUsername' already exists.")
        }

        val now = System.currentTimeMillis()
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hashPin(pin, salt)
        val rep = UserEntity(
            username = normalizedUsername,
            displayName = displayName.trim(),
            role = UserRole.SALES_REP,
            pinHash = hash,
            pinSalt = salt,
            isActive = true,
            failedAttempts = 0,
            lockedUntilEpochMs = 0L,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        val repId = userDao.insert(rep)
        val saved = rep.copy(id = repId)
        auditRepository.recordAction(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            action = "STAFF_CREATED",
            targetType = "USER",
            targetId = repId,
            details = "Added Sales Rep ${saved.displayName} (${saved.username})"
        )
        return saved
    }

    override suspend fun setUserActive(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        targetUserId: Long,
        isActive: Boolean
    ) {
        requireAdmin(actorRole)
        val target = userDao.getById(targetUserId)
            ?: throw ValidationException("Staff account not found.")
        if (target.id == actorUserId && !isActive) {
            throw ValidationException("You cannot disable your own active Admin account.")
        }
        if (target.role == UserRole.ADMIN && !isActive && userDao.getActiveCountByRole(UserRole.ADMIN) <= 1) {
            throw ValidationException("At least one active Admin account must remain.")
        }

        val now = System.currentTimeMillis()
        userDao.setActiveStatus(targetUserId, isActive, now)
        auditRepository.recordAction(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            action = if (isActive) "STAFF_ENABLED" else "STAFF_DISABLED",
            targetType = "USER",
            targetId = targetUserId,
            details = "${if (isActive) "Enabled" else "Disabled"} user ${target.displayName} (${target.username})"
        )
    }

    override suspend fun resetUserPin(
        actorUserId: Long,
        actorName: String,
        actorRole: UserRole,
        targetUserId: Long,
        newPin: String
    ) {
        requireAdmin(actorRole)
        validatePinFormat(newPin)
        val target = userDao.getById(targetUserId)
            ?: throw ValidationException("Staff account not found.")

        val now = System.currentTimeMillis()
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hashPin(newPin, salt)
        userDao.update(
            target.copy(
                pinHash = hash,
                pinSalt = salt,
                failedAttempts = 0,
                lockedUntilEpochMs = 0L,
                updatedAtEpochMs = now
            )
        )
        auditRepository.recordAction(
            actorUserId = actorUserId,
            actorName = actorName,
            actorRole = actorRole,
            action = "STAFF_PIN_RESET",
            targetType = "USER",
            targetId = targetUserId,
            details = "Reset PIN for ${target.displayName} (${target.username})"
        )
    }

    private fun requireAdmin(role: UserRole) {
        if (role != UserRole.ADMIN) {
            throw UnauthorizedActionException("Only an Admin can manage staff accounts.")
        }
    }

    private fun validateUsernameAndDisplayName(username: String, displayName: String) {
        if (username.trim().length < 2) {
            throw ValidationException("Username must be at least 2 characters.")
        }
        if (displayName.trim().length < 2) {
            throw ValidationException("Display name must be at least 2 characters.")
        }
    }

    private fun validatePinFormat(pin: String) {
        if (!PinHasher.isValidPinFormat(pin)) {
            throw ValidationException("PIN must be at least ${PinHasher.MIN_PIN_LENGTH} digits.")
        }
    }
}
