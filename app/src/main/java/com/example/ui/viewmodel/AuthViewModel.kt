package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.UserRole
import com.example.data.repository.AuditRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.PinVerificationResult
import com.example.security.BiometricAuthHelper
import com.example.security.PinHasher
import com.example.security.RoleGuard
import com.example.security.SessionManager
import com.example.security.SessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val selectedUserId: Long? = null,
    val pinInput: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val lockoutRemainingSeconds: Int = 0,
    val isBiometricAvailable: Boolean = false
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val auditRepository: AuditRepository,
    private val sessionManager: SessionManager,
    private val roleGuard: RoleGuard,
    biometricAuthHelper: BiometricAuthHelper
) : ViewModel() {

    val sessionState: StateFlow<SessionState> = sessionManager.sessionState

    val activeUsers: StateFlow<List<UserEntity>> = authRepository.observeActiveUsers()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private val _uiState = MutableStateFlow(
        AuthUiState(isBiometricAvailable = biometricAuthHelper.isBiometricAvailable())
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var lockoutTimerJob: Job? = null

    init {
        viewModelScope.launch {
            sessionManager.initialize()
        }
    }

    fun selectUser(userId: Long) {
        _uiState.update {
            it.copy(
                selectedUserId = userId,
                pinInput = "",
                errorMessage = null
            )
        }
        viewModelScope.launch {
            val user = authRepository.getUserById(userId)
            val now = System.currentTimeMillis()
            if (user != null && user.lockedUntilEpochMs > now) {
                startLockoutCountdown(user.lockedUntilEpochMs)
            } else {
                stopLockoutCountdown()
            }
        }
    }

    fun appendPinDigit(digit: Char) {
        if (!digit.isDigit()) return
        if (_uiState.value.lockoutRemainingSeconds > 0) return
        _uiState.update {
            if (it.pinInput.length >= 12) it else it.copy(pinInput = it.pinInput + digit, errorMessage = null)
        }
    }

    fun backspacePin() {
        _uiState.update {
            it.copy(pinInput = it.pinInput.dropLast(1), errorMessage = null)
        }
    }

    fun clearPin() {
        _uiState.update { it.copy(pinInput = "", errorMessage = null) }
    }

    fun submitLoginPin() {
        val state = _uiState.value
        if (state.lockoutRemainingSeconds > 0) return
        val userId = state.selectedUserId ?: activeUsers.value.firstOrNull()?.id
        if (userId == null) {
            _uiState.update { it.copy(errorMessage = "Please select a staff account.") }
            return
        }
        if (state.pinInput.length < PinHasher.MIN_PIN_LENGTH) {
            _uiState.update {
                it.copy(errorMessage = "Enter at least ${PinHasher.MIN_PIN_LENGTH} digits.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            when (val result = authRepository.verifyPinForUser(userId, state.pinInput)) {
                is PinVerificationResult.Success -> {
                    stopLockoutCountdown()
                    _uiState.update { it.copy(isSubmitting = false, pinInput = "", errorMessage = null) }
                    sessionManager.unlockWithUser(result.user)
                }
                is PinVerificationResult.InvalidPin -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            pinInput = "",
                            errorMessage = "Incorrect PIN. ${result.remainingAttempts} attempt(s) remaining."
                        )
                    }
                }
                is PinVerificationResult.LockedOut -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            pinInput = "",
                            errorMessage = "Too many failed attempts. Locked for 30 seconds."
                        )
                    }
                    startLockoutCountdown(result.lockedUntilEpochMs)
                }
                PinVerificationResult.UserDisabledOrNotFound -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            pinInput = "",
                            errorMessage = "Account is disabled or unavailable."
                        )
                    }
                }
            }
        }
    }

    fun createInitialAdmin(
        username: String,
        displayName: String,
        pin: String,
        confirmPin: String
    ) {
        if (pin != confirmPin) {
            _uiState.update { it.copy(errorMessage = "PIN and confirmation PIN do not match.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            try {
                val admin = authRepository.createInitialAdmin(username, displayName, pin)
                _uiState.update { it.copy(isSubmitting = false, errorMessage = null) }
                sessionManager.unlockWithUser(admin)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = e.message ?: "Failed to create Admin.")
                }
            }
        }
    }

    fun unlockSelectedUserWithBiometric() {
        val selectedId = _uiState.value.selectedUserId
        viewModelScope.launch {
            val target = if (selectedId != null) {
                authRepository.getUserById(selectedId)
            } else {
                authRepository.getPrimaryActiveAdmin()
            }
            if (target != null && target.isActive && target.role == UserRole.ADMIN) {
                sessionManager.unlockWithUser(target)
            } else {
                _uiState.update {
                    it.copy(errorMessage = "Biometric unlock is available for active Admin accounts only.")
                }
            }
        }
    }

    fun onUserInteraction() {
        sessionManager.recordUserActivity()
    }

    fun switchToSalesRep(repUserId: Long) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            try {
                val admin = roleGuard.requireAdmin()
                val rep = authRepository.getUserById(repUserId)
                if (rep != null && rep.isActive && rep.role == UserRole.SALES_REP) {
                    auditRepository.recordAction(
                        actorUserId = admin.id,
                        actorName = admin.displayName,
                        actorRole = admin.role,
                        action = "SWITCHED_TO_SALES_MODE",
                        targetType = "USER",
                        targetId = rep.id,
                        details = "Switched register from Admin to Sales Rep ${rep.displayName}"
                    )
                    sessionManager.unlockWithUser(rep)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Unable to switch mode.") }
            }
        }
    }

    fun switchToAdminWithPin(pin: String, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val currentUser = sessionManager.currentUserOrNull()
                val admin = roleGuard.executeAsAdminOrWithOverride(
                    adminPinOverride = pin,
                    biometricAdminApproved = false,
                    actionLabel = "Switch to Admin Mode"
                ) { verifiedAdmin -> verifiedAdmin }
                auditRepository.recordAction(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    action = "SWITCHED_TO_ADMIN_MODE",
                    targetType = "USER",
                    targetId = currentUser?.id,
                    details = "Elevated register to Admin mode (${admin.displayName})"
                )
                sessionManager.unlockWithUser(admin)
            } catch (e: Exception) {
                val msg = e.message ?: "Invalid Admin PIN."
                _uiState.update { it.copy(errorMessage = msg) }
                onError(msg)
            }
        }
    }

    fun switchToAdminWithBiometric(onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val admin = roleGuard.executeAsAdminOrWithOverride(
                    adminPinOverride = null,
                    biometricAdminApproved = true,
                    actionLabel = "Switch to Admin Mode"
                ) { verifiedAdmin -> verifiedAdmin }
                sessionManager.unlockWithUser(admin)
            } catch (e: Exception) {
                val msg = e.message ?: "Biometric admin switch failed."
                _uiState.update { it.copy(errorMessage = msg) }
                onError(msg)
            }
        }
    }

    fun lockNow() {
        _uiState.update { it.copy(pinInput = "", errorMessage = null) }
        sessionManager.lockSession()
    }

    private fun startLockoutCountdown(lockedUntilEpochMs: Long) {
        lockoutTimerJob?.cancel()
        lockoutTimerJob = viewModelScope.launch {
            while (true) {
                val remainingMs = lockedUntilEpochMs - System.currentTimeMillis()
                if (remainingMs <= 0L) {
                    _uiState.update { it.copy(lockoutRemainingSeconds = 0, errorMessage = null) }
                    break
                }
                val seconds = ((remainingMs + 999L) / 1_000L).toInt()
                _uiState.update { it.copy(lockoutRemainingSeconds = seconds) }
                delay(500L)
            }
        }
    }

    private fun stopLockoutCountdown() {
        lockoutTimerJob?.cancel()
        lockoutTimerJob = null
        _uiState.update { it.copy(lockoutRemainingSeconds = 0) }
    }
}
