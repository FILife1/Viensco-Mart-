package com.example.ui.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.LockClock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.UserRole
import com.example.security.BiometricAuthHelper
import com.example.security.PinHasher
import com.example.ui.components.NumericPinPad
import com.example.ui.components.PinDotsIndicator
import com.example.ui.components.StatusFeedbackBanner
import com.example.ui.viewmodel.AuthUiState

@Composable
fun PinLockScreen(
    uiState: AuthUiState,
    activeUsers: List<UserEntity>,
    biometricAuthHelper: BiometricAuthHelper,
    onSelectUser: (Long) -> Unit,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSubmitPin: () -> Unit,
    onBiometricUnlockSuccess: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val selectedUser = activeUsers.find { it.id == uiState.selectedUserId } ?: activeUsers.firstOrNull()

    LaunchedEffect(activeUsers, uiState.selectedUserId) {
        if (uiState.selectedUserId == null && activeUsers.isNotEmpty()) {
            onSelectUser(activeUsers.first().id)
        }
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(R.drawable.viensco_mart_v_logo_1795834363573),
                        contentDescription = stringResource(R.string.cd_app_logo),
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )

                    Text(
                        text = stringResource(R.string.pin_lock_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = stringResource(R.string.pin_lock_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (activeUsers.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            activeUsers.forEach { user ->
                                FilterChip(
                                    selected = selectedUser?.id == user.id,
                                    onClick = { onSelectUser(user.id) },
                                    label = {
                                        Text("${user.displayName} (${if (user.role == UserRole.ADMIN) "Admin" else "Rep"})")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("lock_user_chip_${user.id}")
                                )
                            }
                        }
                    }

                    if (uiState.lockoutRemainingSeconds > 0) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LockClock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = stringResource(
                                        R.string.pin_lockout_banner,
                                        uiState.lockoutRemainingSeconds
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    } else {
                        StatusFeedbackBanner(
                            statusMessage = null,
                            errorMessage = uiState.errorMessage,
                            onDismiss = onClear
                        )
                    }

                    PinDotsIndicator(
                        pinLength = uiState.pinInput.length,
                        minLength = PinHasher.MIN_PIN_LENGTH,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )

                    NumericPinPad(
                        enabled = !uiState.isSubmitting && uiState.lockoutRemainingSeconds == 0,
                        onDigit = onDigit,
                        onClear = onClear,
                        onBackspace = onBackspace
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (uiState.isBiometricAvailable &&
                            activity != null &&
                            selectedUser?.role == UserRole.ADMIN
                        ) {
                            OutlinedButton(
                                onClick = {
                                    biometricAuthHelper.authenticate(
                                        activity = activity,
                                        title = context.getString(R.string.pin_lock_title),
                                        subtitle = selectedUser.displayName,
                                        negativeButtonText = context.getString(R.string.action_cancel),
                                        onSuccess = onBiometricUnlockSuccess,
                                        onError = {}
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("lock_biometric_button")
                            ) {
                                Icon(Icons.Outlined.Fingerprint, contentDescription = null)
                                Text("  ${stringResource(R.string.action_biometric_unlock)}")
                            }
                        }

                        Button(
                            onClick = onSubmitPin,
                            enabled = !uiState.isSubmitting &&
                                uiState.lockoutRemainingSeconds == 0 &&
                                uiState.pinInput.length >= PinHasher.MIN_PIN_LENGTH,
                            modifier = Modifier
                                .weight(1.4f)
                                .height(50.dp)
                                .testTag("lock_submit_button")
                        ) {
                            Text(stringResource(R.string.action_sign_in))
                        }
                    }
                }
            }
        }
    }
}
