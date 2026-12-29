package com.findit.app.presentation.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.domain.model.CloudSyncStatus
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.ThemeMode
import com.findit.app.presentation.auth.PasswordStrengthIndicator
import com.findit.app.presentation.components.FindItCard
import com.findit.app.presentation.components.FindItPillBadge
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.theme.findItStatusColors

@Composable
fun ProfileScreen(
    uiState: ProfileUiState,
    onPersonaSelected: (DemoPersona) -> Unit,
    onOpenRecoveryRequestsClick: () -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onPushAlertsChanged: (Boolean) -> Unit,
    onOpenEditProfile: () -> Unit,
    onDismissEditProfile: () -> Unit,
    onEditFullNameChange: (String) -> Unit,
    onEditEmailChange: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onOpenChangePassword: () -> Unit,
    onDismissChangePassword: () -> Unit,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onConfirmNewPasswordChange: (String) -> Unit,
    onSubmitChangePassword: () -> Unit,
    onConfirmLogout: () -> Unit,
    onShowMessage: (String) -> Unit,
    onStatusMessageHandled: () -> Unit,
    modifier: Modifier = Modifier,
    onSyncNowClick: () -> Unit = {},
) {
    var showLogoutConfirmDialog by remember { mutableStateOf(false) }
    var showLocalAccountInfoDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage
        if (message != null) {
            onShowMessage(message)
            onStatusMessageHandled()
        }
    }

    if (showLogoutConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirmDialog = false },
            title = { Text("Log out?") },
            text = {
                Text(
                    text = if (uiState.isGuestDemo) {
                        "End your Guest Demo session and return to the welcome screen? Any reports you saved remain on this device."
                    } else {
                        "Sign out of ${uiState.email.ifBlank { "your account" }} on this device? You can sign back in anytime."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirmDialog = false
                        onConfirmLogout()
                    },
                ) {
                    Text("Log Out", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showLocalAccountInfoDialog) {
        AlertDialog(
            onDismissRequest = { showLocalAccountInfoDialog = false },
            title = { Text("Local Account Storage") },
            text = {
                Text(
                    text = "FindIt verifies local accounts on this device using Room and salted bcrypt password hashing. Configure Firebase via google-services.json to enable cloud synchronization.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = { showLocalAccountInfoDialog = false }) {
                    Text("Got it")
                }
            },
        )
    }

    if (uiState.isEditProfileOpen) {
        EditProfileDialog(
            fullName = uiState.editFullName,
            email = uiState.editEmail,
            canEditEmail = uiState.canEditEmail,
            fullNameError = uiState.editFullNameError,
            emailError = uiState.editEmailError,
            submitError = uiState.editProfileError,
            isSaving = uiState.isSavingProfile,
            onFullNameChange = onEditFullNameChange,
            onEmailChange = onEditEmailChange,
            onDismiss = onDismissEditProfile,
            onSave = onSaveProfile,
        )
    }

    if (uiState.isChangePasswordOpen) {
        ChangePasswordDialog(
            uiState = uiState,
            onCurrentPasswordChange = onCurrentPasswordChange,
            onNewPasswordChange = onNewPasswordChange,
            onConfirmNewPasswordChange = onConfirmNewPasswordChange,
            onDismiss = onDismissChangePassword,
            onSubmit = onSubmitChangePassword,
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = FindItSpacing.lg,
            end = FindItSpacing.lg,
            top = FindItSpacing.md,
            bottom = FindItSpacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(FindItSpacing.md),
    ) {
        item {
            Text(
                text = "Profile",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        item {
            FindItCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(findItStatusColors().navy),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = uiState.initials,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.width(FindItSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.fullName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(FindItSpacing.xs))
                        Text(
                            text = if (uiState.isGuestDemo) {
                                "${uiState.activePersona.roleLabel} • Offline Demo"
                            } else {
                                uiState.email
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!uiState.isGuestDemo) {
                        IconButton(onClick = onOpenEditProfile) {
                            Icon(
                                painter = painterResource(R.drawable.ic_edit),
                                contentDescription = "Edit profile",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (uiState.isGuestDemo) {
                    Spacer(modifier = Modifier.height(FindItSpacing.md))
                    Text(
                        text = "Switch Demo Persona (for testing two-party recovery offline)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(FindItSpacing.xs))

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        DemoPersona.entries.forEachIndexed { index, persona ->
                            SegmentedButton(
                                selected = uiState.activePersona == persona,
                                onClick = { onPersonaSelected(persona) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = DemoPersona.entries.size,
                                ),
                            ) {
                                Text(
                                    text = if (persona == DemoPersona.GUEST_OWNER) "Alex (Demo 1)" else "Sam (Demo 2)",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(FindItSpacing.md))
                    FilledTonalButton(
                        onClick = { showLogoutConfirmDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text("Sign In or Create Account", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Spacer(modifier = Modifier.height(FindItSpacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                    ) {
                        OutlinedButton(
                            onClick = onOpenEditProfile,
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_edit),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(FindItSpacing.xs))
                            Text("Edit Profile")
                        }
                        OutlinedButton(
                            onClick = onOpenChangePassword,
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_lock),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(FindItSpacing.xs))
                            Text("Password")
                        }
                    }
                }
            }
        }

        item {
            FindItCard(
                modifier = Modifier.clickable(onClick = onOpenRecoveryRequestsClick),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield_check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(FindItSpacing.sm))
                        Column {
                            Text(
                                text = "My Recovery Requests",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${uiState.submittedRequestsCount} submitted • ${uiState.incomingPendingCount} pending review",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (uiState.incomingPendingCount > 0) {
                        FindItPillBadge(
                            label = "${uiState.incomingPendingCount} new",
                            backgroundColor = findItStatusColors().warningContainer,
                            contentColor = findItStatusColors().onWarningContainer,
                        )
                        Spacer(modifier = Modifier.width(FindItSpacing.xs))
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_forward),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        item {
            FindItCard {
                Text(
                    text = "Your Activity",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    ProfileStatItem(
                        value = uiState.totalCount.toString(),
                        label = "Total",
                        modifier = Modifier.weight(1f),
                    )
                    ProfileStatItem(
                        value = uiState.lostCount.toString(),
                        label = "Lost",
                        modifier = Modifier.weight(1f),
                    )
                    ProfileStatItem(
                        value = uiState.foundCount.toString(),
                        label = "Found",
                        modifier = Modifier.weight(1f),
                    )
                    ProfileStatItem(
                        value = uiState.recoveryRequestsCount.toString(),
                        label = "Claims",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            FindItCard {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.xs))
                Text(
                    text = "Switch between System, Light, and Dark themes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.md))

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = uiState.themeMode == mode,
                            onClick = { onThemeModeSelected(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ThemeMode.entries.size,
                            ),
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        item {
            FindItCard {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.sm))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = FindItSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Match & Recovery Alerts",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Notify when recovery claims or approvals happen",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(FindItSpacing.sm))
                    Switch(
                        checked = uiState.pushAlertsEnabled,
                        onCheckedChange = onPushAlertsChanged,
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = FindItSpacing.sm),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!uiState.isGuestDemo && uiState.syncStatus != CloudSyncStatus.LocalOnly) {
                                onSyncNowClick()
                            } else {
                                showLocalAccountInfoDialog = true
                            }
                        }
                        .padding(vertical = FindItSpacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Account & Cloud Sync",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val syncSubtitle = when {
                            uiState.isGuestDemo -> "Guest Demo mode (offline only)"
                            uiState.syncStatus == CloudSyncStatus.LocalOnly -> "Local account active (Firebase not configured)"
                            uiState.syncStatus == CloudSyncStatus.Offline -> "Offline • Pending changes will sync when connected"
                            uiState.syncStatus == CloudSyncStatus.Syncing -> "Syncing with Firebase..."
                            uiState.syncStatus is CloudSyncStatus.Synced -> "Synced with Firebase • Tap to sync now"
                            uiState.syncStatus is CloudSyncStatus.SyncFailed ->
                                "Sync failed: ${uiState.syncStatus.message} • Tap to retry"
                            else -> "Ready"
                        }
                        Text(
                            text = syncSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        painter = painterResource(
                            if (!uiState.isGuestDemo && uiState.syncStatus != CloudSyncStatus.LocalOnly) {
                                R.drawable.ic_refresh
                            } else {
                                R.drawable.ic_arrow_forward
                            },
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { showLogoutConfirmDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_logout),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(FindItSpacing.sm))
                Text(
                    text = "Log Out",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun EditProfileDialog(
    fullName: String,
    email: String,
    canEditEmail: Boolean,
    fullNameError: String?,
    emailError: String?,
    submitError: String?,
    isSaving: Boolean,
    onFullNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(FindItSpacing.sm)) {
                if (submitError != null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = submitError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(FindItSpacing.sm),
                        )
                    }
                }
                OutlinedTextField(
                    value = fullName,
                    onValueChange = onFullNameChange,
                    enabled = !isSaving,
                    label = { Text("Full name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = if (canEditEmail) ImeAction.Next else ImeAction.Done,
                    ),
                    isError = fullNameError != null,
                    supportingText = fullNameError?.let { err -> { Text(err) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = onEmailChange,
                    enabled = !isSaving && canEditEmail,
                    readOnly = !canEditEmail,
                    label = { Text("Email address") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                    isError = emailError != null,
                    supportingText = if (emailError != null) {
                        { Text(emailError) }
                    } else if (!canEditEmail) {
                        { Text("Email is managed by your sign-in account.") }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = !isSaving,
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun ChangePasswordDialog(
    uiState: ProfileUiState,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onConfirmNewPasswordChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    var showCurrent by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(FindItSpacing.sm)) {
                if (uiState.changePasswordError != null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = uiState.changePasswordError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(FindItSpacing.sm),
                        )
                    }
                }
                PasswordDialogField(
                    value = uiState.currentPassword,
                    onValueChange = onCurrentPasswordChange,
                    label = "Current password",
                    visible = showCurrent,
                    onToggleVisibility = { showCurrent = !showCurrent },
                    error = uiState.currentPasswordError,
                    enabled = !uiState.isChangingPassword,
                    imeAction = ImeAction.Next,
                )
                PasswordDialogField(
                    value = uiState.newPassword,
                    onValueChange = onNewPasswordChange,
                    label = "New password",
                    visible = showNew,
                    onToggleVisibility = { showNew = !showNew },
                    error = uiState.newPasswordError,
                    enabled = !uiState.isChangingPassword,
                    imeAction = ImeAction.Next,
                )
                PasswordStrengthIndicator(evaluation = uiState.newPasswordStrength)
                PasswordDialogField(
                    value = uiState.confirmNewPassword,
                    onValueChange = onConfirmNewPasswordChange,
                    label = "Confirm new password",
                    visible = showConfirm,
                    onToggleVisibility = { showConfirm = !showConfirm },
                    error = uiState.confirmNewPasswordError,
                    enabled = !uiState.isChangingPassword,
                    imeAction = ImeAction.Done,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSubmit,
                enabled = !uiState.isChangingPassword,
            ) {
                if (uiState.isChangingPassword) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Update")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !uiState.isChangingPassword) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun PasswordDialogField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onToggleVisibility: () -> Unit,
    error: String?,
    enabled: Boolean,
    imeAction: ImeAction,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = onToggleVisibility, enabled = enabled) {
                Icon(
                    painter = painterResource(
                        if (visible) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
                    ),
                    contentDescription = if (visible) "Hide password" else "Show password",
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = imeAction,
        ),
        isError = error != null,
        supportingText = error?.let { err -> { Text(err) } },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ProfileStatItem(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(FindItSpacing.xs))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    FindItTheme {
        ProfileScreen(
            uiState = ProfileUiState(
                fullName = "Sarah Al-Mansoor",
                email = "sarah@campus.edu",
                initials = "SA",
                isGuestDemo = false,
                totalCount = 5,
                lostCount = 3,
                foundCount = 2,
                recoveryRequestsCount = 2,
            ),
            onPersonaSelected = {},
            onOpenRecoveryRequestsClick = {},
            onThemeModeSelected = {},
            onPushAlertsChanged = {},
            onOpenEditProfile = {},
            onDismissEditProfile = {},
            onEditFullNameChange = {},
            onEditEmailChange = {},
            onSaveProfile = {},
            onOpenChangePassword = {},
            onDismissChangePassword = {},
            onCurrentPasswordChange = {},
            onNewPasswordChange = {},
            onConfirmNewPasswordChange = {},
            onSubmitChangePassword = {},
            onConfirmLogout = {},
            onShowMessage = {},
            onStatusMessageHandled = {},
        )
    }
}
