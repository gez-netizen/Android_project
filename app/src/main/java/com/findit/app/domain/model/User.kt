package com.findit.app.domain.model

/**
 * Authenticated or guest user profile in the domain layer.
 * Password hashes are intentionally excluded from this model.
 */
data class User(
    val id: String,
    val fullName: String,
    val email: String,
    val isGuest: Boolean = false,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long = createdAtEpochMillis,
) {
    val initials: String
        get() {
            val parts = fullName
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
            return when {
                parts.isEmpty() -> "FI"
                parts.size == 1 -> parts.first().take(2).uppercase()
                else -> "${parts.first().first().uppercaseChar()}${parts.last().first().uppercaseChar()}"
            }
        }

    val firstName: String
        get() = fullName.trim().split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotEmpty() } ?: fullName
}

fun DemoPersona.toGuestUser(): User {
    return User(
        id = userId,
        fullName = displayName,
        email = "",
        isGuest = true,
        createdAtEpochMillis = 0L,
        updatedAtEpochMillis = 0L,
    )
}
