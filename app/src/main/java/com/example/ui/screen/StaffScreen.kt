package com.example.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.UserEntity
import com.example.data.local.entity.UserRole
import com.example.security.PinHasher
import com.example.ui.components.StatusFeedbackBanner
import com.example.ui.viewmodel.StaffUiState

@Composable
fun StaffScreen(
    uiState: StaffUiState,
    onAddSalesRep: (username: String, displayName: String, pin: String) -> Unit,
    onSetUserActive: (userId: Long, isActive: Boolean) -> Unit,
    onResetUserPin: (userId: Long, newPin: String) -> Unit,
    onClearMessages: () -> Unit
) {
    var showAddStaffDialog by remember { mutableStateOf(false) }
    var resetPinTarget by remember { mutableStateOf<UserEntity?>(null) }

    if (showAddStaffDialog) {
        var username by remember { mutableStateOf("") }
        var displayName by remember { mutableStateOf("") }
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddStaffDialog = false },
            title = { Text(stringResource(R.string.action_add_staff)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(stringResource(R.string.label_username)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text(stringResource(R.string.label_display_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { input ->
                            if (input.all { it.isDigit() } && input.length <= 12) pin = input
                        },
                        label = { Text(stringResource(R.string.label_admin_pin)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddSalesRep(username, displayName, pin)
                        showAddStaffDialog = false
                    },
                    enabled = username.isNotBlank() &&
                        displayName.isNotBlank() &&
                        pin.length >= PinHasher.MIN_PIN_LENGTH
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddStaffDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (resetPinTarget != null) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { resetPinTarget = null },
            title = { Text("${stringResource(R.string.staff_reset_pin)}: ${resetPinTarget!!.displayName}") },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() } && input.length <= 12) newPin = input
                    },
                    label = { Text(stringResource(R.string.label_admin_pin)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetUserPin(resetPinTarget!!.id, newPin)
                        resetPinTarget = null
                    },
                    enabled = newPin.length >= PinHasher.MIN_PIN_LENGTH
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { resetPinTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            StatusFeedbackBanner(
                statusMessage = uiState.statusMessage,
                errorMessage = uiState.errorMessage,
                onDismiss = onClearMessages,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(uiState.staffList, key = { it.id }) { staff ->
                    val isSelf = staff.id == uiState.currentUserId
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(staff.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "@${staff.username} • ${
                                        if (staff.role == UserRole.ADMIN) {
                                            stringResource(R.string.dashboard_role_admin)
                                        } else {
                                            stringResource(R.string.dashboard_role_sales_rep)
                                        }
                                    } • ${
                                        if (staff.isActive) {
                                            stringResource(R.string.staff_active_label)
                                        } else {
                                            stringResource(R.string.staff_disabled_label)
                                        }
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(onClick = { resetPinTarget = staff }) {
                                    Text(stringResource(R.string.staff_reset_pin))
                                }
                                if (!isSelf && staff.role != UserRole.ADMIN) {
                                    Switch(
                                        checked = staff.isActive,
                                        onCheckedChange = { active ->
                                            onSetUserActive(staff.id, active)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddStaffDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("staff_fab_add")
        ) {
            Icon(
                imageVector = Icons.Outlined.PersonAdd,
                contentDescription = stringResource(R.string.action_add_staff)
            )
        }
    }
}
