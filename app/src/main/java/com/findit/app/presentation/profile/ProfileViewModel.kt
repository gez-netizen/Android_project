package com.findit.app.presentation.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.CloudSyncStatus
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.ThemeMode
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.repository.UserPreferencesRepository
import com.findit.app.domain.service.AuthService
import com.findit.app.domain.service.AuthValidator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModel(
    reportRepository: ReportRepository,
    recoveryRequestRepository: RecoveryRequestRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val authService: AuthService,
    private val syncCoordinator: SyncCoordinator? = null,
) : ViewModel() {

    private data class ProfileMutationState(
        val statusMessage: String? = null,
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
        val changePasswordError: String? = null,
        val isChangingPassword: Boolean = false,
    )

    private val mutationState = MutableStateFlow(ProfileMutationState())

    private val activeUserFlow = authService.authState
        .map { state -> (state as? AuthState.Authenticated)?.user?.id.orEmpty() }
        .distinctUntilChanged()

    private val ownerReportsFlow = activeUserFlow.flatMapLatest { ownerId ->
        if (ownerId.isBlank()) flowOf(emptyList()) else reportRepository.observeReportsByOwner(ownerId)
    }

    private val submittedRequestsFlow = activeUserFlow.flatMapLatest { userId ->
        if (userId.isBlank()) flowOf(emptyList()) else recoveryRequestRepository.observeSubmittedRequests(userId)
    }

    private val incomingRequestsFlow = activeUserFlow.flatMapLatest { userId ->
        if (userId.isBlank()) flowOf(emptyList()) else recoveryRequestRepository.observeIncomingRequests(userId)
    }

    private val syncStatusFlow = syncCoordinator?.syncStatus ?: flowOf(CloudSyncStatus.LocalOnly)

    val uiState: StateFlow<ProfileUiState> = combine(
        ownerReportsFlow,
        submittedRequestsFlow,
        incomingRequestsFlow,
        userPreferencesRepository.preferences,
        authService.authState,
        mutationState,
        syncStatusFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val reports = values[0] as List<com.findit.app.domain.model.Report>
        @Suppress("UNCHECKED_CAST")
        val submitted = values[1] as List<com.findit.app.domain.model.RecoveryRequestWithItem>
        @Suppress("UNCHECKED_CAST")
        val incoming = values[2] as List<com.findit.app.domain.model.RecoveryRequestWithItem>
        val prefs = values[3] as com.findit.app.domain.model.UserPreferences
        val auth = values[4] as AuthState
        val mutation = values[5] as ProfileMutationState
        val syncStatus = values[6] as CloudSyncStatus

        val authenticated = auth as? AuthState.Authenticated
        val user = authenticated?.user
        val isGuest = authenticated?.isGuest ?: true

        ProfileUiState(
            fullName = user?.fullName ?: prefs.activePersona.displayName,
            email = user?.email.orEmpty(),
            initials = user?.initials ?: prefs.activePersona.initials,
            isGuestDemo = isGuest,
            syncStatus = syncStatus,
            activePersona = if (user != null) DemoPersona.fromUserId(user.id) else prefs.activePersona,
            totalCount = reports.size,
            lostCount = reports.count { it.kind == ReportKind.LOST },
            foundCount = reports.count { it.kind == ReportKind.FOUND },
            recoveryRequestsCount = submitted.size + incoming.size,
            openCount = reports.count { it.status == ReportStatus.OPEN },
            resolvedCount = reports.count { it.status == ReportStatus.RESOLVED },
            submittedRequestsCount = submitted.size,
            incomingPendingCount = incoming.count { it.request.status == RecoveryRequestStatus.PENDING },
            themeMode = prefs.themeMode,
            pushAlertsEnabled = prefs.pushAlertsEnabled,
            statusMessage = mutation.statusMessage,
            canEditEmail = syncStatus == CloudSyncStatus.LocalOnly,
            isEditProfileOpen = mutation.isEditProfileOpen,
            editFullName = mutation.editFullName,
            editEmail = mutation.editEmail,
            editFullNameError = mutation.editFullNameError,
            editEmailError = mutation.editEmailError,
            editProfileError = mutation.editProfileError,
            isSavingProfile = mutation.isSavingProfile,
            isChangePasswordOpen = mutation.isChangePasswordOpen,
            currentPassword = mutation.currentPassword,
            newPassword = mutation.newPassword,
            confirmNewPassword = mutation.confirmNewPassword,
            currentPasswordError = mutation.currentPasswordError,
            newPasswordError = mutation.newPasswordError,
            confirmNewPasswordError = mutation.confirmNewPasswordError,
            newPasswordStrength = AuthValidator.evaluatePasswordStrength(mutation.newPassword),
            changePasswordError = mutation.changePasswordError,
            isChangingPassword = mutation.isChangingPassword,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProfileUiState(),
    )

    fun onPersonaSelected(persona: DemoPersona) {
        viewModelScope.launch {
            authService.switchDemoPersona(persona)
        }
    }

    fun onThemeModeSelected(themeMode: ThemeMode) {
        userPreferencesRepository.setThemeMode(themeMode)
    }

    fun onPushAlertsChanged(enabled: Boolean) {
        userPreferencesRepository.setPushAlertsEnabled(enabled)
        val uid = (authService.authState.value as? AuthState.Authenticated)
            ?.takeIf { !it.isGuest }
            ?.user
            ?.id
        if (!uid.isNullOrBlank()) {
            viewModelScope.launch {
                syncCoordinator?.onMatchAlertsChanged(uid, enabled)
            }
        }
    }

    fun triggerManualSync() {
        syncCoordinator?.requestSync()
    }

    fun openEditProfileDialog() {
        val current = uiState.value
        if (current.isGuestDemo) return
        mutationState.update {
            it.copy(
                isEditProfileOpen = true,
                editFullName = current.fullName,
                editEmail = current.email,
                editFullNameError = null,
                editEmailError = null,
                editProfileError = null,
            )
        }
    }

    fun dismissEditProfileDialog() {
        if (mutationState.value.isSavingProfile) return
        mutationState.update {
            it.copy(
                isEditProfileOpen = false,
                editFullNameError = null,
                editEmailError = null,
                editProfileError = null,
            )
        }
    }

    fun onEditFullNameChange(value: String) {
        mutationState.update { it.copy(editFullName = value, editFullNameError = null, editProfileError = null) }
    }

    fun onEditEmailChange(value: String) {
        mutationState.update { it.copy(editEmail = value, editEmailError = null, editProfileError = null) }
    }

    fun saveProfile() {
        val current = mutationState.value
        if (current.isSavingProfile) return

        val nameError = AuthValidator.validateFullName(current.editFullName)
        val emailError = AuthValidator.validateEmail(current.editEmail)
        if (nameError != null || emailError != null) {
            mutationState.update {
                it.copy(editFullNameError = nameError, editEmailError = emailError)
            }
            return
        }

        mutationState.update { it.copy(isSavingProfile = true, editProfileError = null) }
        viewModelScope.launch {
            val result = authService.updateProfile(
                fullName = current.editFullName,
                email = current.editEmail,
            )
            result.fold(
                onSuccess = {
                    mutationState.update {
                        it.copy(
                            isSavingProfile = false,
                            isEditProfileOpen = false,
                            statusMessage = "Profile updated",
                        )
                    }
                },
                onFailure = { error ->
                    mutationState.update {
                        it.copy(
                            isSavingProfile = false,
                            editProfileError = error.message ?: "Unable to update profile.",
                        )
                    }
                },
            )
        }
    }

    fun openChangePasswordDialog() {
        if (uiState.value.isGuestDemo) return
        mutationState.update {
            it.copy(
                isChangePasswordOpen = true,
                currentPassword = "",
                newPassword = "",
                confirmNewPassword = "",
                currentPasswordError = null,
                newPasswordError = null,
                confirmNewPasswordError = null,
                changePasswordError = null,
            )
        }
    }

    fun dismissChangePasswordDialog() {
        if (mutationState.value.isChangingPassword) return
        mutationState.update {
            it.copy(
                isChangePasswordOpen = false,
                currentPassword = "",
                newPassword = "",
                confirmNewPassword = "",
                currentPasswordError = null,
                newPasswordError = null,
                confirmNewPasswordError = null,
                changePasswordError = null,
            )
        }
    }

    fun onCurrentPasswordChange(value: String) {
        mutationState.update {
            it.copy(currentPassword = value, currentPasswordError = null, changePasswordError = null)
        }
    }

    fun onNewPasswordChange(value: String) {
        mutationState.update {
            it.copy(newPassword = value, newPasswordError = null, changePasswordError = null)
        }
    }

    fun onConfirmNewPasswordChange(value: String) {
        mutationState.update {
            it.copy(confirmNewPassword = value, confirmNewPasswordError = null, changePasswordError = null)
        }
    }

    fun submitChangePassword() {
        val current = mutationState.value
        if (current.isChangingPassword) return

        val currentError = AuthValidator.validateLoginPassword(current.currentPassword)
        val newError = AuthValidator.validateNewPassword(current.newPassword)
        val confirmError = AuthValidator.validateConfirmPassword(current.newPassword, current.confirmNewPassword)

        if (currentError != null || newError != null || confirmError != null) {
            mutationState.update {
                it.copy(
                    currentPasswordError = currentError,
                    newPasswordError = newError,
                    confirmNewPasswordError = confirmError,
                )
            }
            return
        }

        mutationState.update { it.copy(isChangingPassword = true, changePasswordError = null) }
        viewModelScope.launch {
            val result = authService.changePassword(
                currentPassword = current.currentPassword,
                newPassword = current.newPassword,
                confirmNewPassword = current.confirmNewPassword,
            )
            result.fold(
                onSuccess = {
                    mutationState.update {
                        it.copy(
                            isChangingPassword = false,
                            isChangePasswordOpen = false,
                            currentPassword = "",
                            newPassword = "",
                            confirmNewPassword = "",
                            statusMessage = "Password updated successfully",
                        )
                    }
                },
                onFailure = { error ->
                    mutationState.update {
                        it.copy(
                            isChangingPassword = false,
                            changePasswordError = error.message ?: "Unable to change password.",
                        )
                    }
                },
            )
        }
    }

    fun clearStatusMessage() {
        mutationState.update { it.copy(statusMessage = null) }
    }

    fun logout() {
        viewModelScope.launch {
            authService.logout()
        }
    }

    companion object {
        fun factory(
            reportRepository: ReportRepository,
            recoveryRequestRepository: RecoveryRequestRepository,
            userPreferencesRepository: UserPreferencesRepository,
            authService: AuthService,
            syncCoordinator: SyncCoordinator? = null,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    ProfileViewModel(
                        reportRepository = reportRepository,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                        authService = authService,
                        syncCoordinator = syncCoordinator,
                    )
                }
            }
        }
    }
}
