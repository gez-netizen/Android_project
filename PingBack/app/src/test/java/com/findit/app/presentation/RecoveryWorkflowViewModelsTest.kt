package com.findit.app.presentation

import com.findit.app.data.repository.NotificationRepositoryImpl
import com.findit.app.data.repository.RecoveryRequestRepositoryImpl
import com.findit.app.data.repository.ReportRepositoryImpl
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.GUEST_DEMO_USER_ID
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.SECOND_DEMO_USER_ID
import com.findit.app.fakes.FakeNotificationDao
import com.findit.app.fakes.FakeRecoveryRequestDao
import com.findit.app.fakes.FakeReportDao
import com.findit.app.fakes.FakeUserPreferencesRepository
import com.findit.app.presentation.notifications.NotificationsViewModel
import com.findit.app.presentation.recovery.detail.RecoveryRequestDetailViewModel
import com.findit.app.presentation.recovery.form.RecoveryRequestFormViewModel
import com.findit.app.presentation.recovery.list.RecoveryRequestsTab
import com.findit.app.presentation.recovery.list.RecoveryRequestsViewModel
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
class RecoveryWorkflowViewModelsTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var reportDao: FakeReportDao
    private lateinit var recoveryDao: FakeRecoveryRequestDao
    private lateinit var notificationDao: FakeNotificationDao
    private lateinit var reportRepository: ReportRepositoryImpl
    private lateinit var recoveryRepository: RecoveryRequestRepositoryImpl
    private lateinit var notificationRepository: NotificationRepositoryImpl
    private lateinit var prefsRepository: FakeUserPreferencesRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        reportDao = FakeReportDao()
        recoveryDao = FakeRecoveryRequestDao()
        notificationDao = FakeNotificationDao()
        reportRepository = ReportRepositoryImpl(reportDao)
        recoveryRepository = RecoveryRequestRepositoryImpl(recoveryDao, reportDao, notificationDao)
        notificationRepository = NotificationRepositoryImpl(notificationDao)
        prefsRepository = FakeUserPreferencesRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun formListDetailAndNotificationsWorkAcrossDemoPersonas() = runTest {
        val reportId = reportRepository.addReport(
            Report(
                title = "Navy Backpack",
                description = "Lost near engineering building",
                category = ItemCategory.BAGS,
                kind = ReportKind.LOST,
                status = ReportStatus.OPEN,
                location = "Engineering Hall",
                eventDateEpochMillis = 1_000L,
                ownerId = GUEST_DEMO_USER_ID,
                reportedAtEpochMillis = 1_000L,
            ),
        )

        // User 1 cannot submit claim for their own item
        val ownFormVm = RecoveryRequestFormViewModel(
            itemId = reportId,
            reportRepository = reportRepository,
            recoveryRequestRepository = recoveryRepository,
            userPreferencesRepository = prefsRepository,
        )
        advanceUntilIdle()
        assertNotNull(ownFormVm.uiState.value.eligibilityError)

        // Switch to User 2 -> eligible to request recovery
        prefsRepository.setActiveUserId(SECOND_DEMO_USER_ID)
        advanceUntilIdle()
        assertNull(ownFormVm.uiState.value.eligibilityError)

        // Invalid form submit shows inline errors
        ownFormVm.onExplanationChange("hi")
        ownFormVm.onVerificationDetailsChange("1")
        ownFormVm.submit()
        advanceUntilIdle()
        assertNotNull(ownFormVm.uiState.value.explanationError)
        assertNotNull(ownFormVm.uiState.value.verificationError)

        // Valid submission succeeds
        ownFormVm.onExplanationChange("I found this navy backpack by the 2nd floor stairs.")
        ownFormVm.onVerificationDetailsChange("Keychain tag with green ribbon inside front zip.")
        ownFormVm.submit()
        advanceUntilIdle()
        assertNotNull(ownFormVm.uiState.value.successMessage)

        // User 2 sees submitted request
        val listVm = RecoveryRequestsViewModel(
            initialTab = RecoveryRequestsTab.SUBMITTED,
            recoveryRequestRepository = recoveryRepository,
            userPreferencesRepository = prefsRepository,
        )
        val listJob = launch { listVm.uiState.collect() }
        advanceUntilIdle()
        assertEquals(1, listVm.uiState.value.submittedRequests.size)
        val requestId = listVm.uiState.value.submittedRequests.first().request.id

        // Unrelated third user is blocked from seeing private details
        prefsRepository.setActiveUserId("unrelated_user")
        val detailVm = RecoveryRequestDetailViewModel(requestId, recoveryRepository, prefsRepository)
        val detailJob = launch { detailVm.uiState.collect() }
        advanceUntilIdle()
        assertFalse(detailVm.uiState.value.isAuthorizedParticipant)

        // Switch back to User 1 (reporter) -> sees notification + incoming request + approves + confirms
        prefsRepository.setActiveUserId(DemoPersona.GUEST_OWNER.userId)
        val notificationsVm = NotificationsViewModel(notificationRepository, prefsRepository)
        val notifJob = launch { notificationsVm.uiState.collect() }
        advanceUntilIdle()
        assertEquals(1, notificationsVm.uiState.value.unreadCount)
        assertEquals(1, listVm.uiState.value.incomingRequests.size)
        assertTrue(detailVm.uiState.value.isAuthorizedParticipant)
        assertTrue(detailVm.uiState.value.isReporter)

        detailVm.approveRequest()
        advanceUntilIdle()
        assertEquals(RecoveryRequestStatus.APPROVED, detailVm.uiState.value.detail?.request?.status)

        detailVm.confirmHandoverAsReporter()
        advanceUntilIdle()
        assertEquals(RecoveryRequestStatus.APPROVED, detailVm.uiState.value.detail?.request?.status)

        // Switch to User 2 (requester) -> acknowledges receipt -> COMPLETED & item RESOLVED
        prefsRepository.setActiveUserId(SECOND_DEMO_USER_ID)
        advanceUntilIdle()
        detailVm.acknowledgeRecoveryAsRequester()
        advanceUntilIdle()

        assertEquals(RecoveryRequestStatus.COMPLETED, detailVm.uiState.value.detail?.request?.status)
        assertEquals(ReportStatus.RESOLVED, detailVm.uiState.value.detail?.itemStatus)

        // Notification read/clear actions work
        assertTrue(notificationsVm.uiState.value.unreadCount > 0)
        notificationsVm.markAllAsRead()
        advanceUntilIdle()
        assertEquals(0, notificationsVm.uiState.value.unreadCount)

        notificationsVm.clearAll()
        advanceUntilIdle()
        assertTrue(notificationsVm.uiState.value.notifications.isEmpty())

        listJob.cancel()
        detailJob.cancel()
        notifJob.cancel()
    }
}
