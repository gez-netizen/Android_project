package com.findit.app.presentation.profile

import com.findit.app.domain.model.CloudSyncStatus
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.PasswordStrengthEvaluation
import com.findit.app.domain.model.ThemeMode
import com.findit.app.domain.service.AuthValidator

data class ProfileUiState(
    val fullName: String = DemoPersona.GUEST_OWNER.displayName,
    val email: String = "",
    val initials: String = DemoPersona.GUEST_OWNER.initials,
    val isGuestDemo: Boolean = true,
    val syncStatus: CloudSyncStatus = CloudSyncStatus.LocalOnly,
    val activePersona: DemoPersona = DemoPersona.GUEST_OWNER,
    val totalCount: Int = 0,
    val lostCount: Int = 0,
    val foundCount: Int = 0,
    val recoveryRequestsCount: Int = 0,
    val openCount: Int = 0,
    val resolvedCount: Int = 0,
    val submittedRequestsCount: Int = 0,
    val incomingPendingCount: Int = 0,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val pushAlertsEnabled: Boolean = true,
    val statusMessage: String? = null,
    val canEditEmail: Boolean = true,
    val isEditProfileOpen: Boolean = false,
    val editFullName: String = "",
    val editEmail: String = "",
    val editFullNameError: String? = null,
    val editEmailError: String? = null,
    val editProfileError: String? = null,
    val isSavingProfile: Boolean = false,
    val isChangePasswordOpen: Boolean = false,
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmNewPassword: String = "",
    val currentPasswordError: String? = null,
    val newPasswordError: String? = null,
    val confirmNewPasswordError: String? = null,
    val newPasswordStrength: PasswordStrengthEvaluation = AuthValidator.evaluatePasswordStrength(""),
    val changePasswordError: String? = null,
    val isChangingPassword: Boolean = false,
)
