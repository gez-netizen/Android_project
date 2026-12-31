package com.findit.app.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.findit.app.data.local.dao.UserDao
import com.findit.app.data.mapper.toCredentials
import com.findit.app.data.mapper.toDomain
import com.findit.app.data.mapper.toEntity
import com.findit.app.domain.model.User
import com.findit.app.domain.repository.UserCredentials
import com.findit.app.domain.repository.UserRepository
import com.findit.app.domain.service.AuthValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class UserRepositoryImpl(
    private val userDao: UserDao,
) : UserRepository {

    override fun observeUserById(userId: String): Flow<User?> {
        return userDao.observeById(userId).map { it?.toDomain() }
    }

    override suspend fun getUserById(userId: String): User? {
        return userDao.getById(userId)?.toDomain()
    }

    override suspend fun getCredentialsByEmail(email: String): UserCredentials? {
        val normalized = AuthValidator.normalizeEmail(email)
        return userDao.getByEmail(normalized)?.toCredentials()
    }

    override suspend fun getPasswordHashById(userId: String): String? {
        return userDao.getById(userId)?.passwordHash
    }

    override suspend fun createUser(user: User, passwordHash: String): Result<User> {
        val normalizedEmail = AuthValidator.normalizeEmail(user.email)
        val cleanUser = user.copy(
            fullName = AuthValidator.normalizeFullName(user.fullName),
            email = normalizedEmail,
            isGuest = false,
        )
        return try {
            val existing = userDao.getByEmail(normalizedEmail)
            if (existing != null) {
                return Result.failure(IllegalStateException("An account with this email already exists."))
            }
            userDao.insert(cleanUser.toEntity(passwordHash))
            Result.success(cleanUser)
        } catch (_: SQLiteConstraintException) {
            Result.failure(IllegalStateException("An account with this email already exists."))
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Unable to create account right now. Please try again."))
        }
    }

    override suspend fun updateProfile(
        userId: String,
        fullName: String,
        email: String,
        updatedAtEpochMillis: Long,
    ): Result<User> {
        val normalizedEmail = AuthValidator.normalizeEmail(email)
        val cleanName = AuthValidator.normalizeFullName(fullName)
        return try {
            val existingByEmail = userDao.getByEmail(normalizedEmail)
            if (existingByEmail != null && existingByEmail.id != userId) {
                return Result.failure(IllegalStateException("Another account is already using this email."))
            }
            val updatedRows = userDao.updateProfile(
                userId = userId,
                fullName = cleanName,
                email = normalizedEmail,
                updatedAtEpochMillis = updatedAtEpochMillis,
            )
            if (updatedRows <= 0) {
                return Result.failure(IllegalStateException("Account could not be found."))
            }
            val updatedUser = userDao.getById(userId)?.toDomain()
                ?: return Result.failure(IllegalStateException("Account could not be loaded after update."))
            Result.success(updatedUser)
        } catch (_: SQLiteConstraintException) {
            Result.failure(IllegalStateException("Another account is already using this email."))
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Unable to update profile right now. Please try again."))
        }
    }

    override suspend fun updatePasswordHash(
        userId: String,
        newPasswordHash: String,
        updatedAtEpochMillis: Long,
    ): Result<Unit> {
        return try {
            val updatedRows = userDao.updatePasswordHash(
                userId = userId,
                passwordHash = newPasswordHash,
                updatedAtEpochMillis = updatedAtEpochMillis,
            )
            if (updatedRows > 0) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Account could not be found."))
            }
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Unable to update password right now. Please try again."))
        }
    }

    override suspend fun deleteUserById(userId: String): Result<Unit> {
        return try {
            userDao.deleteById(userId)
            Result.success(Unit)
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Unable to remove local user record."))
        }
    }

    override suspend fun reassignConflictingEmail(
        userId: String,
        replacementEmail: String,
        updatedAtEpochMillis: Long,
    ): Result<Unit> {
        return try {
            userDao.updateEmailDirect(
                userId = userId,
                email = AuthValidator.normalizeEmail(replacementEmail),
                updatedAtEpochMillis = updatedAtEpochMillis,
            )
            Result.success(Unit)
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Unable to update local email reference."))
        }
    }

    override suspend fun getLocalOnlyUserIds(): List<String> {
        return userDao.getLocalOnlyUserIds()
    }

    override suspend fun deleteCloudUserMirror(userId: String): Int {
        return userDao.deleteCloudUserMirror(userId)
    }
}
