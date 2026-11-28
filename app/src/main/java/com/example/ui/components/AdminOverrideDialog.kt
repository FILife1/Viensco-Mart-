package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.security.BiometricAuthHelper
import com.example.security.PinHasher

@Composable
fun AdminOverrideDialog(
    actionLabel: String,
    biometricAuthHelper: BiometricAuthHelper?,
    onConfirmPin: (String) -> Unit,
    onBiometricApproved: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricReady = remember(biometricAuthHelper, activity) {
        biometricAuthHelper?.isBiometricAvailable() == true && activity != null
    }

    var pin by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.admin_override_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.admin_override_subtitle, actionLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() } && input.length <= 12) {
                            pin = input
                            localError = null
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_override_pin_input"),
                    label = { Text(stringResource(R.string.label_admin_pin)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )

                if (localError != null) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (biometricReady && activity != null && biometricAuthHelper != null) {
                    OutlinedButton(
                        onClick = {
                            biometricAuthHelper.authenticate(
                                activity = activity,
                                title = context.getString(R.string.admin_override_title),
                                subtitle = actionLabel,
                                negativeButtonText = context.getString(R.string.action_cancel),
                                onSuccess = onBiometricApproved,
                                onError = { msg -> localError = msg }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_override_biometric_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Fingerprint,
                            contentDescription = null
                        )
                        Text(
                            text = "  ${stringResource(R.string.action_biometric_unlock)}"
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pin.length < PinHasher.MIN_PIN_LENGTH) {
                        localError = "Enter at least ${PinHasher.MIN_PIN_LENGTH} digits."
                    } else {
                        onConfirmPin(pin)
                    }
                },
                modifier = Modifier.testTag("admin_override_confirm_button")
            ) {
                Text(stringResource(R.string.action_authorize))
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("admin_override_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}
