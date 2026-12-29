package com.findit.app.presentation.auth

import com.findit.app.data.repository.NotificationRepositoryImpl
import com.findit.app.data.repository.RecoveryRequestRepositoryImpl
import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.data.repository.UserRepositoryImpl
import com.findit.app.data.security.BCryptPasswordHasher
import com.findit.app.data.service.AuthServiceImpl
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.PasswordStrength
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.UserPreferences
import com.findit.app.fakes.FakeNotificationDao
import com.findit.app.fakes.FakeRecoveryRequestDao
import com.findit.app.fakes.FakeReportDao
import com.findit.app.fakes.FakeSessionStorage
import com.findit.app.fakes.FakeUserDao
import com.findit.app.fakes.FakeUserPreferencesRepository
import com.findit.app.presentation.profile.ProfileViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelsTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var userDao: FakeUserDao
    private lateinit var reportDao: FakeReportDao
    private lateinit var recoveryDao: FakeRecoveryRequestDao
    private lateinit var notificationDao: FakeNotificationDao
    private lateinit var prefsRepository: FakeUserPreferencesRepository
    private lateinit var authService: AuthServiceImpl
    private lateinit var reportRepository: ReportRepositoryImpl
    private lateinit var recoveryRepository: RecoveryRequestRepositoryImpl

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        userDao = FakeUserDao()
        reportDao = FakeReportDao()
        recoveryDao = FakeRecoveryRequestDao()
        notificationDao = FakeNotificationDao()
        prefsRepository = FakeUserPreferencesRepository(
            initial = UserPreferences(
                hasCompletedOnboarding = true,
                isGuestSignedIn = false,
                activeUserId = "",
            ),
        )
        authService = AuthServiceImpl(
            userRepository = UserRepositoryImpl(userDao),
            passwordHasher = BCryptPasswordHasher(cost = 4),
            sessionStorage = FakeSessionStorage(),
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
        )
        reportRepository = ReportRepositoryImpl(reportDao)
        recoveryRepository = RecoveryRequestRepositoryImpl(recoveryDao, reportDao, notificationDao)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun registerViewModelValidatesFieldsEvaluatesStrengthAndPreventsDuplicateSubmit() = runTest {
        val registerVm = RegisterViewModel(authService)

        // Empty submission populates all field errors
        registerVm.submit()
        assertNotNull(registerVm.uiState.value.fullNameError)
        assertNotNull(registerVm.uiState.value.emailError)
        assertNotNull(registerVm.uiState.value.passwordError)
        assertNotNull(registerVm.uiState.value.confirmPasswordError)
        assertFalse(registerVm.uiState.value.isSuccess)

        // Password strength updates live
        registerVm.onPasswordChange("abc")
        assertEquals(PasswordStrength.WEAK, registerVm.uiState.value.passwordStrength.strength)

        registerVm.onPasswordChange("password1")
        assertEquals(PasswordStrength.FAIR, registerVm.uiState.value.passwordStrength.strength)

        registerVm.onPasswordChange("StrongPass1!")
        assertEquals(PasswordStrength.STRONG, registerVm.uiState.value.passwordStrength.strength)

        // Mismatch shows error
        registerVm.onFullNameChange("Tariq Hassan")
        registerVm.onEmailChange("tariq@campus.edu")
        registerVm.onConfirmPasswordChange("Different1!")
        registerVm.submit()
        assertNotNull(registerVm.uiState.value.confirmPasswordError)

        // Valid submission succeeds
        registerVm.onConfirmPasswordChange("StrongPass1!")
        registerVm.submit()
        // Calling submit while in-flight is ignored
        assertTrue(registerVm.uiState.value.isSubmitting)
        registerVm.submit()
        advanceUntilIdle()

        assertTrue(registerVm.uiState.value.isSuccess)
        assertEquals("", registerVm.uiState.value.password)
        assertTrue(authService.authState.value is AuthState.Authenticated)
    }

    @Test
    fun loginViewModelValidatesInputsShowsInvalidCredentialErrorAndSucceeds() = runTest {
        authService.register("Dana Cole", "dana@campus.edu", "ValidPass1!", "ValidPass1!")
        authService.logout()

        val loginVm = LoginViewModel(authService)

        // Empty fields show inline errors
        loginVm.submit()
        assertNotNull(loginVm.uiState.value.emailError)
        assertNotNull(loginVm.uiState.value.passwordError)

        // Invalid email shows error
        loginVm.onEmailChange("bad-email")
        loginVm.onPasswordChange("ValidPass1!")
        loginVm.submit()
        assertNotNull(loginVm.uiState.value.emailError)

        // Wrong password shows submit error
        loginVm.onEmailChange("dana@campus.edu")
        loginVm.onPasswordChange("WrongPass1!")
        loginVm.submit()
        advanceUntilIdle()
        assertFalse(loginVm.uiState.value.isSuccess)
        assertNotNull(loginVm.uiState.value.submitError)

        // Correct password succeeds
        loginVm.onPasswordChange("ValidPass1!")
        loginVm.submit()
        advanceUntilIdle()
        assertTrue(loginVm.uiState.value.isSuccess)
        assertNull(loginVm.uiState.value.submitError)
    }

    @Test
    fun profileViewModelReflectsUserStatsEditsProfileChangesPasswordAndLogsOut() = runTest {
        val user = authService.register("Elena Rostova", "elena@campus.edu", "PassWord99", "PassWord99").getOrThrow()
        reportRepository.addReport(
            Report(
                title = "Blue Umbrella",
                description = "Left in lecture hall B",
                category = ItemCategory.ACCESSORIES,
                kind = ReportKind.LOST,
                location = "Hall B",
                eventDateEpochMillis = 1_000L,
                ownerId = user.id,
                reportedAtEpochMillis = 1_000L,
            ),
        )
        reportRepository.addReport(
            Report(
                title = "Red Water Bottle",
                description = "Found outside library",
                category = ItemCategory.OTHER,
                kind = ReportKind.FOUND,
                location = "Library",
                eventDateEpochMillis = 2_000L,
                ownerId = user.id,
                reportedAtEpochMillis = 2_000L,
            ),
        )

        val profileVm = ProfileViewModel(
            reportRepository = reportRepository,
            recoveryRequestRepository = recoveryRepository,
            userPreferencesRepository = prefsRepository,
            authService = authService,
        )
        val job = launch { profileVm.uiState.collect() }
        advanceUntilIdle()

        assertEquals("Elena Rostova", profileVm.uiState.value.fullName)
        assertEquals("elena@campus.edu", profileVm.uiState.value.email)
        assertEquals("ER", profileVm.uiState.value.initials)
        assertEquals(2, profileVm.uiState.value.totalCount)
        assertEquals(1, profileVm.uiState.value.lostCount)
        assertEquals(1, profileVm.uiState.value.foundCount)
        assertFalse(profileVm.uiState.value.isGuestDemo)

        // Edit profile
        profileVm.openEditProfileDialog()
        profileVm.onEditFullNameChange("Elena V. Rostova")
        profileVm.saveProfile()
        advanceUntilIdle()
        assertEquals("Elena V. Rostova", profileVm.uiState.value.fullName)
        assertFalse(profileVm.uiState.value.isEditProfileOpen)

        // Change password
        profileVm.openChangePasswordDialog()
        profileVm.onCurrentPasswordChange("PassWord99")
        profileVm.onNewPasswordChange("NewPassWord22!")
        profileVm.onConfirmNewPasswordChange("NewPassWord22!")
        profileVm.submitChangePassword()
        advanceUntilIdle()
        assertFalse(profileVm.uiState.value.isChangePasswordOpen)

        // Logout clears AuthState
        profileVm.logout()
        advanceUntilIdle()
        assertTrue(authService.authState.value is AuthState.Unauthenticated)

        job.cancel()
    }
}
