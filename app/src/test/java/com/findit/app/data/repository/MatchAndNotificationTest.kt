package com.findit.app.data.repository

import com.findit.app.domain.model.AppNotification
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.MatchLevel
import com.findit.app.domain.model.NotificationDestination
import com.findit.app.domain.model.NotificationType
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.UserPreferences
import com.findit.app.fakes.FakeNotificationDao
import com.findit.app.fakes.FakeRecoveryRequestDao
import com.findit.app.fakes.FakeReportDao
import com.findit.app.fakes.FakeReportMatchDao
import com.findit.app.fakes.FakeUserPreferencesRepository
import com.findit.app.presentation.notifications.NotificationClickResult
import com.findit.app.presentation.notifications.NotificationsViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MatchAndNotificationTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var reportDao: FakeReportDao
    private lateinit var matchDao: FakeReportMatchDao
    private lateinit var recoveryDao: FakeRecoveryRequestDao
    private lateinit var notificationDao: FakeNotificationDao
    private lateinit var prefsRepository: FakeUserPreferencesRepository
    private lateinit var reportRepository: ReportRepositoryImpl
    private lateinit var recoveryRepository: RecoveryRequestRepositoryImpl
    private lateinit var notificationRepository: NotificationRepositoryImpl
    private lateinit var matchRepository: MatchRepositoryImpl

    private var clock = 100_000L

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        reportDao = FakeReportDao()
        matchDao = FakeReportMatchDao()
        recoveryDao = FakeRecoveryRequestDao()
        notificationDao = FakeNotificationDao()
        prefsRepository = FakeUserPreferencesRepository(
            initial = UserPreferences(hasCompletedOnboarding = true, isGuestSignedIn = false, activeUserId = "user_a"),
        )
        reportRepository = ReportRepositoryImpl(
            reportDao = reportDao,
            recoveryRequestDao = recoveryDao,
            notificationDao = notificationDao,
            nowProvider = { clock++ },
        )
        recoveryRepository = RecoveryRequestRepositoryImpl(
            recoveryRequestDao = recoveryDao,
            reportDao = reportDao,
            notificationDao = notificationDao,
            reportMatchDao = matchDao,
            nowProvider = { clock++ },
        )
        notificationRepository = NotificationRepositoryImpl(notificationDao)
        matchRepository = MatchRepositoryImpl(
            reportMatchDao = matchDao,
            reportDao = reportDao,
            notificationDao = notificationDao,
            userPreferencesRepository = prefsRepository,
            computeDispatcher = testDispatcher,
            nowProvider = { clock++ },
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun matchAlertsEnabledNotifiesCorrectRecipientWithoutDuplicatesWhileDisabledSuppressesMatchAlertsOnly() = runTest {
        val lostId = reportRepository.addReport(
            Report(
                title = "Silver MacBook Air",
                description = "Apple laptop inside charcoal sleeve.",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.LOST,
                location = "Central Library",
                eventDateEpochMillis = 50_000L,
                identifyingCharacteristics = "Mountain sticker on cover",
                ownerId = "user_a",
                reportedAtEpochMillis = 50_000L,
            ),
        )
        val foundId = reportRepository.addReport(
            Report(
                title = "MacBook Air Silver",
                description = "Found Apple laptop in charcoal sleeve.",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.FOUND,
                location = "Library Desk",
                eventDateEpochMillis = 51_000L,
                identifyingCharacteristics = "Mountain sticker",
                ownerId = "user_b",
                reportedAtEpochMillis = 51_000L,
            ),
        )

        // Match Alerts ON for user_a, user_b triggers recompute by creating found report
        matchRepository.recomputeMatchesForReport(foundId, actorUserId = "user_b").getOrThrow()

        val userAMatches = matchRepository.observeMatchesForUser("user_a").first()
        assertEquals(1, userAMatches.size)
        assertTrue(userAMatches.first().level == MatchLevel.STRONG)

        val userANotifs = notificationRepository.observeNotifications("user_a").first()
        val userBNotifs = notificationRepository.observeNotifications("user_b").first()
        assertEquals(1, userANotifs.size)
        assertEquals(NotificationType.POTENTIAL_MATCH, userANotifs.first().type)
        assertEquals(NotificationDestination.POTENTIAL_MATCHES, userANotifs.first().resolveDestination())
        // Actor user_b is not notified about their own action
        assertTrue(userBNotifs.isEmpty())

        // Recomputing again does NOT create duplicate notifications
        matchRepository.recomputeMatchesForReport(foundId, actorUserId = "user_b").getOrThrow()
        assertEquals(1, notificationRepository.observeNotifications("user_a").first().size)

        // Now test Match Alerts DISABLED for user_c
        prefsRepository.setMatchAlertsEnabledForUser("user_c", false)
        val lostC = reportRepository.addReport(
            Report(
                title = "Black Sony Headphones",
                description = "Sony headphones in zipper pouch.",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.LOST,
                location = "Gym",
                eventDateEpochMillis = 60_000L,
                ownerId = "user_c",
                reportedAtEpochMillis = 60_000L,
            ),
        )
        val foundD = reportRepository.addReport(
            Report(
                title = "Sony Headphones Black",
                description = "Black Sony headphones found in zipper pouch.",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.FOUND,
                location = "Gym",
                eventDateEpochMillis = 60_500L,
                ownerId = "user_d",
                reportedAtEpochMillis = 60_500L,
            ),
        )
        matchRepository.recomputeMatchesForReport(foundD, actorUserId = "user_d").getOrThrow()

        // Match suggestion IS visible for user_c, but match notification is suppressed
        assertEquals(1, matchRepository.observeMatchesForUser("user_c").first().size)
        assertTrue(notificationRepository.observeNotifications("user_c").first().isEmpty())

        // Recovery notifications STILL work when Match Alerts is disabled
        val reqId = recoveryRepository.submitRequest(
            itemId = lostC,
            requesterId = "user_d",
            message = "I found these Sony headphones at the gym.",
            privateVerificationDetails = "Small scuff on left earcup.",
            additionalNote = null,
        ).getOrThrow()
        val userCAfterClaim = notificationRepository.observeNotifications("user_c").first()
        assertEquals(1, userCAfterClaim.size)
        assertEquals(NotificationType.NEW_RECOVERY_REQUEST, userCAfterClaim.first().type)

        // Handover confirmation notifies the other party, and manual status change notifies active requester
        recoveryRepository.approveRequest(reqId, "user_c").getOrThrow()
        recoveryRepository.confirmHandoverAsReporter(reqId, "user_c").getOrThrow()
        val userDAlerts = notificationRepository.observeNotifications("user_d").first()
        assertTrue(userDAlerts.any { it.type == NotificationType.HANDOVER_CONFIRMED })

        reportRepository.updateReportStatusForOwner(lostC, ReportStatus.RESOLVED, "user_c").getOrThrow()
        assertTrue(
            notificationRepository.observeNotifications("user_d").first()
                .any { it.type == NotificationType.REPORT_STATUS_CHANGED },
        )
    }

    @Test
    fun notificationsIsolateUsersSupportReadActionsAndHandleDeletedRecordsGracefully() = runTest {
        val reportId = reportRepository.addReport(
            Report(
                title = "Green Water Bottle",
                description = "Metal bottle left in cafe.",
                category = ItemCategory.ACCESSORIES,
                kind = ReportKind.FOUND,
                location = "Cafe",
                eventDateEpochMillis = 10_000L,
                ownerId = "user_a",
                reportedAtEpochMillis = 10_000L,
            ),
        )
        notificationRepository.createNotification(
            AppNotification(
                recipientId = "user_a",
                relatedReportId = reportId,
                destination = NotificationDestination.REPORT_DETAIL,
                eventKey = "k1",
                type = NotificationType.REPORT_STATUS_CHANGED,
                title = "Test alert",
                message = "Tap to inspect report",
                createdAtEpochMillis = 10_000L,
            ),
        )
        // Duplicate eventKey for same recipient is ignored
        notificationRepository.createNotification(
            AppNotification(
                recipientId = "user_a",
                relatedReportId = reportId,
                destination = NotificationDestination.REPORT_DETAIL,
                eventKey = "k1",
                type = NotificationType.REPORT_STATUS_CHANGED,
                title = "Test alert",
                message = "Tap to inspect report",
                createdAtEpochMillis = 10_001L,
            ),
        )
        notificationRepository.createNotification(
            AppNotification(
                recipientId = "user_b",
                relatedReportId = reportId,
                destination = NotificationDestination.REPORT_DETAIL,
                eventKey = "k2",
                type = NotificationType.REPORT_STATUS_CHANGED,
                title = "Other user alert",
                message = "Isolated",
                createdAtEpochMillis = 10_002L,
            ),
        )

        val vm = NotificationsViewModel(
            notificationRepository = notificationRepository,
            userPreferencesRepository = prefsRepository,
            reportRepository = reportRepository,
            recoveryRequestRepository = recoveryRepository,
            matchRepository = matchRepository,
        )
        val events = mutableListOf<NotificationClickResult>()
        val uiJob = launch { vm.uiState.collect() }
        val eventJob = launch { vm.clickEvents.collect { events += it } }
        advanceUntilIdle()

        // User isolation + duplicate prevention
        assertEquals(1, vm.uiState.value.notifications.size)
        assertEquals(1, vm.uiState.value.unreadCount)

        // Delete the report, then tap the notification -> marks read and emits Unavailable
        reportRepository.deleteReport(reportId)
        vm.onNotificationClicked(vm.uiState.value.notifications.first())
        advanceUntilIdle()

        assertEquals(0, vm.uiState.value.unreadCount)
        assertTrue(events.lastOrNull() is NotificationClickResult.Unavailable)

        // Mark all as read & clear work
        notificationRepository.createNotification(
            AppNotification(
                recipientId = "user_a",
                type = NotificationType.POTENTIAL_MATCH,
                title = "Another alert",
                message = "Unread",
                createdAtEpochMillis = 11_000L,
            ),
        )
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.unreadCount)
        vm.markAllAsRead()
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.unreadCount)

        vm.clearAll()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.notifications.isEmpty())

        uiJob.cancel()
        eventJob.cancel()
    }

    @Test
    fun dismissingMatchHidesOnlyForDismissingUser() = runTest {
        reportRepository.addReport(
            Report(
                title = "Blue Backpack",
                description = "Canvas backpack with laptop sleeve.",
                category = ItemCategory.BAGS,
                kind = ReportKind.LOST,
                location = "Library",
                eventDateEpochMillis = 20_000L,
                ownerId = "user_a",
                reportedAtEpochMillis = 20_000L,
            ),
        )
        val foundId = reportRepository.addReport(
            Report(
                title = "Blue Canvas Backpack",
                description = "Found backpack with padded laptop sleeve.",
                category = ItemCategory.BAGS,
                kind = ReportKind.FOUND,
                location = "Library",
                eventDateEpochMillis = 21_000L,
                ownerId = "user_b",
                reportedAtEpochMillis = 21_000L,
            ),
        )
        matchRepository.recomputeMatchesForReport(foundId, actorUserId = "user_b").getOrThrow()

        val matchId = matchRepository.observeMatchesForUser("user_a").first().first().id
        assertFalse(matchRepository.observeMatchesForUser("user_b").first().isEmpty())

        matchRepository.dismissMatch(matchId, "user_a").getOrThrow()
        assertTrue(matchRepository.observeMatchesForUser("user_a").first().isEmpty())
        assertEquals(1, matchRepository.observeMatchesForUser("user_b").first().size)
    }
}
