package com.findit.app.domain.repository

import com.findit.app.domain.model.User
import kotlinx.coroutines.flow.Flow

/**
 * Credential lookup wrapper kept separate from public [User] models.
 */
data class UserCredentials(
    val user: User,
    val passwordHash: String,
)

interface UserRepository {
    fun observeUserById(userId: String): Flow<User?>

    suspend fun getUserById(userId: String): User?

    suspend fun getCredentialsByEmail(email: String): UserCredentials?

    suspend fun getPasswordHashById(userId: String): String?

    suspend fun createUser(user: User, passwordHash: String): Result<User>

    suspend fun updateProfile(
        userId: String,
        fullName: String,
        email: String,
        updatedAtEpochMillis: Long,
    ): Result<User>

    suspend fun updatePasswordHash(
        userId: String,
        newPasswordHash: String,
        updatedAtEpochMillis: Long,
    ): Result<Unit>

    suspend fun deleteUserById(userId: String): Result<Unit>

    suspend fun reassignConflictingEmail(
        userId: String,
        replacementEmail: String,
        updatedAtEpochMillis: Long,
    ): Result<Unit>

    suspend fun getLocalOnlyUserIds(): List<String> = emptyList()

    suspend fun deleteCloudUserMirror(userId: String): Int = 0
}
