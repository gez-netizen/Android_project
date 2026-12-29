package com.findit.app.data.service

import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.User
import com.findit.app.domain.model.toGuestUser
import com.findit.app.domain.repository.SessionRecord
import com.findit.app.domain.repository.SessionStorage
import com.findit.app.domain.repository.UserPreferencesRepository
import com.findit.app.domain.repository.UserRepository
import com.findit.app.domain.service.AuthService
import com.findit.app.domain.service.AuthValidator
import com.findit.app.domain.service.PasswordHasher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

class AuthServiceImpl(
    private val userRepository: UserRepository,
    private val passwordHasher: PasswordHasher,
    private val sessionStorage: SessionStorage,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val idProvider: () -> String = { UUID.randomUUID().toString() },
    private val sessionTtlMillis: Long = DEFAULT_SESSION_TTL_MILLIS,
) : AuthService {

    private val authMutex = Mutex()
    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    override suspend fun restoreSession() {
        authMutex.withLock {
            try {
                val now = nowProvider()
                val stored = sessionStorage.readSession()
                if (stored == null) {
                    // Preserve existing Phase 4 guest sessions cleanly on upgrade.
                    val prefs = userPreferencesRepository.preferences.value
                    if (prefs.isGuestSignedIn) {
                        val persona = DemoPersona.fromUserId(prefs.activeUserId)
                        persistGuestSession(persona, now)
                        return
                    }
                    clearSessionState()
                    return
                }

                if (stored.expiresAtEpochMillis <= now) {
                    clearSessionState()
                    return
                }

                if (stored.isGuest) {
                    val persona = DemoPersona.entries.firstOrNull { it.userId == stored.userId }
                    if (persona == null) {
                        clearSessionState()
                        return
                    }
                    val guestUser = persona.toGuestUser()
                    userPreferencesRepository.setActiveUserId(guestUser.id)
                    userPreferencesRepository.setGuestSignedIn(true)
                    _authState.value = AuthState.Authenticated(
                        user = guestUser,
                        isGuest = true,
                        sessionIssuedAtEpochMillis = stored.issuedAtEpochMillis,
                    )
                    return
                }

                val user = userRepository.getUserById(stored.userId)
                if (user == null) {
                    clearSessionState()
                    return
                }

                userPreferencesRepository.setActiveUserId(user.id)
                userPreferencesRepository.setGuestSignedIn(false)
                _authState.value = AuthState.Authenticated(
                    user = user,
                    isGuest = false,
                    sessionIssuedAtEpochMillis = stored.issuedAtEpochMillis,
                )
            } catch (_: Exception) {
                clearSessionState()
            }
        }
    }

    override suspend fun register(
        fullName: String,
        email: String,
        password: String,
        confirmPassword: String,
    ): Result<User> {
        AuthValidator.validateFullName(fullName)?.let { return Result.failure(IllegalArgumentException(it)) }
        AuthValidator.validateEmail(email)?.let { return Result.failure(IllegalArgumentException(it)) }
        AuthValidator.validateNewPassword(password)?.let { return Result.failure(IllegalArgumentException(it)) }
        AuthValidator.validateConfirmPassword(password, confirmPassword)?.let {
            return Result.failure(IllegalArgumentException(it))
        }

        val cleanName = AuthValidator.normalizeFullName(fullName)
        val cleanEmail = AuthValidator.normalizeEmail(email)

        return authMutex.withLock {
            try {
                if (userRepository.getCredentialsByEmail(cleanEmail) != null) {
                    return@withLock Result.failure(
                        IllegalStateException("An account with this email already exists."),
                    )
                }

                val passwordHash = withContext(computeDispatcher) {
                    passwordHasher.hash(password)
                }
                val now = nowProvider()
                val newUser = User(
                    id = idProvider(),
                    fullName = cleanName,
                    email = cleanEmail,
                    isGuest = false,
                    createdAtEpochMillis = now,
                    updatedAtEpochMillis = now,
                )

                val createdResult = userRepository.createUser(newUser, passwordHash)
                createdResult.onSuccess { savedUser ->
                    persistAuthenticatedUserSession(savedUser, now)
                }
                createdResult
            } catch (_: Exception) {
                Result.failure(IllegalStateException("Registration failed. Please try again."))
            }
        }
    }

    override suspend fun login(email: String, password: String): Result<User> {
        AuthValidator.validateEmail(email)?.let { return Result.failure(IllegalArgumentException(it)) }
        AuthValidator.validateLoginPassword(password)?.let { return Result.failure(IllegalArgumentException(it)) }

        val cleanEmail = AuthValidator.normalizeEmail(email)
        return authMutex.withLock {
            try {
                val credentials = userRepository.getCredentialsByEmail(cleanEmail)
                    ?: return@withLock Result.failure(
                        IllegalArgumentException("Invalid email or password."),
                    )

                val verified = withContext(computeDispatcher) {
                    passwordHasher.verify(password, credentials.passwordHash)
                }
                if (!verified) {
                    return@withLock Result.failure(
                        IllegalArgumentException("Invalid email or password."),
                    )
                }

                val now = nowProvider()
                persistAuthenticatedUserSession(credentials.user, now)
                Result.success(credentials.user)
            } catch (_: Exception) {
                Result.failure(IllegalStateException("Unable to sign in right now. Please try again."))
            }
        }
    }

    override suspend fun continueAsGuest(): Result<User> {
        return authMutex.withLock {
            val now = nowProvider()
            val guest = persistGuestSession(DemoPersona.GUEST_OWNER, now)
            Result.success(guest)
        }
    }

    override suspend fun switchDemoPersona(persona: DemoPersona): Result<User> {
        return authMutex.withLock {
            val current = _authState.value
            if (current !is AuthState.Authenticated || !current.isGuest) {
                return@withLock Result.failure(
                    IllegalStateException("Demo persona switching is only available in Guest Demo mode."),
                )
            }
            val now = nowProvider()
            val guest = persistGuestSession(persona, now)
            Result.success(guest)
        }
    }

    override suspend fun updateProfile(fullName: String, email: String): Result<User> {
        AuthValidator.validateFullName(fullName)?.let { return Result.failure(IllegalArgumentException(it)) }
        AuthValidator.validateEmail(email)?.let { return Result.failure(IllegalArgumentException(it)) }

        return authMutex.withLock {
            val current = _authState.value
            if (current !is AuthState.Authenticated || current.isGuest) {
                return@withLock Result.failure(
                    IllegalStateException("Sign in with an account to edit profile information."),
                )
            }

            val now = nowProvider()
            val updateResult = userRepository.updateProfile(
                userId = current.user.id,
                fullName = fullName,
                email = email,
                updatedAtEpochMillis = now,
            )
            updateResult.onSuccess { updatedUser ->
                _authState.value = current.copy(user = updatedUser)
            }
            updateResult
        }
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String,
    ): Result<Unit> {
        AuthValidator.validateLoginPassword(currentPassword)?.let {
            return Result.failure(IllegalArgumentException("Current password is required."))
        }
        AuthValidator.validateNewPassword(newPassword)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        AuthValidator.validateConfirmPassword(newPassword, confirmNewPassword)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        if (currentPassword == newPassword) {
            return Result.failure(
                IllegalArgumentException("New password must be different from your current password."),
            )
        }

        return authMutex.withLock {
            val current = _authState.value
            if (current !is AuthState.Authenticated || current.isGuest) {
                return@withLock Result.failure(
                    IllegalStateException("Password changes are only available for registered accounts."),
                )
            }

            try {
                val existingHash = userRepository.getPasswordHashById(current.user.id)
                    ?: return@withLock Result.failure(IllegalStateException("Account could not be verified."))

                val currentMatches = withContext(computeDispatcher) {
                    passwordHasher.verify(currentPassword, existingHash)
                }
                if (!currentMatches) {
                    return@withLock Result.failure(
                        IllegalArgumentException("Current password is incorrect."),
                    )
                }

                val newHash = withContext(computeDispatcher) {
                    passwordHasher.hash(newPassword)
                }
                userRepository.updatePasswordHash(
                    userId = current.user.id,
                    newPasswordHash = newHash,
                    updatedAtEpochMillis = nowProvider(),
                )
            } catch (_: Exception) {
                Result.failure(IllegalStateException("Unable to change password right now. Please try again."))
            }
        }
    }

    override suspend fun logout() {
        authMutex.withLock {
            clearSessionState()
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        AuthValidator.validateEmail(email)?.let { return Result.failure(IllegalArgumentException(it)) }
        return Result.failure(
            IllegalStateException(
                "Password reset emails require Firebase configuration. Use Change Password in Profile while signed in locally.",
            ),
        )
    }

    private fun persistAuthenticatedUserSession(user: User, now: Long) {
        sessionStorage.saveSession(
            SessionRecord(
                userId = user.id,
                isGuest = false,
                issuedAtEpochMillis = now,
                expiresAtEpochMillis = now + sessionTtlMillis,
            ),
        )
        userPreferencesRepository.setActiveUserId(user.id)
        userPreferencesRepository.setGuestSignedIn(false)
        _authState.value = AuthState.Authenticated(
            user = user,
            isGuest = false,
            sessionIssuedAtEpochMillis = now,
        )
    }

    private fun persistGuestSession(persona: DemoPersona, now: Long): User {
        val guestUser = persona.toGuestUser()
        sessionStorage.saveSession(
            SessionRecord(
                userId = guestUser.id,
                isGuest = true,
                issuedAtEpochMillis = now,
                expiresAtEpochMillis = now + sessionTtlMillis,
            ),
        )
        userPreferencesRepository.setActiveUserId(guestUser.id)
        userPreferencesRepository.setGuestSignedIn(true)
        _authState.value = AuthState.Authenticated(
            user = guestUser,
            isGuest = true,
            sessionIssuedAtEpochMillis = now,
        )
        return guestUser
    }

    private fun clearSessionState() {
        sessionStorage.clearSession()
        userPreferencesRepository.setGuestSignedIn(false)
        userPreferencesRepository.setActiveUserId("")
        _authState.value = AuthState.Unauthenticated
    }

    private companion object {
        const val DEFAULT_SESSION_TTL_MILLIS = 30L * 24L * 60L * 60L * 1000L
    }
}
