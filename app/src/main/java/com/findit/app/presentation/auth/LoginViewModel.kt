package com.findit.app.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.service.AuthService
import com.findit.app.domain.service.AuthValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(
    private val authService: AuthService,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, emailError = null, submitError = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, passwordError = null, submitError = null) }
    }

    fun togglePasswordVisibility() {
        _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun openResetPasswordDialog() {
        _uiState.update {
            it.copy(
                isResetDialogOpen = true,
                resetEmail = it.email,
                resetEmailError = null,
                resetStatusMessage = null,
            )
        }
    }

    fun dismissResetPasswordDialog() {
        if (_uiState.value.isSendingReset) return
        _uiState.update {
            it.copy(
                isResetDialogOpen = false,
                resetEmailError = null,
                resetStatusMessage = null,
            )
        }
    }

    fun onResetEmailChange(value: String) {
        _uiState.update { it.copy(resetEmail = value, resetEmailError = null, resetStatusMessage = null) }
    }

    fun sendPasswordReset() {
        val current = _uiState.value
        if (current.isSendingReset) return
        val emailError = AuthValidator.validateEmail(current.resetEmail)
        if (emailError != null) {
            _uiState.update { it.copy(resetEmailError = emailError) }
            return
        }
        _uiState.update { it.copy(isSendingReset = true, resetEmailError = null, resetStatusMessage = null) }
        viewModelScope.launch {
            val result = authService.sendPasswordResetEmail(current.resetEmail)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSendingReset = false,
                            resetStatusMessage = "Password reset link sent to ${AuthValidator.normalizeEmail(current.resetEmail)}.",
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSendingReset = false,
                            resetStatusMessage = error.message ?: "Unable to send password reset email.",
                        )
                    }
                },
            )
        }
    }

    fun submit() {
        val current = _uiState.value
        if (current.isSubmitting || current.isSuccess) return

        val emailError = AuthValidator.validateEmail(current.email)
        val passwordError = AuthValidator.validateLoginPassword(current.password)

        if (emailError != null || passwordError != null) {
            _uiState.update {
                it.copy(
                    emailError = emailError,
                    passwordError = passwordError,
                    submitError = null,
                )
            }
            return
        }

        _uiState.update { it.copy(isSubmitting = true, submitError = null) }
        viewModelScope.launch {
            val result = authService.login(
                email = current.email,
                password = current.password,
            )
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            isSuccess = true,
                            password = "",
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            submitError = error.message ?: "Unable to sign in. Please check your credentials.",
                        )
                    }
                },
            )
        }
    }

    companion object {
        fun factory(authService: AuthService): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    LoginViewModel(authService = authService)
                }
            }
        }
    }
}
