package com.findit.app.data.repository

import com.findit.app.domain.model.GUEST_DEMO_USER_ID
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.NotificationType
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.SECOND_DEMO_USER_ID
import com.findit.app.fakes.FakeNotificationDao
import com.findit.app.fakes.FakeRecoveryRequestDao
import com.findit.app.fakes.FakeReportDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RecoveryRequestRepositoryImplTest {

    private lateinit var reportDao: FakeReportDao
    private lateinit var recoveryDao: FakeRecoveryRequestDao
    private lateinit var notificationDao: FakeNotificationDao
    private lateinit var reportRepository: ReportRepositoryImpl
    private lateinit var notificationRepository: NotificationRepositoryImpl
    private lateinit var recoveryRepository: RecoveryRequestRepositoryImpl

    private var clock = 10_000L

    @Before
    fun setup() {
        reportDao = FakeReportDao()
        recoveryDao = FakeRecoveryRequestDao()
        notificationDao = FakeNotificationDao()
        reportRepository = ReportRepositoryImpl(reportDao)
        notificationRepository = NotificationRepositoryImpl(notificationDao)
        recoveryRepository = RecoveryRequestRepositoryImpl(
            recoveryRequestDao = recoveryDao,
            reportDao = reportDao,
            notificationDao = notificationDao,
            nowProvider = { clock++ },
        )
    }

    private suspend fun seedOpenLostReport(ownerId: String = GUEST_DEMO_USER_ID): Long {
        return reportRepository.addReport(
            Report(
                title = "Silver MacBook Air",
                description = "13-inch laptop left near study desks",
                category = ItemCategory.ELECTRONICS,
                kind = ReportKind.LOST,
                status = ReportStatus.OPEN,
                location = "Central Library",
                eventDateEpochMillis = 5_000L,
                ownerId = ownerId,
                reportedAtEpochMillis = 5_000L,
            ),
        )
    }

    @Test
    fun submitValidatesInputsPreventsOwnItemResolvedAndDuplicateRequests() = runTest {
        val reportId = seedOpenLostReport(ownerId = GUEST_DEMO_USER_ID)

        // Invalid short explanation / verification
        val invalid = recoveryRepository.submitRequest(
            itemId = reportId,
            requesterId = SECOND_DEMO_USER_ID,
            message = "mine",
            privateVerificationDetails = "12",
            additionalNote = null,
        )
        assertTrue(invalid.isFailure)

        // Own item claim prevention
        val ownItem = recoveryRepository.submitRequest(
            itemId = reportId,
            requesterId = GUEST_DEMO_USER_ID,
            message = "I left this laptop at the library desk earlier today.",
            privateVerificationDetails = "Blue mountain sticker inside bottom lid.",
            additionalNote = null,
        )
        assertTrue(ownItem.isFailure)

        // Valid request succeeds and creates reporter notification
        val created = recoveryRepository.submitRequest(
            itemId = reportId,
            requesterId = SECOND_DEMO_USER_ID,
            message = "I found and secured this laptop matching your exact description.",
            privateVerificationDetails = "Has a small scratch near USB-C port and geometric sticker.",
            additionalNote = "At library desk",
        )
        assertTrue(created.isSuccess)

        // Duplicate pending request prevented
        val duplicate = recoveryRepository.submitRequest(
            itemId = reportId,
            requesterId = SECOND_DEMO_USER_ID,
            message = "Submitting again for the same laptop.",
            privateVerificationDetails = "Geometric sticker near corner.",
            additionalNote = null,
        )
        assertTrue(duplicate.isFailure)

        val reporterNotifications = notificationRepository.observeNotifications(GUEST_DEMO_USER_ID).first()
        assertEquals(1, reporterNotifications.size)
        assertEquals(NotificationType.NEW_RECOVERY_REQUEST, reporterNotifications.first().type)

        // Resolved item blocks new requests
        reportRepository.updateReportStatus(reportId, ReportStatus.RESOLVED)
        val onResolved = recoveryRepository.submitRequest(
            itemId = reportId,
            requesterId = "third_user",
            message = "Claiming a resolved item should be blocked.",
            privateVerificationDetails = "Unique mark on hinge.",
            additionalNote = null,
        )
        assertTrue(onResolved.isFailure)
    }

    @Test
    fun approvalDoesNotResolveItemAndTwoPartyCompletionResolvesItemAndNotifiesBoth() = runTest {
        val reportId = seedOpenLostReport(ownerId = GUEST_DEMO_USER_ID)
        val requestId = recoveryRepository.submitRequest(
            itemId = reportId,
            requesterId = SECOND_DEMO_USER_ID,
            message = "This matches my missing laptop from the 2nd floor.",
            privateVerificationDetails = "Engraved initials A.K. on bottom shell.",
            additionalNote = null,
        ).getOrThrow()

        // Non-reporter cannot approve
        assertTrue(recoveryRepository.approveRequest(requestId, SECOND_DEMO_USER_ID).isFailure)

        // Reporter approves -> status APPROVED, report still OPEN
        assertTrue(recoveryRepository.approveRequest(requestId, GUEST_DEMO_USER_ID).isSuccess)
        val afterApprove = recoveryRepository.observeRequestDetail(requestId).first()!!
        assertEquals(RecoveryRequestStatus.APPROVED, afterApprove.request.status)
        assertEquals(ReportStatus.OPEN, afterApprove.itemStatus)

        val requesterAlerts = notificationRepository.observeNotifications(SECOND_DEMO_USER_ID).first()
        assertTrue(requesterAlerts.any { it.type == NotificationType.REQUEST_APPROVED })

        // Reporter confirms handover -> still APPROVED until requester also acknowledges
        val firstConfirm = recoveryRepository.confirmHandoverAsReporter(requestId, GUEST_DEMO_USER_ID).getOrThrow()
        assertEquals(RecoveryRequestStatus.APPROVED, firstConfirm)
        assertEquals(ReportStatus.OPEN, reportRepository.getReportById(reportId)?.status)

        // Requester acknowledges -> COMPLETED and Report becomes RESOLVED
        val finalStatus = recoveryRepository.acknowledgeRecoveryAsRequester(requestId, SECOND_DEMO_USER_ID).getOrThrow()
        assertEquals(RecoveryRequestStatus.COMPLETED, finalStatus)
        assertEquals(ReportStatus.RESOLVED, reportRepository.getReportById(reportId)?.status)

        // Invalid transitions from COMPLETED must fail
        assertTrue(recoveryRepository.approveRequest(requestId, GUEST_DEMO_USER_ID).isFailure)
        assertTrue(recoveryRepository.rejectRequest(requestId, GUEST_DEMO_USER_ID).isFailure)
        assertTrue(recoveryRepository.confirmHandoverAsReporter(requestId, GUEST_DEMO_USER_ID).isFailure)

        val ownerRecovered = notificationRepository.observeNotifications(GUEST_DEMO_USER_ID).first()
        val requesterRecovered = notificationRepository.observeNotifications(SECOND_DEMO_USER_ID).first()
        assertTrue(ownerRecovered.any { it.type == NotificationType.ITEM_RECOVERED })
        assertTrue(requesterRecovered.any { it.type == NotificationType.ITEM_RECOVERED })
    }

    @Test
    fun rejectionNotifiesRequesterDoesNotResolveItemAndPreventsFurtherTransitions() = runTest {
        val reportId = seedOpenLostReport(ownerId = GUEST_DEMO_USER_ID)
        val requestId = recoveryRepository.submitRequest(
            itemId = reportId,
            requesterId = SECOND_DEMO_USER_ID,
            message = "Claiming ownership of this laptop.",
            privateVerificationDetails = "Red sticker on lid.",
            additionalNote = null,
        ).getOrThrow()

        // Cannot confirm handover while still PENDING
        assertTrue(recoveryRepository.confirmHandoverAsReporter(requestId, GUEST_DEMO_USER_ID).isFailure)

        // Reject request
        assertTrue(recoveryRepository.rejectRequest(requestId, GUEST_DEMO_USER_ID).isSuccess)
        val rejected = recoveryRepository.observeRequestDetail(requestId).first()!!
        assertEquals(RecoveryRequestStatus.REJECTED, rejected.request.status)
        assertEquals(ReportStatus.OPEN, reportRepository.getReportById(reportId)?.status)

        // Invalid transitions after REJECTED
        assertTrue(recoveryRepository.approveRequest(requestId, GUEST_DEMO_USER_ID).isFailure)
        assertTrue(recoveryRepository.rejectRequest(requestId, GUEST_DEMO_USER_ID).isFailure)

        val requesterAlerts = notificationRepository.observeNotifications(SECOND_DEMO_USER_ID).first()
        assertTrue(requesterAlerts.any { it.type == NotificationType.REQUEST_REJECTED })
    }

    @Test
    fun submittedAndIncomingQueriesFilterByOwnership() = runTest {
        val reportByOwner1 = seedOpenLostReport(ownerId = GUEST_DEMO_USER_ID)
        val reportByOwner2 = seedOpenLostReport(ownerId = SECOND_DEMO_USER_ID)

        recoveryRepository.submitRequest(
            itemId = reportByOwner1,
            requesterId = SECOND_DEMO_USER_ID,
            message = "Submitting claim as Demo User 2.",
            privateVerificationDetails = "Blue sticker under hinge.",
            additionalNote = null,
        )
        recoveryRepository.submitRequest(
            itemId = reportByOwner2,
            requesterId = GUEST_DEMO_USER_ID,
            message = "Submitting claim as Demo User 1.",
            privateVerificationDetails = "Scratch on top right edge.",
            additionalNote = null,
        )

        val submittedByUser1 = recoveryRepository.observeSubmittedRequests(GUEST_DEMO_USER_ID).first()
        val incomingForUser1 = recoveryRepository.observeIncomingRequests(GUEST_DEMO_USER_ID).first()

        assertEquals(1, submittedByUser1.size)
        assertEquals(reportByOwner2, submittedByUser1.first().request.itemId)

        assertEquals(1, incomingForUser1.size)
        assertEquals(reportByOwner1, incomingForUser1.first().request.itemId)
    }
}
