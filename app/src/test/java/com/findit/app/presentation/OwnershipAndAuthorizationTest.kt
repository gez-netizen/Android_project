package com.findit.app.presentation

import com.findit.app.data.repository.NotificationRepositoryImpl
import com.findit.app.data.repository.RecoveryRequestRepositoryImpl
import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.data.repository.UserRepositoryImpl
import com.findit.app.data.security.BCryptPasswordHasher
import com.findit.app.data.service.AuthServiceImpl
import com.findit.app.domain.model.GUEST_DEMO_USER_ID
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.UserPreferences
import com.findit.app.fakes.FakeNotificationDao
import com.findit.app.fakes.FakeRecoveryRequestDao
import com.findit.app.fakes.FakeReportDao
import com.findit.app.fakes.FakeReportImageStorage
import com.findit.app.fakes.FakeSessionStorage
import com.findit.app.fakes.FakeUserDao
import com.findit.app.fakes.FakeUserPreferencesRepository
import com.findit.app.presentation.notifications.NotificationsViewModel
import com.findit.app.presentation.recovery.detail.RecoveryRequestDetailViewModel
import com.findit.app.presentation.reportdetail.ReportDetailViewModel
import com.findit.app.presentation.reportform.ReportFormViewModel
import com.findit.app.presentation.reports.MyReportsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

@OptIn(ExperimentalCoroutinesApi::class)
class OwnershipAndAuthorizationTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var userDao: FakeUserDao
    private lateinit var reportDao: FakeReportDao
    private lateinit var recoveryDao: FakeRecoveryRequestDao
    private lateinit var notificationDao: FakeNotificationDao
    private lateinit var userRepository: UserRepositoryImpl
    private lateinit var reportRepository: ReportRepositoryImpl
    private lateinit var recoveryRepository: RecoveryRequestRepositoryImpl
    private lateinit var notificationRepository: NotificationRepositoryImpl
    private lateinit var prefsRepository: FakeUserPreferencesRepository
    private lateinit var authService: AuthServiceImpl
    private lateinit var imageStorage: FakeReportImageStorage

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        userDao = FakeUserDao()
        reportDao = FakeReportDao()
        recoveryDao = FakeRecoveryRequestDao()
        notificationDao = FakeNotificationDao()
        userRepository = UserRepositoryImpl(userDao)
        reportRepository = ReportRepositoryImpl(reportDao)
        recoveryRepository = RecoveryRequestRepositoryImpl(recoveryDao, reportDao, notificationDao)
        notificationRepository = NotificationRepositoryImpl(notificationDao)
        prefsRepository = FakeUserPreferencesRepository(
            initial = UserPreferences(hasCompletedOnboarding = true, isGuestSignedIn = false, activeUserId = ""),
        )
        authService = AuthServiceImpl(
            userRepository = userRepository,
            passwordHasher = BCryptPasswordHasher(cost = 4),
            sessionStorage = FakeSessionStorage(),
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
        )
        imageStorage = FakeReportImageStorage()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun reportsAreScopedToOwnerAndUnauthorizedModificationsAreBlocked() = runTest {
        // Guest creates a report first
        val guestUser = authService.continueAsGuest().getOrThrow()
        assertEquals(GUEST_DEMO_USER_ID, guestUser.id)
        val guestReportId = reportRepository.addReport(
            Report(
                title = "Guest Backpack",
                description = "Created during guest demo session",
                category = ItemCategory.BAGS,
                kind = ReportKind.LOST,
                location = "Quad",
                eventDateEpochMillis = 1_000L,
                ownerId = guestUser.id,
                reportedAtEpochMillis = 1_000L,
            ),
        )
        authService.logout()

        // User A registers and creates their own report
        val userA = authService.register("Alice Cooper", "alice@campus.edu", "Password1!", "Password1!").getOrThrow()
        val userAReportId = reportRepository.addReport(
            Report(
                title = "Alice Laptop",
                description = "Space gray laptop in protective sleeve",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.LOST,
                location = "Library",
                eventDateEpochMillis = 2_000L,
                ownerId = userA.id,
                reportedAtEpochMillis = 2_000L,
            ),
        )

        // User B logs in
        val userB = authService.register("Bob Vance", "bob@campus.edu", "Password2!", "Password2!").getOrThrow()

        // Guest-created report and Alice's report remain intact without data loss
        assertEquals(2, reportRepository.observeReports().first().size)

        // My Reports for Bob shows 0 reports (neither Guest's nor Alice's)
        val myReportsVm = MyReportsViewModel(reportRepository, prefsRepository)
        val myReportsJob = launch { myReportsVm.uiState.collect() }
        advanceUntilIdle()
        assertTrue(myReportsVm.uiState.value.lostReports.isEmpty())

        // Repository owner-enforced methods reject Bob modifying Alice's or Guest's report
        assertTrue(
            reportRepository.updateReportStatusForOwner(userAReportId, ReportStatus.RESOLVED, userB.id).isFailure,
        )
        assertTrue(
            reportRepository.deleteReportForOwner(guestReportId, userB.id).isFailure,
        )
        assertEquals(ReportStatus.OPEN, reportRepository.getReportById(userAReportId)?.status)

        // ReportFormViewModel blocks editing Alice's report while signed in as Bob
        val unauthorizedEditVm = ReportFormViewModel(
            initialKind = ReportKind.LOST,
            editReportId = userAReportId,
            reportRepository = reportRepository,
            reportImageStorage = imageStorage,
            userPreferencesRepository = prefsRepository,
        )
        advanceUntilIdle()
        assertNotNull(unauthorizedEditVm.uiState.value.authorizationError)
        unauthorizedEditVm.onTitleChange("Hacked Title")
        unauthorizedEditVm.submit()
        advanceUntilIdle()
        assertEquals("Alice Laptop", reportRepository.getReportById(userAReportId)?.title)

        // ReportDetailViewModel reports isOwner = false for Bob and ignores delete/status toggle
        val detailVm = ReportDetailViewModel(
            reportId = userAReportId,
            reportRepository = reportRepository,
            recoveryRequestRepository = recoveryRepository,
            reportImageStorage = imageStorage,
            userPreferencesRepository = prefsRepository,
        )
        val detailJob = launch { detailVm.uiState.collect() }
        advanceUntilIdle()
        assertFalse(detailVm.uiState.value.isOwner)
        detailVm.toggleResolvedStatus()
        detailVm.deleteReport()
        advanceUntilIdle()
        assertNotNull(reportRepository.getReportById(userAReportId))

        myReportsJob.cancel()
        detailJob.cancel()
    }

    @Test
    fun recoveryRequestsEnforceOwnershipIsolateNotificationsAndResolveRealUserNames() = runTest {
        val reporter = authService.register("Claire Bennett", "claire@campus.edu", "Secure123!", "Secure123!").getOrThrow()
        val reportId = reportRepository.addReport(
            Report(
                title = "Silver Watch",
                description = "Found near gym lockers",
                category = ItemCategory.ACCESSORIES,
                kind = ReportKind.FOUND,
                location = "Sports Center",
                eventDateEpochMillis = 3_000L,
                ownerId = reporter.id,
                reportedAtEpochMillis = 3_000L,
            ),
        )
        authService.logout()

        val requester = authService.register("David Kim", "david@campus.edu", "Secure456!", "Secure456!").getOrThrow()
        val requestId = recoveryRepository.submitRequest(
            itemId = reportId,
            requesterId = requester.id,
            message = "I lost my silver watch at the gym earlier.",
            privateVerificationDetails = "Engraved D.K. on back case.",
            additionalNote = null,
        ).getOrThrow()

        // Requester cannot approve or reject their own request
        assertTrue(recoveryRepository.approveRequest(requestId, requester.id).isFailure)
        assertTrue(recoveryRepository.rejectRequest(requestId, requester.id).isFailure)

        // Notifications are isolated: David does not see Claire's incoming claim notification
        val davidNotifsVm = NotificationsViewModel(notificationRepository, prefsRepository)
        val davidJob = launch { davidNotifsVm.uiState.collect() }
        advanceUntilIdle()
        assertEquals(0, davidNotifsVm.uiState.value.notifications.size)

        // Detail screen resolves real user display names without exposing emails
        val detailVm = RecoveryRequestDetailViewModel(
            requestId = requestId,
            recoveryRequestRepository = recoveryRepository,
            userPreferencesRepository = prefsRepository,
            userRepository = userRepository,
        )
        val detailJob = launch { detailVm.uiState.collect() }
        advanceUntilIdle()
        assertEquals("David Kim", detailVm.uiState.value.requesterDisplayName)
        assertEquals("Claire Bennett", detailVm.uiState.value.reporterDisplayName)
        assertFalse(detailVm.uiState.value.requesterDisplayName.contains("@"))

        // Switch to Claire -> sees her notification and can approve
        authService.login("claire@campus.edu", "Secure123!").getOrThrow()
        advanceUntilIdle()
        assertEquals(1, davidNotifsVm.uiState.value.unreadCount)
        assertTrue(detailVm.uiState.value.isReporter)
        detailVm.approveRequest()
        advanceUntilIdle()

        // Logout clears notifications from active UI state
        authService.logout()
        advanceUntilIdle()
        assertTrue(davidNotifsVm.uiState.value.notifications.isEmpty())

        davidJob.cancel()
        detailJob.cancel()
    }
}
