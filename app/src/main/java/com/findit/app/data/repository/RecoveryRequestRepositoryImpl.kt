package com.findit.app.data.repository

import com.findit.app.data.local.dao.NotificationDao
import com.findit.app.data.local.dao.RecoveryRequestDao
import com.findit.app.data.local.dao.ReportDao
import com.findit.app.data.local.dao.ReportMatchDao
import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.data.local.entity.RecoveryRequestEntity
import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.data.mapper.toDomain
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.NotificationDestination
import com.findit.app.domain.model.NotificationType
import com.findit.app.domain.model.RecoveryRequest
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.RecoveryRequestWithItem
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.SyncState
import com.findit.app.domain.repository.RecoveryRequestRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

class RecoveryRequestRepositoryImpl(
    private val recoveryRequestDao: RecoveryRequestDao,
    private val reportDao: ReportDao,
    private val notificationDao: NotificationDao,
    private val reportMatchDao: ReportMatchDao? = null,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() },
) : RecoveryRequestRepository {

    override fun observeSubmittedRequests(requesterId: String): Flow<List<RecoveryRequestWithItem>> {
        return combine(
            recoveryRequestDao.observeByRequester(requesterId),
            reportDao.observeAll(),
        ) { requests, reports ->
            combineRequestsWithReports(requests, reports)
        }
    }

    override fun observeIncomingRequests(reporterId: String): Flow<List<RecoveryRequestWithItem>> {
        return combine(
            recoveryRequestDao.observeByReporter(reporterId),
            reportDao.observeAll(),
        ) { requests, reports ->
            combineRequestsWithReports(requests, reports)
        }
    }

    override fun observeRequestsForItem(itemId: Long): Flow<List<RecoveryRequest>> {
        return recoveryRequestDao.observeByItemId(itemId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeRequestDetail(requestId: Long): Flow<RecoveryRequestWithItem?> {
        return combine(
            recoveryRequestDao.observeById(requestId),
            reportDao.observeAll(),
        ) { entity, reports ->
            entity?.let { req ->
                val report = reports.firstOrNull { it.id == req.itemId } ?: return@combine null
                toWithItem(req, report)
            }
        }
    }

    override suspend fun getRequestById(requestId: Long): RecoveryRequest? {
        return recoveryRequestDao.getById(requestId)?.toDomain()
    }

    override suspend fun submitRequest(
        itemId: Long,
        requesterId: String,
        message: String,
        privateVerificationDetails: String,
        additionalNote: String?,
    ): Result<Long> = runCatching {
        val trimmedMessage = message.trim()
        val trimmedVerification = privateVerificationDetails.trim()
        val trimmedNote = additionalNote?.trim()?.ifEmpty { null }

        require(requesterId.isNotBlank()) {
            "You must be signed in to submit a recovery request."
        }
        require(trimmedMessage.length >= MIN_EXPLANATION_LENGTH) {
            "Please explain why this item belongs to you (at least $MIN_EXPLANATION_LENGTH characters)."
        }
        require(trimmedVerification.length >= MIN_VERIFICATION_LENGTH) {
            "Please provide private identifying details (at least $MIN_VERIFICATION_LENGTH characters)."
        }

        var createdId = 0L
        runInTransaction {
            val report = reportDao.getById(itemId)
                ?: error("This report could not be found.")
            check(report.status == ReportStatus.OPEN.name) {
                "Resolved items cannot accept new recovery requests."
            }
            check(report.ownerId != requesterId) {
                "You cannot submit a recovery request for your own report."
            }
            val existing = recoveryRequestDao.getActiveRequestForItemAndUser(itemId, requesterId)
            check(existing == null) {
                "You already have an active recovery request for this item."
            }

            val now = nowProvider()
            val reqCloudId = UUID.randomUUID().toString()
            createdId = recoveryRequestDao.insert(
                RecoveryRequestEntity(
                    itemId = itemId,
                    requesterId = requesterId,
                    reporterId = report.ownerId,
                    message = trimmedMessage,
                    privateVerificationDetails = trimmedVerification,
                    additionalNote = trimmedNote,
                    status = RecoveryRequestStatus.PENDING.name,
                    reporterConfirmedRecovery = false,
                    requesterAcknowledgedRecovery = false,
                    createdAtEpochMillis = now,
                    updatedAtEpochMillis = now,
                    cloudId = reqCloudId,
                    itemCloudId = report.cloudId,
                    syncState = SyncState.PENDING_UPLOAD.name,
                ),
            )

            val notifKey = "req_new:$reqCloudId:${report.ownerId}"
            notificationDao.insert(
                NotificationEntity(
                    recipientId = report.ownerId,
                    relatedReportId = report.id,
                    relatedRequestId = createdId,
                    relatedMatchId = null,
                    destination = NotificationDestination.RECOVERY_REQUEST_DETAIL.name,
                    eventKey = notifKey,
                    type = NotificationType.NEW_RECOVERY_REQUEST.name,
                    title = "New recovery request",
                    message = "Someone submitted an ownership claim for \"${report.title}\". Review their verification details.",
                    isUnread = true,
                    createdAtEpochMillis = now,
                    cloudId = notifKey,
                    syncState = SyncState.PENDING_UPLOAD.name,
                ),
            )
        }
        createdId
    }

    override suspend fun approveRequest(requestId: Long, actorUserId: String): Result<Unit> = runCatching {
        require(actorUserId.isNotBlank()) { "You must be signed in to manage recovery requests." }
        runInTransaction {
            val request = recoveryRequestDao.getById(requestId)
                ?: error("Recovery request not found.")
            check(request.requesterId != actorUserId) {
                "You cannot approve your own recovery request."
            }
            check(request.reporterId == actorUserId) {
                "Only the item reporter can approve this request."
            }
            check(request.status == RecoveryRequestStatus.PENDING.name) {
                "Only pending requests can be approved."
            }
            val report = reportDao.getById(request.itemId)
                ?: error("Associated report could not be found.")
            check(report.status == ReportStatus.OPEN.name) {
                "Cannot approve a request for an already resolved item."
            }

            val now = nowProvider()
            recoveryRequestDao.update(
                request.copy(
                    status = RecoveryRequestStatus.APPROVED.name,
                    updatedAtEpochMillis = now,
                    syncState = SyncState.PENDING_UPLOAD.name,
                ),
            )

            val approveKey = "req_approved:${request.cloudId ?: request.id}:${request.requesterId}"
            notificationDao.insert(
                NotificationEntity(
                    recipientId = request.requesterId,
                    relatedReportId = report.id,
                    relatedRequestId = request.id,
                    relatedMatchId = null,
                    destination = NotificationDestination.RECOVERY_REQUEST_DETAIL.name,
                    eventKey = approveKey,
                    type = NotificationType.REQUEST_APPROVED.name,
                    title = "Recovery request approved",
                    message = "Your claim for \"${report.title}\" was approved. Complete the physical handover and confirm recovery.",
                    isUnread = true,
                    createdAtEpochMillis = now,
                    cloudId = approveKey,
                    syncState = SyncState.PENDING_UPLOAD.name,
                ),
            )
        }
    }

    override suspend fun rejectRequest(requestId: Long, actorUserId: String): Result<Unit> = runCatching {
        require(actorUserId.isNotBlank()) { "You must be signed in to manage recovery requests." }
        runInTransaction {
            val request = recoveryRequestDao.getById(requestId)
                ?: error("Recovery request not found.")
            check(request.requesterId != actorUserId) {
                "You cannot reject your own recovery request."
            }
            check(request.reporterId == actorUserId) {
                "Only the item reporter can reject this request."
            }
            check(request.status == RecoveryRequestStatus.PENDING.name) {
                "Only pending requests can be rejected."
            }
            val report = reportDao.getById(request.itemId)
                ?: error("Associated report could not be found.")

            val now = nowProvider()
            recoveryRequestDao.update(
                request.copy(
                    status = RecoveryRequestStatus.REJECTED.name,
                    updatedAtEpochMillis = now,
                    syncState = SyncState.PENDING_UPLOAD.name,
                ),
            )

            val rejectKey = "req_rejected:${request.cloudId ?: request.id}:${request.requesterId}"
            notificationDao.insert(
                NotificationEntity(
                    recipientId = request.requesterId,
                    relatedReportId = report.id,
                    relatedRequestId = request.id,
                    relatedMatchId = null,
                    destination = NotificationDestination.RECOVERY_REQUEST_DETAIL.name,
                    eventKey = rejectKey,
                    type = NotificationType.REQUEST_REJECTED.name,
                    title = "Recovery request declined",
                    message = "Your recovery request for \"${report.title}\" was not approved.",
                    isUnread = true,
                    createdAtEpochMillis = now,
                    cloudId = rejectKey,
                    syncState = SyncState.PENDING_UPLOAD.name,
                ),
            )
        }
    }

    override suspend fun confirmHandoverAsReporter(
        requestId: Long,
        actorUserId: String,
    ): Result<RecoveryRequestStatus> = runCatching {
        require(actorUserId.isNotBlank()) { "You must be signed in to confirm handover." }
        var resultingStatus = RecoveryRequestStatus.APPROVED
        runInTransaction {
            val request = recoveryRequestDao.getById(requestId)
                ?: error("Recovery request not found.")
            check(request.requesterId != actorUserId) {
                "Only the item reporter can confirm handover."
            }
            check(request.reporterId == actorUserId) {
                "Only the item reporter can confirm handover."
            }
            check(request.status == RecoveryRequestStatus.APPROVED.name) {
                "Only approved requests can be confirmed for recovery."
            }
            val report = reportDao.getById(request.itemId)
                ?: error("Associated report could not be found.")
            check(report.status == ReportStatus.OPEN.name) {
                "This item has already been marked as resolved."
            }

            val updated = request.copy(
                reporterConfirmedRecovery = true,
                updatedAtEpochMillis = nowProvider(),
            )
            resultingStatus = persistHandoverAndCompleteIfReady(updated, report, actorUserId)
        }
        resultingStatus
    }

    override suspend fun acknowledgeRecoveryAsRequester(
        requestId: Long,
        actorUserId: String,
    ): Result<RecoveryRequestStatus> = runCatching {
        require(actorUserId.isNotBlank()) { "You must be signed in to acknowledge recovery." }
        var resultingStatus = RecoveryRequestStatus.APPROVED
        runInTransaction {
            val request = recoveryRequestDao.getById(requestId)
                ?: error("Recovery request not found.")
            check(request.requesterId == actorUserId) {
                "Only the requester can acknowledge item receipt."
            }
            check(request.status == RecoveryRequestStatus.APPROVED.name) {
                "Only approved requests can be acknowledged."
            }
            val report = reportDao.getById(request.itemId)
                ?: error("Associated report could not be found.")
            check(report.status == ReportStatus.OPEN.name) {
                "This item has already been marked as resolved."
            }

            val updated = request.copy(
                requesterAcknowledgedRecovery = true,
                updatedAtEpochMillis = nowProvider(),
            )
            resultingStatus = persistHandoverAndCompleteIfReady(updated, report, actorUserId)
        }
        resultingStatus
    }

    private suspend fun persistHandoverAndCompleteIfReady(
        updatedRequest: RecoveryRequestEntity,
        report: ReportEntity,
        actorUserId: String,
    ): RecoveryRequestStatus {
        val now = nowProvider()
        return if (updatedRequest.reporterConfirmedRecovery && updatedRequest.requesterAcknowledgedRecovery) {
            recoveryRequestDao.update(
                updatedRequest.copy(
                    status = RecoveryRequestStatus.COMPLETED.name,
                    updatedAtEpochMillis = now,
                    syncState = SyncState.PENDING_UPLOAD.name,
                ),
            )
            if (report.ownerId == actorUserId) {
                reportDao.updateStatus(
                    reportId = report.id,
                    status = ReportStatus.RESOLVED.name,
                    updatedAtEpochMillis = now,
                )
            } else {
                reportDao.updateStatusSynced(
                    reportId = report.id,
                    status = ReportStatus.RESOLVED.name,
                    updatedAtEpochMillis = now,
                )
            }
            reportMatchDao?.deleteByReportId(report.id)

            // Reject any remaining pending claims for this item so no stale pending claims remain
            val otherPending = recoveryRequestDao.getPendingRequestsForItem(report.id)
            otherPending.filter { it.id != updatedRequest.id }.forEach { pending ->
                recoveryRequestDao.update(
                    pending.copy(
                        status = RecoveryRequestStatus.REJECTED.name,
                        updatedAtEpochMillis = now,
                        syncState = SyncState.PENDING_UPLOAD.name,
                    ),
                )
                val staleKey = "req_rejected_resolved:${pending.cloudId ?: pending.id}:${pending.requesterId}"
                notificationDao.insert(
                    NotificationEntity(
                        recipientId = pending.requesterId,
                        relatedReportId = report.id,
                        relatedRequestId = pending.id,
                        relatedMatchId = null,
                        destination = NotificationDestination.RECOVERY_REQUEST_DETAIL.name,
                        eventKey = staleKey,
                        type = NotificationType.REQUEST_REJECTED.name,
                        title = "Item already recovered",
                        message = "\"${report.title}\" was returned to its verified owner.",
                        isUnread = true,
                        createdAtEpochMillis = now,
                        cloudId = staleKey,
                        syncState = SyncState.PENDING_UPLOAD.name,
                    ),
                )
            }

            val recipients = setOf(updatedRequest.reporterId, updatedRequest.requesterId)
            recipients.forEach { recipient ->
                val recoveredKey = "item_recovered:${updatedRequest.cloudId ?: updatedRequest.id}:$recipient"
                notificationDao.insert(
                    NotificationEntity(
                        recipientId = recipient,
                        relatedReportId = report.id,
                        relatedRequestId = updatedRequest.id,
                        relatedMatchId = null,
                        destination = NotificationDestination.RECOVERY_REQUEST_DETAIL.name,
                        eventKey = recoveredKey,
                        type = NotificationType.ITEM_RECOVERED.name,
                        title = "Item successfully recovered",
                        message = "\"${report.title}\" has been returned and marked as Resolved.",
                        isUnread = true,
                        createdAtEpochMillis = now,
                        cloudId = recoveredKey,
                        syncState = SyncState.PENDING_UPLOAD.name,
                    ),
                )
            }
            RecoveryRequestStatus.COMPLETED
        } else {
            recoveryRequestDao.update(
                updatedRequest.copy(syncState = SyncState.PENDING_UPLOAD.name),
            )
            val reqKeyId = updatedRequest.cloudId ?: updatedRequest.id
            if (updatedRequest.reporterConfirmedRecovery && !updatedRequest.requesterAcknowledgedRecovery) {
                val key = "handover_reporter:$reqKeyId:${updatedRequest.requesterId}"
                notificationDao.insert(
                    NotificationEntity(
                        recipientId = updatedRequest.requesterId,
                        relatedReportId = report.id,
                        relatedRequestId = updatedRequest.id,
                        relatedMatchId = null,
                        destination = NotificationDestination.RECOVERY_REQUEST_DETAIL.name,
                        eventKey = key,
                        type = NotificationType.HANDOVER_CONFIRMED.name,
                        title = "Handover confirmed by reporter",
                        message = "The reporter confirmed returning \"${report.title}\". Acknowledge receipt to complete recovery.",
                        isUnread = true,
                        createdAtEpochMillis = now,
                        cloudId = key,
                        syncState = SyncState.PENDING_UPLOAD.name,
                    ),
                )
            } else if (updatedRequest.requesterAcknowledgedRecovery && !updatedRequest.reporterConfirmedRecovery) {
                val key = "handover_requester:$reqKeyId:${updatedRequest.reporterId}"
                notificationDao.insert(
                    NotificationEntity(
                        recipientId = updatedRequest.reporterId,
                        relatedReportId = report.id,
                        relatedRequestId = updatedRequest.id,
                        relatedMatchId = null,
                        destination = NotificationDestination.RECOVERY_REQUEST_DETAIL.name,
                        eventKey = key,
                        type = NotificationType.HANDOVER_CONFIRMED.name,
                        title = "Receipt acknowledged by requester",
                        message = "The requester acknowledged receiving \"${report.title}\". Confirm handover to resolve this report.",
                        isUnread = true,
                        createdAtEpochMillis = now,
                        cloudId = key,
                        syncState = SyncState.PENDING_UPLOAD.name,
                    ),
                )
            }
            RecoveryRequestStatus.APPROVED
        }
    }

    private fun combineRequestsWithReports(
        requests: List<RecoveryRequestEntity>,
        reports: List<ReportEntity>,
    ): List<RecoveryRequestWithItem> {
        val reportsById = reports.associateBy { it.id }
        return requests.mapNotNull { entity ->
            val report = reportsById[entity.itemId] ?: return@mapNotNull null
            toWithItem(entity, report)
        }
    }

    private fun toWithItem(
        entity: RecoveryRequestEntity,
        report: ReportEntity,
    ): RecoveryRequestWithItem {
        return RecoveryRequestWithItem(
            request = entity.toDomain(),
            itemTitle = report.title,
            itemKind = ReportKind.valueOf(report.kind),
            itemStatus = ReportStatus.valueOf(report.status),
            itemLocation = report.location,
            itemCategory = ItemCategory.fromStorageName(report.category),
        )
    }

    private companion object {
        const val MIN_EXPLANATION_LENGTH = 10
        const val MIN_VERIFICATION_LENGTH = 5
    }
}
