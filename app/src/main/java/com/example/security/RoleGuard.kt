package com.example.security

import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.UserRole
import com.example.data.repository.AuditRepository
import com.example.data.repository.AuthRepository
import com.example.domain.model.UnauthorizedActionException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoleGuard @Inject constructor(
    private val sessionManager: SessionManager,
    private val authRepository: AuthRepository,
    private val auditRepository: AuditRepository
) {
    fun requireAuthenticated(): UserEntity =
        sessionManager.currentUserOrNull()
            ?: throw UnauthorizedActionException("Session is locked. Please sign in with your PIN.")

    fun requireAdmin(): UserEntity {
        val user = requireAuthenticated()
        if (user.role != UserRole.ADMIN) {
            throw UnauthorizedActionException("Admin privileges are required for this action.")
        }
        return user
    }

    fun isCurrentUserAdmin(): Boolean =
        sessionManager.currentUserOrNull()?.role == UserRole.ADMIN

    suspend fun <T> executeAsAdminOrWithOverride(
        adminPinOverride: String? = null,
        biometricAdminApproved: Boolean = false,
        actionLabel: String,
        block: suspend (approvingAdmin: UserEntity) -> T
    ): T {
        val current = requireAuthenticated()
        if (current.role == UserRole.ADMIN) {
            return block(current)
        }

        val approvingAdmin: UserEntity = when {
            !adminPinOverride.isNullOrBlank() -> {
                authRepository.verifyAnyAdminPin(adminPinOverride)
                    ?: throw UnauthorizedActionException("Invalid Admin PIN.")
            }
            biometricAdminApproved -> {
                authRepository.getPrimaryActiveAdmin()
                    ?: throw UnauthorizedActionException("No active Admin account found.")
            }
            else -> {
                throw UnauthorizedActionException("Admin PIN approval is required for $actionLabel.")
            }
        }

        auditRepository.recordAction(
            actorUserId = approvingAdmin.id,
            actorName = approvingAdmin.displayName,
            actorRole = approvingAdmin.role,
            action = "ADMIN_OVERRIDE_APPROVED",
            targetType = "SECURITY",
            targetId = current.id,
            details = "Admin ${approvingAdmin.displayName} approved '$actionLabel' requested by ${current.displayName}"
        )
        return block(approvingAdmin)
    }
}
