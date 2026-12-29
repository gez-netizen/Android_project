package com.findit.app.presentation.auth

import com.findit.app.domain.model.PasswordStrengthEvaluation
import com.findit.app.domain.service.AuthValidator

data class RegisterUiState(
    val fullName: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isPasswordVisible: Boolean = false,
    val isConfirmPasswordVisible: Boolean = false,
    val fullNameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmPasswordError: String? = null,
    val passwordStrength: PasswordStrengthEvaluation = AuthValidator.evaluatePasswordStrength(""),
    val submitError: String? = null,
    val isSubmitting: Boolean = false,
    val isSuccess: Boolean = false,
)
