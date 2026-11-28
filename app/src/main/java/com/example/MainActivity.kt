package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.BiometricAuthHelper
import com.example.security.SessionState
import com.example.service.LowStockAlertService
import com.example.ui.navigation.VienscoNavHost
import com.example.ui.screen.OnboardingAdminScreen
import com.example.ui.screen.PinLockScreen
import com.example.ui.theme.VienscoMartTheme
import com.example.ui.viewmodel.AuthViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var biometricAuthHelper: BiometricAuthHelper

    private val highlightedRestockProductId = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractRestockHighlight(intent)

        setContent {
            VienscoMartTheme {
                val authViewModel: AuthViewModel = hiltViewModel()
                val sessionState by authViewModel.sessionState.collectAsStateWithLifecycle()
                val authUiState by authViewModel.uiState.collectAsStateWithLifecycle()
                val activeUsers by authViewModel.activeUsers.collectAsStateWithLifecycle()

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial)
                                    authViewModel.onUserInteraction()
                                }
                            }
                        }
                ) {
                    when (val session = sessionState) {
                        SessionState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }

                        SessionState.NeedsInitialAdmin -> {
                            OnboardingAdminScreen(
                                uiState = authUiState,
                                onCreateAdmin = authViewModel::createInitialAdmin
                            )
                        }

                        SessionState.Locked -> {
                            PinLockScreen(
                                uiState = authUiState,
                                activeUsers = activeUsers,
                                biometricAuthHelper = biometricAuthHelper,
                                onSelectUser = authViewModel::selectUser,
                                onDigit = authViewModel::appendPinDigit,
                                onBackspace = authViewModel::backspacePin,
                                onClear = authViewModel::clearPin,
                                onSubmitPin = authViewModel::submitLoginPin,
                                onBiometricUnlockSuccess = authViewModel::unlockSelectedUserWithBiometric
                            )
                        }

                        is SessionState.Unlocked -> {
                            VienscoNavHost(
                                currentUser = session.user,
                                activeUsers = activeUsers,
                                biometricAuthHelper = biometricAuthHelper,
                                highlightedRestockProductId = highlightedRestockProductId.value,
                                onSwitchToSalesRep = authViewModel::switchToSalesRep,
                                onSwitchToAdminWithPin = { pin -> authViewModel.switchToAdminWithPin(pin) },
                                onSwitchToAdminWithBiometric = { authViewModel.switchToAdminWithBiometric() },
                                onLockSession = authViewModel::lockNow,
                                onUserInteraction = authViewModel::onUserInteraction
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractRestockHighlight(intent)
    }

    private fun extractRestockHighlight(intent: Intent?) {
        val productId = intent?.getLongExtra(
            LowStockAlertService.EXTRA_NAVIGATE_RESTOCK_PRODUCT_ID,
            -1L
        ) ?: -1L
        if (productId > 0L) {
            highlightedRestockProductId.value = productId
        }
    }
}
