package com.findit.app.data.service

import com.findit.app.data.repository.UserRepositoryImpl
import com.findit.app.data.security.BCryptPasswordHasher
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.GUEST_DEMO_USER_ID
import com.findit.app.domain.model.UserPreferences
import com.findit.app.domain.repository.SessionRecord
import com.findit.app.fakes.FakeSessionStorage
import com.findit.app.fakes.FakeUserDao
import com.findit.app.fakes.FakeUserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuthServiceImplTest {

    private lateinit var userDao: FakeUserDao
    private lateinit var userRepository: UserRepositoryImpl
    private lateinit var passwordHasher: BCryptPasswordHasher
    private lateinit var sessionStorage: FakeSessionStorage
    private lateinit var prefsRepository: FakeUserPreferencesRepository
    private lateinit var authService: AuthServiceImpl

    private var clock = 1_000_000L
    private var nextUid = 1

    @Before
    fun setup() {
        userDao = FakeUserDao()
        userRepository = UserRepositoryImpl(userDao)
        passwordHasher = BCryptPasswordHasher(cost = 4) // Fast cost for unit tests; production uses default 12
        sessionStorage = FakeSessionStorage()
        prefsRepository = FakeUserPreferencesRepository(
            initial = UserPreferences(
                hasCompletedOnboarding = true,
                isGuestSignedIn = false,
                activeUserId = "",
            ),
        )
        authService = AuthServiceImpl(
            userRepository = userRepository,
            passwordHasher = passwordHasher,
            sessionStorage = sessionStorage,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = Dispatchers.Unconfined,
            nowProvider = { clock },
            idProvider = { "user_${nextUid++}" },
            sessionTtlMillis = 10_000L,
        )
    }

    @Test
    fun registrationHashesPasswordWithUniqueSaltCreatesSessionAndNormalizesEmail() = runTest {
        val result = authService.register(
            fullName = "  Sarah   Al-Mansoor ",
            email = " Sarah.Mansoor@Campus.EDU ",
            password = "Password123!",
            confirmPassword = "Password123!",
        )

        assertTrue(result.isSuccess)
        val user = result.getOrThrow()
        assertEquals("Sarah Al-Mansoor", user.fullName)
        assertEquals("sarah.mansoor@campus.edu", user.email)
        assertEquals("SA", user.initials)

        // Password is never stored in plain text and uses unique salted bcrypt hashes
        val storedEntity = userDao.storedEntityForEmail("sarah.mansoor@campus.edu")
        assertNotNull(storedEntity)
        assertNotEquals("Password123!", storedEntity?.passwordHash)
        assertTrue(storedEntity?.passwordHash?.startsWith("$2") == true)
        assertTrue(passwordHasher.verify("Password123!", storedEntity!!.passwordHash))

        val anotherHash = passwordHasher.hash("Password123!")
        assertNotEquals(storedEntity.passwordHash, anotherHash)

        // AuthState and session updated
        val state = authService.authState.value
        assertTrue(state is AuthState.Authenticated)
        assertEquals(user.id, (state as AuthState.Authenticated).user.id)
        assertFalse(state.isGuest)
        assertEquals(user.id, prefsRepository.preferences.value.activeUserId)
    }

    @Test
    fun registrationRejectsInvalidInputsWeakPasswordMismatchAndDuplicateEmail() = runTest {
        // Empty name
        assertTrue(authService.register("", "a@b.com", "Password123", "Password123").isFailure)
        // Invalid email
        assertTrue(authService.register("Alex Doe", "not-an-email", "Password123", "Password123").isFailure)
        // Weak password (too short / missing digits)
        assertTrue(authService.register("Alex Doe", "alex@b.com", "short1", "short1").isFailure)
        assertTrue(authService.register("Alex Doe", "alex@b.com", "allletters", "allletters").isFailure)
        // Password mismatch
        assertTrue(authService.register("Alex Doe", "alex@b.com", "Password123", "Password124").isFailure)

        // Valid registration
        assertTrue(authService.register("Alex Doe", "alex@campus.edu", "Password123", "Password123").isSuccess)

        // Duplicate email (case-insensitive)
        val duplicate = authService.register("Alex Two", "ALEX@campus.edu", "Password123", "Password123")
        assertTrue(duplicate.isFailure)
        assertTrue(duplicate.exceptionOrNull()?.message?.contains("already exists", ignoreCase = true) == true)
    }

    @Test
    fun loginAndLogoutVerifyCredentialsAndClearSession() = runTest {
        val registered = authService.register("Liam Chen", "liam@campus.edu", "SecurePass9", "SecurePass9").getOrThrow()
        authService.logout()

        assertTrue(authService.authState.value is AuthState.Unauthenticated)
        assertNull(sessionStorage.currentSession)
        assertEquals("", prefsRepository.preferences.value.activeUserId)

        // Wrong password fails
        val wrongPassword = authService.login("liam@campus.edu", "WrongPass9")
        assertTrue(wrongPassword.isFailure)
        assertTrue(authService.authState.value is AuthState.Unauthenticated)

        // Unknown email fails
        val unknownEmail = authService.login("nobody@campus.edu", "SecurePass9")
        assertTrue(unknownEmail.isFailure)

        // Correct credentials succeed
        val loginResult = authService.login("LIAM@campus.edu", "SecurePass9")
        assertTrue(loginResult.isSuccess)
        assertEquals(registered.id, loginResult.getOrThrow().id)
        assertTrue(authService.authState.value is AuthState.Authenticated)
    }

    @Test
    fun sessionRestorationHandlesValidExpiredMissingAndLegacyGuestSessions() = runTest {
        val registered = authService.register("Nora Patel", "nora@campus.edu", "StrongPass1!", "StrongPass1!").getOrThrow()

        // Valid session restores user
        val freshService = AuthServiceImpl(
            userRepository = userRepository,
            passwordHasher = passwordHasher,
            sessionStorage = sessionStorage,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = Dispatchers.Unconfined,
            nowProvider = { clock + 5_000L },
        )
        freshService.restoreSession()
        val restored = freshService.authState.value as AuthState.Authenticated
        assertEquals(registered.id, restored.user.id)
        assertFalse(restored.isGuest)

        // Expired session clears gracefully
        val expiredService = AuthServiceImpl(
            userRepository = userRepository,
            passwordHasher = passwordHasher,
            sessionStorage = sessionStorage,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = Dispatchers.Unconfined,
            nowProvider = { clock + 20_000L },
        )
        expiredService.restoreSession()
        assertTrue(expiredService.authState.value is AuthState.Unauthenticated)
        assertNull(sessionStorage.currentSession)

        // Missing user in database clears corrupt session gracefully
        sessionStorage.saveSession(
            SessionRecord(
                userId = "deleted_user_id",
                isGuest = false,
                issuedAtEpochMillis = clock,
                expiresAtEpochMillis = clock + 10_000L,
            ),
        )
        freshService.restoreSession()
        assertTrue(freshService.authState.value is AuthState.Unauthenticated)
        assertNull(sessionStorage.currentSession)

        // Legacy Phase 4 guest preference upgrades smoothly
        prefsRepository.setGuestSignedIn(true)
        prefsRepository.setActiveUserId(GUEST_DEMO_USER_ID)
        freshService.restoreSession()
        val guestRestored = freshService.authState.value as AuthState.Authenticated
        assertTrue(guestRestored.isGuest)
        assertEquals(GUEST_DEMO_USER_ID, guestRestored.user.id)
    }

    @Test
    fun profileUpdateChangePasswordAndErrorHandlingBehaveSafely() = runTest {
        authService.register("Maya Lin", "maya@campus.edu", "InitialPass1", "InitialPass1").getOrThrow()

        // Update profile succeeds and updates AuthState
        val updated = authService.updateProfile("Maya Lin-Wu", "maya.wu@campus.edu")
        assertTrue(updated.isSuccess)
        assertEquals("Maya Lin-Wu", updated.getOrThrow().fullName)
        assertEquals("maya.wu@campus.edu", (authService.authState.value as AuthState.Authenticated).user.email)

        // Change password rejects wrong current password
        assertTrue(authService.changePassword("WrongCurrent1", "NewStrongPass2", "NewStrongPass2").isFailure)

        // Change password succeeds with valid current password
        assertTrue(authService.changePassword("InitialPass1", "NewStrongPass2", "NewStrongPass2").isSuccess)
        authService.logout()
        assertTrue(authService.login("maya.wu@campus.edu", "InitialPass1").isFailure)
        assertTrue(authService.login("maya.wu@campus.edu", "NewStrongPass2").isSuccess)

        // Database error during registration is caught cleanly
        userDao.shouldThrowOnWrite = true
        val dbFailure = authService.register("Other User", "other@campus.edu", "Password123", "Password123")
        assertTrue(dbFailure.isFailure)

        // Storage error during session restore falls back to Unauthenticated
        sessionStorage.shouldThrowOnRead = true
        authService.restoreSession()
        assertTrue(authService.authState.value is AuthState.Unauthenticated)
    }
}
