package com.findit.app.data.service

import com.findit.app.data.local.dao.NotificationDao
import com.findit.app.data.local.dao.RecoveryRequestDao
import com.findit.app.data.local.dao.ReportDao
import com.findit.app.data.local.dao.ReportMatchDao
import com.findit.app.data.remote.CloudAuthDataSource
import com.findit.app.data.remote.CloudUserDataSource
import com.findit.app.data.remote.CloudUserProfile
import com.findit.app.data.sync.CloudSyncManager
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.User
import com.findit.app.domain.model.toGuestUser
import com.findit.app.domain.repository.ReportImageStorage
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

/**
 * Unified authentication service that integrates Firebase Authentication & Firestore user profiles
 * when configured, while safely falling back to local Room authentication and preserving Guest Demo.
 */
class HybridAuthService(
    private val isCloudEnabled: () -> Boolean,
    private val localAuthService: AuthService,
    private val cloudAuthDataSource: CloudAuthDataSource?,
    private val cloudUserDataSource: CloudUserDataSource?,
    private val userRepository: UserRepository,
    private val passwordHasher: PasswordHasher,
    private val sessionStorage: SessionStorage,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val reportDao: ReportDao,
    private val recoveryRequestDao: RecoveryRequestDao,
    private val notificationDao: NotificationDao,
    private val reportMatchDao: ReportMatchDao,
    private val cloudSyncManager: CloudSyncManager,
    private val reportImageStorage: ReportImageStorage? = null,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) : AuthService {

    private val authMutex = Mutex()
    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()
    private val cleanupHelper = AccountLogoutCleanupHelper(
        userRepository = userRepository,
        reportDao = reportDao,
        recoveryRequestDao = recoveryRequestDao,
        notificationDao = notificationDao,
        reportMatchDao = reportMatchDao,
        reportImageStorage = reportImageStorage,
        runInTransaction = runInTransaction,
    )

    override suspend fun restoreSession() {
        if (!isCloudEnabled() || cloudAuthDataSource == null) {
            localAuthService.restoreSession()
            _authState.value = localAuthService.authState.value
            cloudSyncManager.startRealtimeSyncIfEligible(_authState.value)
            return
        }

        authMutex.withLock {
            if (sessionStorage.isPendingCloudSignOut()) {
                val signOutSucceeded = runCatching { cloudAuthDataSource?.signOut() }.isSuccess
                if (signOutSucceeded) {
                    sessionStorage.setPendingCloudSignOut(false)
                }
                drainPendingCleanups()
                sessionStorage.clearSession()
                userPreferencesRepository.setGuestSignedIn(false)
                userPreferencesRepository.setActiveUserId("")
                _authState.value = AuthState.Unauthenticated
                cloudSyncManager.stopRealtimeSync()
                return
            }

            val stored = runCatching { sessionStorage.readSession() }.getOrNull()
            if (stored != null && stored.isGuest) {
                val persona = DemoPersona.entries.firstOrNull { it.userId == stored.userId }
                if (persona != null && stored.expiresAtEpochMillis > nowProvider()) {
                    drainPendingCleanups()
                    val guestUser = persona.toGuestUser()
                    userPreferencesRepository.setActiveUserId(guestUser.id)
                    userPreferencesRepository.setGuestSignedIn(true)
                    _authState.value = AuthState.Authenticated(guestUser, isGuest = true, stored.issuedAtEpochMillis)
                    cloudSyncManager.stopRealtimeSync()
                    return
                }
            }

            val firebaseUid = cloudAuthDataSource.currentUid
            if (firebaseUid.isNullOrBlank()) {
                drainPendingCleanups()
                sessionStorage.clearSession()
                userPreferencesRepository.setGuestSignedIn(false)
                userPreferencesRepository.setActiveUserId("")
                _authState.value = AuthState.Unauthenticated
                cloudSyncManager.stopRealtimeSync()
                return
            }

            drainPendingCleanups(excludeUid = firebaseUid)

            val localMirror = userRepository.getUserById(firebaseUid)
            val remoteProfile = runCatching { cloudUserDataSource?.getUserProfile(firebaseUid) }.getOrNull()
            val now = nowProvider()
            val resolvedUser = when {
                remoteProfile != null -> {
                    val user = User(
                        id = firebaseUid,
                        fullName = remoteProfile.fullName.ifBlank {
                            cloudAuthDataSource.currentDisplayName ?: "FindIt Member"
                        },
                        email = remoteProfile.email.ifBlank { cloudAuthDataSource.currentEmail.orEmpty() },
                        isGuest = false,
                        createdAtEpochMillis = remoteProfile.createdAtEpochMillis.takeIf { it > 0L } ?: now,
                        updatedAtEpochMillis = remoteProfile.updatedAtEpochMillis.takeIf { it > 0L } ?: now,
                    )
                    syncLocalUserMirror(user)
                    user
                }
                localMirror != null -> localMirror
                else -> {
                    val user = User(
                        id = firebaseUid,
                        fullName = cloudAuthDataSource.currentDisplayName?.takeIf { it.isNotBlank() } ?: "FindIt Member",
                        email = cloudAuthDataSource.currentEmail.orEmpty(),
                        isGuest = false,
                        createdAtEpochMillis = now,
                        updatedAtEpochMillis = now,
                    )
                    syncLocalUserMirror(user)
                    user
                }
            }

            persistCloudSession(resolvedUser, remoteProfile?.matchAlertsEnabled, now)
        }
    }

    override suspend fun register(
        fullName: String,
        email: String,
        password: String,
        confirmPassword: String,
    ): Result<User> {
        if (!isCloudEnabled() || cloudAuthDataSource == null) {
            return localAuthService.register(fullName, email, password, confirmPassword).also {
                _authState.value = localAuthService.authState.value
            }
        }

        AuthValidator.validateFullName(fullName)?.let { return Result.failure(IllegalArgumentException(it)) }
        AuthValidator.validateEmail(email)?.let { return Result.failure(IllegalArgumentException(it)) }
        AuthValidator.validateNewPassword(password)?.let { return Result.failure(IllegalArgumentException(it)) }
        AuthValidator.validateConfirmPassword(password, confirmPassword)?.let {
            return Result.failure(IllegalArgumentException(it))
        }

        val cleanName = AuthValidator.normalizeFullName(fullName)
        val cleanEmail = AuthValidator.normalizeEmail(email)

        return authMutex.withLock {
            val cloudResult = cloudAuthDataSource.registerWithEmail(cleanName, cleanEmail, password)
            val profile = cloudResult.getOrElse { return@withLock Result.failure(it) }

            val now = nowProvider()
            val normalizedProfile = profile.copy(
                createdAtEpochMillis = profile.createdAtEpochMillis.takeIf { it > 0L } ?: now,
                updatedAtEpochMillis = profile.updatedAtEpochMillis.takeIf { it > 0L } ?: now,
            )
            cloudUserDataSource?.upsertUserProfile(normalizedProfile)
            val domainUser = User(
                id = normalizedProfile.uid,
                fullName = normalizedProfile.fullName,
                email = normalizedProfile.email,
                isGuest = false,
                createdAtEpochMillis = normalizedProfile.createdAtEpochMillis,
                updatedAtEpochMillis = normalizedProfile.updatedAtEpochMillis,
            )
            migrateVerifiedLocalAccountIfPresent(cleanEmail, password, profile.uid)
            sessionStorage.setPendingCloudSignOut(false)
            sessionStorage.removePendingCleanupUserId(profile.uid)
            drainPendingCleanups(excludeUid = profile.uid)
            syncLocalUserMirror(domainUser)
            persistCloudSession(domainUser, matchAlertsEnabled = true, now = now)
            Result.success(domainUser)
        }
    }

    override suspend fun login(email: String, password: String): Result<User> {
        if (!isCloudEnabled() || cloudAuthDataSource == null) {
            return localAuthService.login(email, password).also {
                _authState.value = localAuthService.authState.value
            }
        }

        AuthValidator.validateEmail(email)?.let { return Result.failure(IllegalArgumentException(it)) }
        AuthValidator.validateLoginPassword(password)?.let { return Result.failure(IllegalArgumentException(it)) }

        val cleanEmail = AuthValidator.normalizeEmail(email)

        return authMutex.withLock {
            val authProfile = cloudAuthDataSource.signInWithEmail(cleanEmail, password)
                .getOrElse { return@withLock Result.failure(it) }

            val remoteProfile = runCatching { cloudUserDataSource?.getUserProfile(authProfile.uid) }.getOrNull()
            val now = nowProvider()
            val finalProfile = remoteProfile ?: authProfile.also {
                cloudUserDataSource?.upsertUserProfile(it)
            }

            val domainUser = User(
                id = finalProfile.uid,
                fullName = finalProfile.fullName.ifBlank { authProfile.fullName },
                email = finalProfile.email.ifBlank { cleanEmail },
                isGuest = false,
                createdAtEpochMillis = finalProfile.createdAtEpochMillis.takeIf { it > 0L } ?: now,
                updatedAtEpochMillis = finalProfile.updatedAtEpochMillis.takeIf { it > 0L } ?: now,
            )
            migrateVerifiedLocalAccountIfPresent(cleanEmail, password, domainUser.id)
            sessionStorage.setPendingCloudSignOut(false)
            sessionStorage.removePendingCleanupUserId(domainUser.id)
            drainPendingCleanups(excludeUid = domainUser.id)
            syncLocalUserMirror(domainUser)
            persistCloudSession(domainUser, finalProfile.matchAlertsEnabled, now)
            Result.success(domainUser)
        }
    }

    override suspend fun continueAsGuest(): Result<User> {
        return authMutex.withLock {
            cloudSyncManager.stopRealtimeSync()
            if (isCloudEnabled()) {
                val signOutResult = runCatching { cloudAuthDataSource?.signOut() }
                sessionStorage.setPendingCloudSignOut(signOutResult.isFailure)
                drainPendingCleanups()
            }
            localAuthService.continueAsGuest().also {
                _authState.value = localAuthService.authState.value
                cloudSyncManager.startRealtimeSyncIfEligible(_authState.value)
            }
        }
    }

    override suspend fun switchDemoPersona(persona: DemoPersona): Result<User> {
        val current = _authState.value
        if (current !is AuthState.Authenticated || !current.isGuest) {
            return Result.failure(IllegalStateException("Demo persona switching is only available in Guest Demo mode."))
        }
        val guest = persona.toGuestUser()
        val now = nowProvider()
        sessionStorage.saveSession(
            SessionRecord(
                userId = guest.id,
                isGuest = true,
                issuedAtEpochMillis = now,
                expiresAtEpochMillis = now + DEFAULT_SESSION_TTL_MILLIS,
            ),
        )
        userPreferencesRepository.setActiveUserId(guest.id)
        userPreferencesRepository.setGuestSignedIn(true)
        _authState.value = AuthState.Authenticated(guest, isGuest = true, now)
        return Result.success(guest)
    }

    override suspend fun updateProfile(fullName: String, email: String): Result<User> {
        if (!isCloudEnabled() || cloudAuthDataSource == null) {
            return localAuthService.updateProfile(fullName, email).also {
                _authState.value = localAuthService.authState.value
            }
        }

        AuthValidator.validateFullName(fullName)?.let { return Result.failure(IllegalArgumentException(it)) }
        AuthValidator.validateEmail(email)?.let { return Result.failure(IllegalArgumentException(it)) }

        return authMutex.withLock {
            val current = _authState.value
            if (current !is AuthState.Authenticated || current.isGuest) {
                return@withLock Result.failure(IllegalStateException("Sign in with an account to edit profile."))
            }
            val cleanName = AuthValidator.normalizeFullName(fullName)
            val cleanEmail = current.user.email // Firebase Auth email remains authoritative unless re-verified
            cloudAuthDataSource.updateDisplayName(cleanName).getOrElse { return@withLock Result.failure(it) }

            val now = nowProvider()
            cloudUserDataSource?.upsertUserProfile(
                CloudUserProfile(
                    uid = current.user.id,
                    fullName = cleanName,
                    email = cleanEmail,
                    matchAlertsEnabled = userPreferencesRepository.isMatchAlertsEnabledForUser(current.user.id),
                    createdAtEpochMillis = current.user.createdAtEpochMillis,
                    updatedAtEpochMillis = now,
                ),
            )
            val updated = current.user.copy(fullName = cleanName, updatedAtEpochMillis = now)
            syncLocalUserMirror(updated)
            _authState.value = current.copy(user = updated)
            Result.success(updated)
        }
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmNewPassword: String,
    ): Result<Unit> {
        if (!isCloudEnabled() || cloudAuthDataSource == null) {
            return localAuthService.changePassword(currentPassword, newPassword, confirmNewPassword)
        }
        AuthValidator.validateLoginPassword(currentPassword)?.let {
            return Result.failure(IllegalArgumentException("Current password is required."))
        }
        AuthValidator.validateNewPassword(newPassword)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        AuthValidator.validateConfirmPassword(newPassword, confirmNewPassword)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        return cloudAuthDataSource.updatePassword(currentPassword, newPassword)
    }

    override suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        AuthValidator.validateEmail(email)?.let { return Result.failure(IllegalArgumentException(it)) }
        if (!isCloudEnabled() || cloudAuthDataSource == null) {
            return localAuthService.sendPasswordResetEmail(email)
        }
        return cloudAuthDataSource.sendPasswordResetEmail(AuthValidator.normalizeEmail(email))
    }

    override suspend fun logout() {
        authMutex.withLock {
            val activeAuth = _authState.value as? AuthState.Authenticated
            val activeUid = activeAuth?.takeIf { !it.isGuest }?.user?.id
            val isCloudAccount = isCloudEnabled() &&
                !activeUid.isNullOrBlank() &&
                DemoPersona.entries.none { it.userId == activeUid }

            if (isCloudAccount) {
                runCatching { cloudSyncManager.syncNow() }
                runCatching { cloudSyncManager.unregisterCurrentDeviceToken(activeUid!!) }
            }
            cloudSyncManager.stopRealtimeSync()

            if (isCloudAccount) {
                sessionStorage.addPendingCleanupUserId(activeUid!!)
            }
            if (isCloudEnabled()) {
                drainPendingCleanups()
                val signOutResult = runCatching { cloudAuthDataSource?.signOut() }
                sessionStorage.setPendingCloudSignOut(signOutResult.isFailure)
            }
            localAuthService.logout()
            sessionStorage.clearSession()
            userPreferencesRepository.setGuestSignedIn(false)
            userPreferencesRepository.setActiveUserId("")
            _authState.value = AuthState.Unauthenticated
        }
    }

    private suspend fun drainPendingCleanups(excludeUid: String? = null) {
        for (pendingUid in sessionStorage.getPendingCleanupUserIds()) {
            if (pendingUid == excludeUid) continue
            val succeeded = runCatching { cleanupHelper.cleanupAccountData(pendingUid) }.isSuccess
            if (succeeded) {
                sessionStorage.removePendingCleanupUserId(pendingUid)
            }
        }
    }

    /**
     * If a user previously created a Phase 5 local account with the same email AND proves ownership
     * with their local password, safely reassign their local reports/requests/notifications/matches
     * to their permanent Firebase UID so nothing is lost and no unverified data is ever attached.
     */
    private suspend fun migrateVerifiedLocalAccountIfPresent(
        normalizedEmail: String,
        plainPassword: String,
        firebaseUid: String,
    ) {
        val localCreds = userRepository.getCredentialsByEmail(normalizedEmail) ?: return
        val localId = localCreds.user.id
        if (localId == firebaseUid || localCreds.passwordHash.isBlank()) return

        val verified = withContext(computeDispatcher) {
            passwordHasher.verify(plainPassword, localCreds.passwordHash)
        }
        if (!verified) return

        runInTransaction {
            reportDao.reassignOwner(localId, firebaseUid)
            recoveryRequestDao.reassignRequester(localId, firebaseUid)
            recoveryRequestDao.reassignReporter(localId, firebaseUid)
            notificationDao.reassignRecipient(localId, firebaseUid)
            reportMatchDao.reassignLostOwner(localId, firebaseUid)
            reportMatchDao.reassignFoundOwner(localId, firebaseUid)
            userRepository.deleteUserById(localId)
        }
    }

    private suspend fun syncLocalUserMirror(user: User) {
        val existingById = userRepository.getUserById(user.id)
        if (existingById == null) {
            val conflicting = userRepository.getCredentialsByEmail(user.email)
            if (conflicting != null && conflicting.user.id != user.id) {
                // Keep unverified local records isolated under their old userId while freeing the email index.
                userRepository.reassignConflictingEmail(
                    userId = conflicting.user.id,
                    replacementEmail = "unverified.${conflicting.user.id}@local.invalid",
                    updatedAtEpochMillis = user.updatedAtEpochMillis,
                )
            }
            userRepository.createUser(user, passwordHash = "")
        } else {
            userRepository.updateProfile(
                userId = user.id,
                fullName = user.fullName,
                email = user.email,
                updatedAtEpochMillis = user.updatedAtEpochMillis,
            )
        }
    }

    private fun persistCloudSession(
        user: User,
        matchAlertsEnabled: Boolean?,
        now: Long,
    ) {
        sessionStorage.saveSession(
            SessionRecord(
                userId = user.id,
                isGuest = false,
                issuedAtEpochMillis = now,
                expiresAtEpochMillis = now + DEFAULT_SESSION_TTL_MILLIS,
            ),
        )
        userPreferencesRepository.setGuestSignedIn(false)
        userPreferencesRepository.setActiveUserId(user.id)
        if (matchAlertsEnabled != null) {
            userPreferencesRepository.setPushAlertsEnabled(matchAlertsEnabled)
        }
        val state = AuthState.Authenticated(user, isGuest = false, now)
        _authState.value = state
        cloudSyncManager.startRealtimeSyncIfEligible(state)
    }

    private companion object {
        const val DEFAULT_SESSION_TTL_MILLIS = 30L * 24L * 60L * 60L * 1000L
    }
}
