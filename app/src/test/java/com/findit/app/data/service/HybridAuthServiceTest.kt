package com.findit.app.data.service

import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.data.local.entity.RecoveryRequestEntity
import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.data.local.entity.ReportMatchEntity
import com.findit.app.data.repository.MatchRepositoryImpl
import com.findit.app.data.repository.UserRepositoryImpl
import com.findit.app.data.security.BCryptPasswordHasher
import com.findit.app.data.sync.CloudSyncManager
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.GUEST_DEMO_USER_ID
import com.findit.app.domain.model.UserPreferences
import com.findit.app.fakes.FakeCloudAuthDataSource
import com.findit.app.fakes.FakeCloudImageStorageService
import com.findit.app.fakes.FakeCloudMatchPreferenceDataSource
import com.findit.app.fakes.FakeCloudNotificationDataSource
import com.findit.app.fakes.FakeCloudRecoveryRequestDataSource
import com.findit.app.fakes.FakeCloudReportDataSource
import com.findit.app.fakes.FakeCloudUserDataSource
import com.findit.app.fakes.FakeNetworkMonitor
import com.findit.app.fakes.FakeNotificationDao
import com.findit.app.fakes.FakeRecoveryRequestDao
import com.findit.app.fakes.FakeReportDao
import com.findit.app.fakes.FakeReportMatchDao
import com.findit.app.fakes.FakeSessionStorage
import com.findit.app.fakes.FakeSyncScheduler
import com.findit.app.fakes.FakeUserDao
import com.findit.app.fakes.FakeUserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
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
class HybridAuthServiceTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var syncScope: CoroutineScope

    private lateinit var userDao: FakeUserDao
    private lateinit var userRepository: UserRepositoryImpl
    private lateinit var passwordHasher: BCryptPasswordHasher
    private lateinit var sessionStorage: FakeSessionStorage
    private lateinit var prefsRepository: FakeUserPreferencesRepository
    private lateinit var reportDao: FakeReportDao
    private lateinit var recoveryDao: FakeRecoveryRequestDao
    private lateinit var notificationDao: FakeNotificationDao
    private lateinit var matchDao: FakeReportMatchDao
    private lateinit var cloudAuth: FakeCloudAuthDataSource
    private lateinit var cloudUsers: FakeCloudUserDataSource
    private lateinit var localAuth: AuthServiceImpl
    private lateinit var syncManager: CloudSyncManager
    private lateinit var hybridAuth: HybridAuthService

    private var cloudEnabled = true
    private var clock = 500_000L

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        syncScope = CoroutineScope(SupervisorJob() + testDispatcher)

        userDao = FakeUserDao()
        userRepository = UserRepositoryImpl(userDao)
        passwordHasher = BCryptPasswordHasher(cost = 4)
        sessionStorage = FakeSessionStorage()
        prefsRepository = FakeUserPreferencesRepository(
            initial = UserPreferences(hasCompletedOnboarding = true, isGuestSignedIn = false, activeUserId = ""),
        )
        reportDao = FakeReportDao()
        recoveryDao = FakeRecoveryRequestDao()
        notificationDao = FakeNotificationDao()
        matchDao = FakeReportMatchDao()
        cloudAuth = FakeCloudAuthDataSource()
        cloudUsers = FakeCloudUserDataSource()

        localAuth = AuthServiceImpl(
            userRepository = userRepository,
            passwordHasher = passwordHasher,
            sessionStorage = sessionStorage,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
            nowProvider = { clock++ },
            idProvider = { "local_user_1" },
        )

        val matchRepo = MatchRepositoryImpl(
            reportMatchDao = matchDao,
            reportDao = reportDao,
            notificationDao = notificationDao,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
            nowProvider = { clock++ },
        )

        syncManager = CloudSyncManager(
            isCloudEnabled = { cloudEnabled },
            currentAuthProvider = { hybridAuth.authState.value },
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            matchRepository = matchRepo,
            userPreferencesRepository = prefsRepository,
            cloudReportDataSource = FakeCloudReportDataSource { cloudAuth.currentUid },
            cloudRecoveryRequestDataSource = FakeCloudRecoveryRequestDataSource { cloudAuth.currentUid },
            cloudNotificationDataSource = FakeCloudNotificationDataSource { cloudAuth.currentUid },
            cloudUserDataSource = cloudUsers,
            cloudMatchPreferenceDataSource = FakeCloudMatchPreferenceDataSource(),
            cloudImageStorageService = FakeCloudImageStorageService(),
            networkMonitor = FakeNetworkMonitor(true),
            syncScheduler = FakeSyncScheduler(),
            deviceIdProvider = { "device_test" },
            nowProvider = { clock++ },
            scope = syncScope,
        )

        hybridAuth = HybridAuthService(
            isCloudEnabled = { cloudEnabled },
            localAuthService = localAuth,
            cloudAuthDataSource = cloudAuth,
            cloudUserDataSource = cloudUsers,
            userRepository = userRepository,
            passwordHasher = passwordHasher,
            sessionStorage = sessionStorage,
            userPreferencesRepository = prefsRepository,
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            cloudSyncManager = syncManager,
            computeDispatcher = testDispatcher,
            nowProvider = { clock++ },
        )
    }

    @After
    fun tearDown() {
        syncScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun firebaseRegistrationCreatesProfileRestoresSessionAndPreventsDuplicateEmail() = runTest(testDispatcher) {
        val regResult = hybridAuth.register(
            fullName = "Alice Johnson",
            email = "Alice@Campus.edu",
            password = "Password1",
            confirmPassword = "Password1",
        )
        assertTrue(regResult.isSuccess)
        val user = regResult.getOrThrow()
        assertEquals("alice@campus.edu", user.email)
        assertFalse(user.isGuest)
        assertNotNull(cloudUsers.getUserProfile(user.id))

        val duplicate = hybridAuth.register(
            fullName = "Alice Clone",
            email = "alice@campus.edu",
            password = "Password1",
            confirmPassword = "Password1",
        )
        assertTrue(duplicate.isFailure)

        // App restart restores active Firebase session without losing UID
        hybridAuth.restoreSession()
        val restored = hybridAuth.authState.value as AuthState.Authenticated
        assertEquals(user.id, restored.user.id)
        assertFalse(restored.isGuest)
    }

    @Test
    fun loginErrorsPasswordResetAndLogoutCleanupBehaveSafely() = runTest(testDispatcher) {
        cloudAuth.seedAccount(
            uid = "fb_uid_99",
            fullName = "Samir Patel",
            email = "samir@campus.edu",
            password = "Password1",
        )

        val badLogin = hybridAuth.login("samir@campus.edu", "WrongPass9")
        assertTrue(badLogin.isFailure)
        assertTrue(hybridAuth.authState.value !is AuthState.Authenticated)

        val okLogin = hybridAuth.login("samir@campus.edu", "Password1")
        assertTrue(okLogin.isSuccess)
        cloudUsers.registerDeviceToken("fb_uid_99", "device_test", "fcm_tok_1", 1_000L)

        val badReset = hybridAuth.sendPasswordResetEmail("not-an-email")
        assertTrue(badReset.isFailure)
        val goodReset = hybridAuth.sendPasswordResetEmail("samir@campus.edu")
        assertTrue(goodReset.isSuccess)
        assertEquals(listOf("samir@campus.edu"), cloudAuth.passwordResetRequests)

        hybridAuth.logout()
        assertEquals(AuthState.Unauthenticated, hybridAuth.authState.value)
        assertNull(cloudUsers.deviceTokens["fb_uid_99" to "device_test"])
        assertNull(sessionStorage.readSession())
    }

    @Test
    fun verifiedLocalAccountTransfersRecordsOnFirstFirebaseSignIn() = runTest(testDispatcher) {
        cloudEnabled = false
        val localReg = hybridAuth.register(
            fullName = "Maya Lin",
            email = "maya@campus.edu",
            password = "Password1",
            confirmPassword = "Password1",
        ).getOrThrow()
        assertEquals("local_user_1", localReg.id)

        val reportId = reportDao.insert(
            ReportEntity(
                title = "Silver MacBook",
                description = "14 inch",
                category = "ELECTRONICS",
                kind = "LOST",
                status = "OPEN",
                location = "Lab",
                eventDateEpochMillis = 1_000L,
                identifyingCharacteristics = null,
                imageUri = null,
                reward = null,
                ownerId = localReg.id,
                reportedAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_000L,
            ),
        )
        recoveryDao.insert(
            RecoveryRequestEntity(
                itemId = reportId,
                requesterId = localReg.id,
                reporterId = "other_user",
                message = "Mine",
                privateVerificationDetails = "Sticker",
                additionalNote = null,
                status = "PENDING",
                reporterConfirmedRecovery = false,
                requesterAcknowledgedRecovery = false,
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_000L,
            ),
        )
        notificationDao.insert(
            NotificationEntity(
                recipientId = localReg.id,
                relatedReportId = reportId,
                relatedRequestId = null,
                relatedMatchId = null,
                destination = null,
                eventKey = "ev_1",
                type = "SYSTEM",
                title = "Saved",
                message = "Local",
                isUnread = true,
                createdAtEpochMillis = 1_000L,
            ),
        )
        matchDao.insert(
            ReportMatchEntity(
                lostReportId = reportId,
                foundReportId = 99L,
                lostOwnerId = localReg.id,
                foundOwnerId = "other_user",
                score = 80,
                matchLevel = "STRONG",
                reasonsText = "Title match",
                createdAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_000L,
            ),
        )

        cloudEnabled = true
        cloudAuth.seedAccount(
            uid = "fb_maya_uid",
            fullName = "Maya Lin",
            email = "maya@campus.edu",
            password = "Password1",
        )
        val cloudLogin = hybridAuth.login("maya@campus.edu", "Password1")
        assertTrue(cloudLogin.isSuccess)

        assertEquals("fb_maya_uid", reportDao.getById(reportId)?.ownerId)
        assertNull(userRepository.getUserById("local_user_1"))
        assertNotNull(userRepository.getUserById("fb_maya_uid"))
    }

    @Test
    fun unverifiedLocalAccountDoesNotAttachDataToFirebaseAccount() = runTest(testDispatcher) {
        cloudEnabled = false
        val localReg = hybridAuth.register(
            fullName = "Local Owner",
            email = "shared@campus.edu",
            password = "LocalOnlyPassword1",
            confirmPassword = "LocalOnlyPassword1",
        ).getOrThrow()

        val reportId = reportDao.insert(
            ReportEntity(
                title = "Private Keys",
                description = "Brass ring",
                category = "KEYS",
                kind = "LOST",
                status = "OPEN",
                location = "Dorm",
                eventDateEpochMillis = 1_000L,
                identifyingCharacteristics = null,
                imageUri = null,
                reward = null,
                ownerId = localReg.id,
                reportedAtEpochMillis = 1_000L,
                updatedAtEpochMillis = 1_000L,
            ),
        )

        cloudEnabled = true
        cloudAuth.seedAccount(
            uid = "fb_other_uid",
            fullName = "Cloud Owner",
            email = "shared@campus.edu",
            password = "CloudPassword9",
        )

        val loginResult = hybridAuth.login("shared@campus.edu", "CloudPassword9")
        assertTrue(loginResult.isSuccess)

        // Security assertion: local report ownerId MUST remain local_user_1 and never attach unverified data.
        assertEquals(localReg.id, reportDao.getById(reportId)?.ownerId)
        assertNotNull(userRepository.getUserById("fb_other_uid"))
    }

    @Test
    fun guestDemoRemainsAvailableWithoutFirebaseAndDoesNotRegisterCloudProfile() = runTest(testDispatcher) {
        val guestResult = hybridAuth.continueAsGuest()
        assertTrue(guestResult.isSuccess)
        val guest = guestResult.getOrThrow()
        assertEquals(GUEST_DEMO_USER_ID, guest.id)
        assertTrue(guest.isGuest)
        val state = hybridAuth.authState.value as AuthState.Authenticated
        assertTrue(state.isGuest)
        assertNull(cloudUsers.getUserProfile(guest.id))
    }
}
