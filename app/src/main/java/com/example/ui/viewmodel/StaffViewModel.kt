package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.UserEntity
import com.example.data.repository.AuthRepository
import com.example.security.RoleGuard
import com.example.security.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StaffUiState(
    val staffList: List<UserEntity> = emptyList(),
    val currentUserId: Long? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class StaffViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionManager: SessionManager,
    private val roleGuard: RoleGuard
) : ViewModel() {

    private val isBusy = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<StaffUiState> = combine(
        authRepository.observeAllUsers(),
        isBusy,
        statusMessage,
        errorMessage
    ) { users, busy, status, err ->
        StaffUiState(
            staffList = users,
            currentUserId = sessionManager.currentUserOrNull()?.id,
            isBusy = busy,
            statusMessage = status,
            errorMessage = err
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StaffUiState()
    )

    fun addSalesRep(username: String, displayName: String, pin: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                authRepository.createSalesRep(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    username = username,
                    displayName = displayName,
                    pin = pin
                )
                statusMessage.value = "Sales Rep '$displayName' added."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to add Sales Rep."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun setUserActive(targetUserId: Long, isActive: Boolean) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                authRepository.setUserActive(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    targetUserId = targetUserId,
                    isActive = isActive
                )
                statusMessage.value = if (isActive) "Account enabled." else "Account disabled."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to update account status."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun resetUserPin(targetUserId: Long, newPin: String) {
        sessionManager.recordUserActivity()
        viewModelScope.launch {
            isBusy.value = true
            try {
                val admin = roleGuard.requireAdmin()
                authRepository.resetUserPin(
                    actorUserId = admin.id,
                    actorName = admin.displayName,
                    actorRole = admin.role,
                    targetUserId = targetUserId,
                    newPin = newPin
                )
                statusMessage.value = "PIN reset successfully."
            } catch (e: Exception) {
                errorMessage.value = e.message ?: "Failed to reset PIN."
            } finally {
                isBusy.value = false
            }
        }
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }
}
