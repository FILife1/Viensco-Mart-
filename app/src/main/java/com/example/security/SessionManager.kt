package com.example.security

import com.example.data.local.entity.UserEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.SettingsRepository
import com.example.service.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

sealed class SessionState {
    data object Loading : SessionState()
    data object NeedsInitialAdmin : SessionState()
    data object Locked : SessionState()
    data class Unlocked(
        val user: UserEntity,
        val lastActivityEpochMs: Long
    ) : SessionState()
}

@Singleton
class SessionManager @Inject constructor(
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    @ApplicationScope private val applicationScope: CoroutineScope
) {
    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Loading)
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    private var idleWatchdogJob: Job? = null

    suspend fun initialize() {
        val hasUsers = authRepository.hasAnyUser()
        _sessionState.value = if (hasUsers) {
            SessionState.Locked
        } else {
            SessionState.NeedsInitialAdmin
        }
    }

    fun unlockWithUser(user: UserEntity) {
        val now = System.currentTimeMillis()
        _sessionState.value = SessionState.Unlocked(
            user = user,
            lastActivityEpochMs = now
        )
        startIdleWatchdog()
    }

    fun recordUserActivity() {
        val current = _sessionState.value
        if (current is SessionState.Unlocked) {
            _sessionState.value = current.copy(lastActivityEpochMs = System.currentTimeMillis())
        }
    }

    fun lockSession() {
        idleWatchdogJob?.cancel()
        idleWatchdogJob = null
        if (_sessionState.value !is SessionState.NeedsInitialAdmin) {
            _sessionState.value = SessionState.Locked
        }
    }

    suspend fun refreshUserIfUnlocked() {
        val current = _sessionState.value
        if (current is SessionState.Unlocked) {
            val fresh = authRepository.getUserById(current.user.id)
            if (fresh == null || !fresh.isActive) {
                lockSession()
            } else {
                _sessionState.value = current.copy(user = fresh)
            }
        }
    }

    fun currentUserOrNull(): UserEntity? =
        (_sessionState.value as? SessionState.Unlocked)?.user

    private fun startIdleWatchdog() {
        idleWatchdogJob?.cancel()
        idleWatchdogJob = applicationScope.launch {
            while (true) {
                delay(15_000L)
                val current = _sessionState.value
                if (current !is SessionState.Unlocked) break

                val autoLockMinutes = settingsRepository.settings.first().autoLockMinutes
                val timeoutMs = autoLockMinutes.coerceAtLeast(1) * 60_000L
                val elapsed = System.currentTimeMillis() - current.lastActivityEpochMs
                if (elapsed >= timeoutMs) {
                    _sessionState.value = SessionState.Locked
                    break
                }
            }
        }
    }
}
