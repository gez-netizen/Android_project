package com.findit.app.domain.model

/**
 * Represents the application's authentication and session lifecycle, kept separate from UI state.
 */
sealed interface AuthState {
    data object Loading : AuthState

    data object Unauthenticated : AuthState

    data class Authenticated(
        val user: User,
        val isGuest: Boolean = user.isGuest,
        val sessionIssuedAtEpochMillis: Long = 0L,
    ) : AuthState
}

enum class PasswordStrength(val label: String, val level: Int) {
    EMPTY("", 0),
    WEAK("Weak", 1),
    FAIR("Fair", 2),
    STRONG("Strong", 3),
}

data class PasswordStrengthEvaluation(
    val strength: PasswordStrength,
    val meetsMinimumRequirements: Boolean,
    val hasMinLength: Boolean,
    val hasLetter: Boolean,
    val hasDigit: Boolean,
    val hasUpperAndLowerOrSymbol: Boolean,
    val guidanceMessage: String,
)
