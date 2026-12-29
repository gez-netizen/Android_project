package com.findit.app.presentation.auth

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val emailError: String? = null,
    val passwordError: String? = null,
    val submitError: String? = null,
    val isSubmitting: Boolean = false,
    val isSuccess: Boolean = false,
    val isResetDialogOpen: Boolean = false,
    val resetEmail: String = "",
    val resetEmailError: String? = null,
    val resetStatusMessage: String? = null,
    val isSendingReset: Boolean = false,
)
