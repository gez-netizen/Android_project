package com.findit.app.presentation

import com.findit.app.data.repository.MatchRepositoryImpl
import com.findit.app.data.repository.NotificationRepositoryImpl
import com.findit.app.data.repository.RecoveryRequestRepositoryImpl
import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.data.repository.UserRepositoryImpl
import com.findit.app.data.security.BCryptPasswordHasher
import com.findit.app.data.service.AuthServiceImpl
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.NotificationType
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.UserPreferences
import com.findit.app.fakes.FakeNotificationDao
import com.findit.app.fakes.FakeRecoveryRequestDao
import com.findit.app.fakes.FakeReportDao
import com.findit.app.fakes.FakeReportImageStorage
import com.findit.app.fakes.FakeReportMatchDao
import com.findit.app.fakes.FakeSessionStorage
import com.findit.app.fakes.FakeUserDao
import com.findit.app.fakes.FakeUserPreferencesRepository
import com.findit.app.presentation.home.HomeViewModel
import com.findit.app.presentation.matches.PotentialMatchesViewModel
import com.findit.app.presentation.notifications.NotificationClickResult
import com.findit.app.presentation.notifications.NotificationsViewModel
import com.findit.app.presentation.recovery.detail.RecoveryRequestDetailViewModel
import com.findit.app.presentation.recovery.form.RecoveryRequestFormViewModel
import com.findit.app.presentation.reportform.ReportFormViewModel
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SmartMatchingRecoveryIntegrationTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var reportDao: FakeReportDao
    private lateinit var matchDao: FakeReportMatchDao
    private lateinit var recoveryDao: FakeRecoveryRequestDao
    private lateinit var notificationDao: FakeNotificationDao
    private lateinit var userDao: FakeUserDao
    private lateinit var prefsRepository: FakeUserPreferencesRepository
    private lateinit var userRepository: UserRepositoryImpl
    private lateinit var reportRepository: ReportRepositoryImpl
    private lateinit var recoveryRepository: RecoveryRequestRepositoryImpl
    private lateinit var notificationRepository: NotificationRepositoryImpl
    private lateinit var matchRepository: MatchRepositoryImpl
    private lateinit var authService: AuthServiceImpl
    private lateinit var imageStorage: FakeReportImageStorage

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        reportDao = FakeReportDao()
        matchDao = FakeReportMatchDao()
        recoveryDao = FakeRecoveryRequestDao()
        notificationDao = FakeNotificationDao()
        userDao = FakeUserDao()
        prefsRepository = FakeUserPreferencesRepository(
            initial = UserPreferences(hasCompletedOnboarding = true, isGuestSignedIn = false, activeUserId = ""),
        )
        userRepository = UserRepositoryImpl(userDao)
        reportRepository = ReportRepositoryImpl(reportDao, recoveryDao, notificationDao)
        recoveryRepository = RecoveryRequestRepositoryImpl(recoveryDao, reportDao, notificationDao, matchDao)
        notificationRepository = NotificationRepositoryImpl(notificationDao)
        matchRepository = MatchRepositoryImpl(
            reportMatchDao = matchDao,
            reportDao = reportDao,
            notificationDao = notificationDao,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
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
    fun createLostAndFoundReportsDiscoverMatchNotifyInitiateAndCompleteRecovery() = runTest {
        // 1. User A registers and creates a Lost report
        authService.register("Alice Morgan", "alice@campus.edu", "SecurePass1!", "SecurePass1!").getOrThrow()
        val lostFormVm = ReportFormViewModel(
            initialKind = ReportKind.LOST,
            editReportId = null,
            reportRepository = reportRepository,
            reportImageStorage = imageStorage,
            userPreferencesRepository = prefsRepository,
            matchRepository = matchRepository,
        )
        lostFormVm.onTitleChange("Black Anker Power Bank")
        lostFormVm.onCategoryChange(ItemCategory.ELECTRONICS)
        lostFormVm.onDescriptionChange("Portable 20000mAh black charger with braided USB-C cable.")
        lostFormVm.onLocationChange("Science Building Room 102")
        lostFormVm.onCharacteristicsChange("Yellow tape around USB-C cable")
        lostFormVm.submit()
        advanceUntilIdle()
        assertNotNull(lostFormVm.uiState.value.submissionSuccessMessage)
        authService.logout()

        // 2. User B registers and creates a matching Found report
        authService.register("Ben Carter", "ben@campus.edu", "SecurePass2!", "SecurePass2!").getOrThrow()
        val foundFormVm = ReportFormViewModel(
            initialKind = ReportKind.FOUND,
            editReportId = null,
            reportRepository = reportRepository,
            reportImageStorage = imageStorage,
            userPreferencesRepository = prefsRepository,
            matchRepository = matchRepository,
        )
        foundFormVm.onTitleChange("Anker Power Bank Black")
        foundFormVm.onCategoryChange(ItemCategory.ELECTRONICS)
        foundFormVm.onDescriptionChange("Found black portable charger with braided cable in Science Building.")
        foundFormVm.onLocationChange("Science Building")
        foundFormVm.onCharacteristicsChange("Yellow tape on cable")
        foundFormVm.submit()
        advanceUntilIdle()
        assertNotNull(foundFormVm.uiState.value.submissionSuccessMessage)
        authService.logout()

        // 3. Alice logs back in -> sees match count on Home, Potential Matches suggestion, and POTENTIAL_MATCH alert
        authService.login("alice@campus.edu", "SecurePass1!").getOrThrow()
        val homeVm = HomeViewModel(reportRepository, authService, matchRepository)
        val matchesVm = PotentialMatchesViewModel(
            highlightedMatchId = null,
            matchRepository = matchRepository,
            recoveryRequestRepository = recoveryRepository,
            userPreferencesRepository = prefsRepository,
        )
        val notifsVm = NotificationsViewModel(
            notificationRepository = notificationRepository,
            userPreferencesRepository = prefsRepository,
            reportRepository = reportRepository,
            recoveryRequestRepository = recoveryRepository,
            matchRepository = matchRepository,
        )
        val clickEvents = mutableListOf<NotificationClickResult>()

        val homeJob = launch { homeVm.uiState.collect() }
        val matchesJob = launch { matchesVm.uiState.collect() }
        val notifsJob = launch { notifsVm.uiState.collect() }
        val clicksJob = launch { notifsVm.clickEvents.collect { clickEvents += it } }
        advanceUntilIdle()

        assertEquals(1, homeVm.uiState.value.potentialMatchesCount)
        assertEquals(1, matchesVm.uiState.value.items.size)
        val matchItem = matchesVm.uiState.value.items.first()
        assertTrue(matchItem.canRequestRecovery)

        val matchNotif = notifsVm.uiState.value.notifications.firstOrNull {
            it.type == NotificationType.POTENTIAL_MATCH
        }
        assertNotNull(matchNotif)

        // 4. Tapping the match notification marks it read and navigates to Potential Matches
        notifsVm.onNotificationClicked(matchNotif!!)
        advanceUntilIdle()
        assertEquals(0, notifsVm.uiState.value.unreadCount)
        assertTrue(clickEvents.lastOrNull() is NotificationClickResult.OpenPotentialMatches)

        // 5. Alice initiates recovery against Ben's Found report
        val recoveryFormVm = RecoveryRequestFormViewModel(
            itemId = matchItem.counterpartReport.id,
            reportRepository = reportRepository,
            recoveryRequestRepository = recoveryRepository,
            userPreferencesRepository = prefsRepository,
        )
        advanceUntilIdle()
        recoveryFormVm.onExplanationChange("That is my black Anker charger left after chemistry lab.")
        recoveryFormVm.onVerificationDetailsChange("Serial ends in 94K and cable has yellow electrical tape.")
        recoveryFormVm.submit()
        advanceUntilIdle()
        assertNotNull(recoveryFormVm.uiState.value.successMessage)

        // 6. Ben logs in, sees NEW_RECOVERY_REQUEST notification, approves & confirms handover
        authService.login("ben@campus.edu", "SecurePass2!").getOrThrow()
        advanceUntilIdle()
        val benClaimNotif = notifsVm.uiState.value.notifications.firstOrNull {
            it.type == NotificationType.NEW_RECOVERY_REQUEST
        }
        assertNotNull(benClaimNotif)
        val requestId = benClaimNotif!!.relatedRequestId!!

        val detailVm = RecoveryRequestDetailViewModel(
            requestId = requestId,
            recoveryRequestRepository = recoveryRepository,
            userPreferencesRepository = prefsRepository,
            userRepository = userRepository,
        )
        val detailJob = launch { detailVm.uiState.collect() }
        advanceUntilIdle()

        detailVm.approveRequest()
        advanceUntilIdle()
        detailVm.confirmHandoverAsReporter()
        advanceUntilIdle()
        assertEquals(RecoveryRequestStatus.APPROVED, detailVm.uiState.value.detail?.request?.status)

        // 7. Alice logs in, receives REQUEST_APPROVED & HANDOVER_CONFIRMED alerts, acknowledges receipt -> RESOLVED
        authService.login("alice@campus.edu", "SecurePass1!").getOrThrow()
        advanceUntilIdle()
        assertTrue(notifsVm.uiState.value.notifications.any { it.type == NotificationType.REQUEST_APPROVED })
        assertTrue(notifsVm.uiState.value.notifications.any { it.type == NotificationType.HANDOVER_CONFIRMED })

        detailVm.acknowledgeRecoveryAsRequester()
        advanceUntilIdle()
        assertEquals(RecoveryRequestStatus.COMPLETED, detailVm.uiState.value.detail?.request?.status)
        assertEquals(ReportStatus.RESOLVED, detailVm.uiState.value.detail?.itemStatus)
        assertTrue(notifsVm.uiState.value.notifications.any { it.type == NotificationType.ITEM_RECOVERED })

        // Resolved Found report is removed from active Potential Matches
        assertTrue(matchesVm.uiState.value.items.isEmpty())

        homeJob.cancel()
        matchesJob.cancel()
        notifsJob.cancel()
        clicksJob.cancel()
        detailJob.cancel()
    }
}
