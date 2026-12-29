package com.findit.app.presentation

import com.findit.app.data.repository.MatchRepositoryImpl
import com.findit.app.data.repository.NotificationRepositoryImpl
import com.findit.app.data.repository.RecoveryRequestRepositoryImpl
import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.data.repository.UserRepositoryImpl
import com.findit.app.data.security.BCryptPasswordHasher
import com.findit.app.data.service.AuthServiceImpl
import com.findit.app.data.service.HybridAuthService
import com.findit.app.data.sync.CloudSyncManager
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.GUEST_DEMO_USER_ID
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.NotificationType
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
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
import com.findit.app.fakes.FakeReportImageStorage
import com.findit.app.fakes.FakeReportMatchDao
import com.findit.app.fakes.FakeSessionStorage
import com.findit.app.fakes.FakeSyncScheduler
import com.findit.app.fakes.FakeUserDao
import com.findit.app.fakes.FakeUserPreferencesRepository
import com.findit.app.presentation.explore.ExploreViewModel
import com.findit.app.presentation.matches.PotentialMatchesViewModel
import com.findit.app.presentation.notifications.NotificationClickResult
import com.findit.app.presentation.notifications.NotificationsViewModel
import com.findit.app.presentation.recovery.detail.RecoveryRequestDetailViewModel
import com.findit.app.presentation.recovery.form.RecoveryRequestFormViewModel
import com.findit.app.presentation.reportform.ReportFormViewModel
import com.findit.app.presentation.reports.MyReportsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * End-to-end Phase 8 verification suite covering:
 * - Two-device cloud synchronization across separate Room databases sharing a Firebase backend
 * - Journeys A–E (Lost Item, Found Item + Smart Matching, Two-Party Recovery, Notifications, Guest Demo Isolation)
 * - Restart/session restoration with pending offline sync and recipient-scoped notification authorization
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Phase8EndToEndAuditTest {

    private val testDispatcher = StandardTestDispatcher()

    private class SharedCloudBackend {
        val cloudAuth = FakeCloudAuthDataSource()
        val cloudUsers = FakeCloudUserDataSource()
        val cloudReports = FakeCloudReportDataSource { cloudAuth.currentUid }
        val cloudRequests = FakeCloudRecoveryRequestDataSource { cloudAuth.currentUid }
        val cloudNotifications = FakeCloudNotificationDataSource { cloudAuth.currentUid }
        val cloudMatchPrefs = FakeCloudMatchPreferenceDataSource()
        val cloudImages = FakeCloudImageStorageService()
    }

    private inner class DeviceEnv(
        private val backend: SharedCloudBackend,
        initialOnline: Boolean = true,
    ) {
        val scope = CoroutineScope(SupervisorJob() + testDispatcher)
        val userDao = FakeUserDao()
        val reportDao = FakeReportDao()
        val recoveryDao = FakeRecoveryRequestDao()
        val notificationDao = FakeNotificationDao()
        val matchDao = FakeReportMatchDao()
        val sessionStorage = FakeSessionStorage()
        val prefsRepository = FakeUserPreferencesRepository(
            initial = UserPreferences(hasCompletedOnboarding = true, isGuestSignedIn = false, activeUserId = ""),
        )
        val userRepository = UserRepositoryImpl(userDao)
        val reportRepository = ReportRepositoryImpl(reportDao, recoveryDao, notificationDao)
        val recoveryRepository = RecoveryRequestRepositoryImpl(recoveryDao, reportDao, notificationDao, matchDao)
        val notificationRepository = NotificationRepositoryImpl(notificationDao)
        val matchRepository = MatchRepositoryImpl(
            reportMatchDao = matchDao,
            reportDao = reportDao,
            notificationDao = notificationDao,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
        )
        val imageStorage = FakeReportImageStorage()
        val networkMonitor = FakeNetworkMonitor(initialOnline)
        val syncScheduler = FakeSyncScheduler()
        val passwordHasher = BCryptPasswordHasher(cost = 4)
        val localAuth = AuthServiceImpl(
            userRepository = userRepository,
            passwordHasher = passwordHasher,
            sessionStorage = sessionStorage,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
        )
        lateinit var hybridAuth: HybridAuthService
        val syncManager: CloudSyncManager = CloudSyncManager(
            isCloudEnabled = { true },
            currentAuthProvider = { hybridAuth.authState.value },
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            matchRepository = matchRepository,
            userPreferencesRepository = prefsRepository,
            cloudReportDataSource = backend.cloudReports,
            cloudRecoveryRequestDataSource = backend.cloudRequests,
            cloudNotificationDataSource = backend.cloudNotifications,
            cloudUserDataSource = backend.cloudUsers,
            cloudMatchPreferenceDataSource = backend.cloudMatchPrefs,
            cloudImageStorageService = backend.cloudImages,
            networkMonitor = networkMonitor,
            syncScheduler = syncScheduler,
            deviceIdProvider = { "device_test" },
            scope = scope,
        )

        init {
            hybridAuth = HybridAuthService(
                isCloudEnabled = { true },
                localAuthService = localAuth,
                cloudAuthDataSource = backend.cloudAuth,
                cloudUserDataSource = backend.cloudUsers,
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
            )
        }

        fun close() {
            scope.cancel()
        }
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun journeysABCDWorkEndToEndAcrossTwoDevicesAndAvoidDuplicateNotifications() = runTest(testDispatcher) {
        val backend = SharedCloudBackend()
        val deviceA = DeviceEnv(backend)
        val deviceB = DeviceEnv(backend)

        try {
            // Journey A: User A registers on Device A, creates Lost report with photo, edits it, views in My Reports
            val userA = deviceA.hybridAuth.register("Alice Walker", "alice@univ.edu", "SecurePass1!", "SecurePass1!").getOrThrow()
            val createLostVm = ReportFormViewModel(
                initialKind = ReportKind.LOST,
                editReportId = null,
                reportRepository = deviceA.reportRepository,
                reportImageStorage = deviceA.imageStorage,
                userPreferencesRepository = deviceA.prefsRepository,
                matchRepository = deviceA.matchRepository,
                syncCoordinator = deviceA.syncManager,
            )
            createLostVm.onTitleChange("Black Dell XPS Laptop")
            createLostVm.onCategoryChange(ItemCategory.ELECTRONICS)
            createLostVm.onDescriptionChange("13-inch silver and black laptop inside dark felt sleeve.")
            createLostVm.onLocationChange("Science Library Floor 2")
            createLostVm.onCharacteristicsChange("Green campus sticker on corner")
            createLostVm.onImageSelected("content://gallery/laptop.jpg")
            createLostVm.submit()
            advanceUntilIdle()
            assertNotNull(createLostVm.uiState.value.submissionSuccessMessage)

            val myReportsVmA = MyReportsViewModel(deviceA.reportRepository, deviceA.prefsRepository, deviceA.matchRepository, deviceA.syncManager)
            val myReportsJobA = launch { myReportsVmA.uiState.collect() }
            advanceUntilIdle()
            assertEquals(1, myReportsVmA.uiState.value.lostReports.size)
            val lostReportIdA = myReportsVmA.uiState.value.lostReports.first().id

            // Edit report on Device A
            val editVm = ReportFormViewModel(
                initialKind = ReportKind.LOST,
                editReportId = lostReportIdA,
                reportRepository = deviceA.reportRepository,
                reportImageStorage = deviceA.imageStorage,
                userPreferencesRepository = deviceA.prefsRepository,
                matchRepository = deviceA.matchRepository,
                syncCoordinator = deviceA.syncManager,
            )
            advanceUntilIdle()
            editVm.onLocationChange("Science Library Study Pod 4")
            editVm.submit()
            advanceUntilIdle()
            assertTrue(deviceA.syncManager.syncNow().isSuccess)

            // Journey B: User B registers on Device B, pulls User A's report, posts matching Found report
            val userB = deviceB.hybridAuth.register("Ben Carter", "ben@univ.edu", "SecurePass2!", "SecurePass2!").getOrThrow()
            deviceB.syncManager.syncNow().getOrThrow()

            // Verify Explore search on Device B finds by location too
            val exploreVmB = ExploreViewModel(deviceB.reportRepository)
            val exploreJobB = launch { exploreVmB.uiState.collect() }
            exploreVmB.onSearchQueryChange("Study Pod 4")
            advanceUntilIdle()
            assertEquals(1, exploreVmB.uiState.value.items.size)

            val createFoundVm = ReportFormViewModel(
                initialKind = ReportKind.FOUND,
                editReportId = null,
                reportRepository = deviceB.reportRepository,
                reportImageStorage = deviceB.imageStorage,
                userPreferencesRepository = deviceB.prefsRepository,
                matchRepository = deviceB.matchRepository,
                syncCoordinator = deviceB.syncManager,
            )
            createFoundVm.onTitleChange("Dell XPS Laptop Black")
            createFoundVm.onCategoryChange(ItemCategory.ELECTRONICS)
            createFoundVm.onDescriptionChange("Found 13-inch laptop in dark felt sleeve at study pod.")
            createFoundVm.onLocationChange("Science Library")
            createFoundVm.onCharacteristicsChange("Green campus sticker")
            createFoundVm.submit()
            advanceUntilIdle()
            deviceB.syncManager.syncNow().getOrThrow()

            // Device A syncs as Alice -> receives match suggestion & single deduplicated POTENTIAL_MATCH notification
            backend.cloudAuth.activeAccount = FakeCloudAuthDataSource.Account(userA.id, userA.fullName, userA.email, "SecurePass1!")
            deviceA.syncManager.syncNow().getOrThrow()

            val matchesVmA = PotentialMatchesViewModel(
                highlightedMatchId = null,
                matchRepository = deviceA.matchRepository,
                recoveryRequestRepository = deviceA.recoveryRepository,
                userPreferencesRepository = deviceA.prefsRepository,
                syncCoordinator = deviceA.syncManager,
            )
            val notifsVmA = NotificationsViewModel(
                notificationRepository = deviceA.notificationRepository,
                userPreferencesRepository = deviceA.prefsRepository,
                reportRepository = deviceA.reportRepository,
                recoveryRequestRepository = deviceA.recoveryRepository,
                matchRepository = deviceA.matchRepository,
                syncCoordinator = deviceA.syncManager,
            )
            val clickEventsA = mutableListOf<NotificationClickResult>()
            val matchesJobA = launch { matchesVmA.uiState.collect() }
            val notifsJobA = launch { notifsVmA.uiState.collect() }
            val clicksJobA = launch { notifsVmA.clickEvents.collect { clickEventsA += it } }
            advanceUntilIdle()

            assertEquals(1, matchesVmA.uiState.value.items.size)
            val matchItem = matchesVmA.uiState.value.items.first()
            assertTrue(matchItem.match.score >= 70)
            assertTrue(matchItem.match.reasons.isNotEmpty())

            val matchNotifsA = notifsVmA.uiState.value.notifications.filter { it.type == NotificationType.POTENTIAL_MATCH }
            assertEquals(1, matchNotifsA.size) // Deduplicated across Device B push + Device A local recompute!

            // Journey D: Notification navigation & unread count & unauthorized read rejection
            assertEquals(1, notifsVmA.uiState.value.unreadCount)
            assertTrue(deviceA.notificationRepository.markAsReadForRecipient(matchNotifsA.first().id, userB.id).isFailure)
            notifsVmA.onNotificationClicked(matchNotifsA.first())
            advanceUntilIdle()
            assertEquals(0, notifsVmA.uiState.value.unreadCount)
            assertTrue(clickEventsA.lastOrNull() is NotificationClickResult.OpenPotentialMatches)

            // Journey C: User A submits recovery request on Found item -> User B approves & confirms -> User A acknowledges -> RESOLVED on both
            val recoveryFormVmA = RecoveryRequestFormViewModel(
                itemId = matchItem.counterpartReport.id,
                reportRepository = deviceA.reportRepository,
                recoveryRequestRepository = deviceA.recoveryRepository,
                userPreferencesRepository = deviceA.prefsRepository,
                syncCoordinator = deviceA.syncManager,
            )
            advanceUntilIdle()
            recoveryFormVmA.onExplanationChange("That is my Dell XPS 13 left at Study Pod 4.")
            recoveryFormVmA.onVerificationDetailsChange("Service tag ends 8821 and sticker is on bottom left.")
            recoveryFormVmA.submit()
            advanceUntilIdle()
            deviceA.syncManager.syncNow().getOrThrow()

            // Device B pulls request as Ben
            backend.cloudAuth.activeAccount = FakeCloudAuthDataSource.Account(userB.id, userB.fullName, userB.email, "SecurePass2!")
            deviceB.syncManager.syncNow().getOrThrow()
            val benReq = deviceB.recoveryRepository.observeIncomingRequests(userB.id).first().first()
            val detailVmB = RecoveryRequestDetailViewModel(
                requestId = benReq.request.id,
                recoveryRequestRepository = deviceB.recoveryRepository,
                userPreferencesRepository = deviceB.prefsRepository,
                userRepository = deviceB.userRepository,
                syncCoordinator = deviceB.syncManager,
            )
            val detailJobB = launch { detailVmB.uiState.collect() }
            advanceUntilIdle()
            detailVmB.approveRequest()
            advanceUntilIdle()
            detailVmB.confirmHandoverAsReporter()
            advanceUntilIdle()
            deviceB.syncManager.syncNow().getOrThrow()

            // Device A pulls APPROVED + reporterConfirmed, User A acknowledges -> COMPLETED
            backend.cloudAuth.activeAccount = FakeCloudAuthDataSource.Account(userA.id, userA.fullName, userA.email, "SecurePass1!")
            deviceA.syncManager.syncNow().getOrThrow()
            val aliceReq = deviceA.recoveryRepository.observeSubmittedRequests(userA.id).first().first()
            val detailVmA = RecoveryRequestDetailViewModel(
                requestId = aliceReq.request.id,
                recoveryRequestRepository = deviceA.recoveryRepository,
                userPreferencesRepository = deviceA.prefsRepository,
                userRepository = deviceA.userRepository,
                syncCoordinator = deviceA.syncManager,
            )
            val detailJobA = launch { detailVmA.uiState.collect() }
            advanceUntilIdle()
            detailVmA.acknowledgeRecoveryAsRequester()
            advanceUntilIdle()
            assertEquals(RecoveryRequestStatus.COMPLETED, detailVmA.uiState.value.detail?.request?.status)
            assertEquals(ReportStatus.RESOLVED, detailVmA.uiState.value.detail?.itemStatus)
            deviceA.syncManager.syncNow().getOrThrow()

            // Device B pulls COMPLETED -> Ben's Found report becomes RESOLVED locally AND in Firestore!
            backend.cloudAuth.activeAccount = FakeCloudAuthDataSource.Account(userB.id, userB.fullName, userB.email, "SecurePass2!")
            deviceB.syncManager.syncNow().getOrThrow()
            val benFoundReport = deviceB.reportRepository.observeReportsByOwner(userB.id).first().first()
            assertEquals(ReportStatus.RESOLVED, benFoundReport.status)
            assertEquals(ReportStatus.RESOLVED.name, backend.cloudReports.reports.value[benFoundReport.cloudId]?.status)
            assertTrue(
                deviceA.notificationRepository.observeNotifications(userA.id).first()
                    .any { it.type == NotificationType.ITEM_RECOVERED },
            )
            assertTrue(
                deviceB.notificationRepository.observeNotifications(userB.id).first()
                    .any { it.type == NotificationType.ITEM_RECOVERED },
            )

            myReportsJobA.cancel()
            exploreJobB.cancel()
            matchesJobA.cancel()
            notifsJobA.cancel()
            clicksJobA.cancel()
            detailJobA.cancel()
            detailJobB.cancel()
        } finally {
            deviceA.close()
            deviceB.close()
        }
    }

    @Test
    fun journeyEGuestDemoIsIsolatedFromFirebaseAndSupportsAppRestartPendingSync() = runTest(testDispatcher) {
        val backend = SharedCloudBackend()
        val device = DeviceEnv(backend, initialOnline = false)

        try {
            // Journey E: Guest Demo creates report, switches persona, submits claim, receives notifications
            device.hybridAuth.continueAsGuest().getOrThrow()
            val guestReportId = device.reportRepository.addReport(
                com.findit.app.domain.model.Report(
                    title = "Guest Umbrella",
                    description = "Yellow umbrella in guest demo",
                    category = ItemCategory.ACCESSORIES,
                    kind = ReportKind.LOST,
                    location = "Main Gate",
                    eventDateEpochMillis = 50_000L,
                    ownerId = GUEST_DEMO_USER_ID,
                    reportedAtEpochMillis = 50_000L,
                ),
            )
            device.hybridAuth.switchDemoPersona(DemoPersona.CAMPUS_FINDER).getOrThrow()
            device.recoveryRepository.submitRequest(
                itemId = guestReportId,
                requesterId = DemoPersona.CAMPUS_FINDER.userId,
                message = "I found a yellow umbrella at the main gate.",
                privateVerificationDetails = "Wooden handle with initial G.",
                additionalNote = null,
            ).getOrThrow()
            device.hybridAuth.logout()

            // Register a real user offline, create a report offline, then simulate app restart + reconnect
            device.networkMonitor.setOnline(true)
            val realUser = device.hybridAuth.register("Maya Reed", "maya@univ.edu", "StrongPass9!", "StrongPass9!").getOrThrow()
            device.networkMonitor.setOnline(false)
            device.reportRepository.addReport(
                com.findit.app.domain.model.Report(
                    title = "Offline Backpack",
                    description = "Created while offline before restart",
                    category = ItemCategory.BAGS,
                    kind = ReportKind.LOST,
                    location = "Dorm A",
                    eventDateEpochMillis = 60_000L,
                    ownerId = realUser.id,
                    reportedAtEpochMillis = 60_000L,
                ),
            )
            assertEquals(0, backend.cloudReports.reports.value.size)

            // Simulate process restart: restoreSession + reconnect + sync
            device.hybridAuth.restoreSession()
            assertEquals(AuthState.Authenticated(realUser, isGuest = false, sessionIssuedAtEpochMillis = (device.hybridAuth.authState.value as AuthState.Authenticated).sessionIssuedAtEpochMillis), device.hybridAuth.authState.value)
            device.networkMonitor.setOnline(true)
            assertTrue(device.syncManager.syncNow().isSuccess)

            // Only Maya's report enters Firebase; Guest report & guest notifications NEVER enter Firebase
            assertEquals(1, backend.cloudReports.reports.value.size)
            assertEquals("Offline Backpack", backend.cloudReports.reports.value.values.first().title)
            assertTrue(backend.cloudNotifications.notifications.value.values.none {
                it.recipientId == GUEST_DEMO_USER_ID || it.recipientId == DemoPersona.CAMPUS_FINDER.userId
            })
            assertFalse(backend.cloudUsers.profiles.containsKey(GUEST_DEMO_USER_ID))
        } finally {
            device.close()
        }
    }
}
