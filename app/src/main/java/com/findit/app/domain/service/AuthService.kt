package com.findit.app.domain.service

import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.User
import kotlinx.coroutines.flow.StateFlow

/**
 * Manages local user registration, login, session restoration, profile updates, and logout.
 * Note: Local Room authentication does not provide server-grade identity verification.
 */
interface AuthService {
    val authState: StateFlow<AuthState>

    suspend fun restoreSession()

    suspend fun register(
        fullName: String,
        email: String,
        password: String,
        confirmPassword: String,
    ): Result<User>

    suspend fun login(
        email: String,
        password: String,
    ): Result<User>

    suspend fun continueAsGuest(): Result<User>

    suspend fun switchDemoPersona(persona: DemoPersona): Result<User>

    suspend fun updateProfile(
        fullName: String,
        email: String,
    ): Result<User>

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String,
    ): Result<Unit>

    suspend fun sendPasswordResetEmail(email: String): Result<Unit>

    suspend fun logout()
}
