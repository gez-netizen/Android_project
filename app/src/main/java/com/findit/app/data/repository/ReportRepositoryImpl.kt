package com.findit.app.data.repository

import com.findit.app.data.local.dao.NotificationDao
import com.findit.app.data.local.dao.RecoveryRequestDao
import com.findit.app.data.local.dao.ReportDao
import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.data.mapper.toDomain
import com.findit.app.data.mapper.toEntity
import com.findit.app.domain.model.NotificationDestination
import com.findit.app.domain.model.NotificationType
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.SyncState
import com.findit.app.domain.repository.ReportRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class ReportRepositoryImpl(
    private val reportDao: ReportDao,
    private val recoveryRequestDao: RecoveryRequestDao? = null,
    private val notificationDao: NotificationDao? = null,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) : ReportRepository {

    override fun observeReports(): Flow<List<Report>> {
        return reportDao.observeAll().map { entities ->
            entities.map { entity -> entity.toDomain() }
        }
    }

    override fun observeReportsByOwner(ownerId: String): Flow<List<Report>> {
        return reportDao.observeByOwner(ownerId).map { entities ->
            entities.map { entity -> entity.toDomain() }
        }
    }

    override fun observeReportById(reportId: Long): Flow<Report?> {
        return reportDao.observeById(reportId).map { entity -> entity?.toDomain() }
    }

    override suspend fun getReportById(reportId: Long): Report? {
        return reportDao.getById(reportId)?.toDomain()
    }

    override suspend fun addReport(report: Report): Long {
        val normalized = report.copy(
            cloudId = report.cloudId ?: UUID.randomUUID().toString(),
            syncState = if (report.syncState == SyncState.SYNCED) SyncState.SYNCED else SyncState.PENDING_UPLOAD,
            isDeletedLocally = false,
        )
        return reportDao.insert(normalized.toEntity())
    }

    override suspend fun updateReport(report: Report): Boolean {
        val normalized = report.copy(
            cloudId = report.cloudId ?: UUID.randomUUID().toString(),
            syncState = SyncState.PENDING_UPLOAD,
        )
        return reportDao.update(normalized.toEntity()) > 0
    }

    override suspend fun updateReportStatus(reportId: Long, status: ReportStatus): Boolean {
        return reportDao.updateStatus(
            reportId = reportId,
            status = status.name,
            updatedAtEpochMillis = nowProvider(),
        ) > 0
    }

    override suspend fun deleteReport(reportId: Long): Boolean {
        return reportDao.deleteById(reportId) > 0
    }

    override suspend fun updateReportForOwner(report: Report, actorUserId: String): Result<Unit> = runCatching {
        require(actorUserId.isNotBlank()) { "You must be signed in to edit a report." }
        val existing = reportDao.getById(report.id)
            ?: error("Report could not be found.")
        check(existing.ownerId == actorUserId) {
            "You do not have permission to edit another user's report."
        }
        val imageChanged = existing.imageUri != report.imageUri
        val safeReport = report.copy(
            ownerId = existing.ownerId,
            cloudId = existing.cloudId ?: UUID.randomUUID().toString(),
            cloudImagePath = if (imageChanged && report.imageUri != null) null else existing.cloudImagePath,
            syncState = SyncState.PENDING_UPLOAD,
            isDeletedLocally = false,
        )
        check(reportDao.update(safeReport.toEntity()) > 0) {
            "Could not update this report."
        }
    }

    override suspend fun updateReportStatusForOwner(
        reportId: Long,
        status: ReportStatus,
        actorUserId: String,
    ): Result<Unit> = runCatching {
        require(actorUserId.isNotBlank()) { "You must be signed in to update a report." }
        val existing = reportDao.getById(reportId)
            ?: error("Report could not be found.")
        check(existing.ownerId == actorUserId) {
            "You do not have permission to update another user's report."
        }
        val now = nowProvider()
        check(
            reportDao.updateStatus(
                reportId = reportId,
                status = status.name,
                updatedAtEpochMillis = now,
            ) > 0,
        ) {
            "Unable to update report status."
        }
        if (existing.status != status.name && recoveryRequestDao != null && notificationDao != null) {
            val activeRequests = recoveryRequestDao.getActiveRequestsForItem(reportId)
            activeRequests
                .filter { it.requesterId != actorUserId }
                .forEach { request ->
                    val statusVerb = if (status == ReportStatus.RESOLVED) "resolved" else "reopened"
                    val statusKey = "report_status:${existing.cloudId ?: reportId}:${status.name}:$now:${request.requesterId}"
                    notificationDao.insert(
                        NotificationEntity(
                            recipientId = request.requesterId,
                            relatedReportId = reportId,
                            relatedRequestId = request.id,
                            relatedMatchId = null,
                            destination = NotificationDestination.REPORT_DETAIL.name,
                            eventKey = statusKey,
                            type = NotificationType.REPORT_STATUS_CHANGED.name,
                            title = "Report $statusVerb",
                            message = "\"${existing.title}\" was marked as ${status.label} by its reporter.",
                            isUnread = true,
                            createdAtEpochMillis = now,
                            cloudId = statusKey,
                        ),
                    )
                }
        }
    }

    override suspend fun deleteReportForOwner(reportId: Long, actorUserId: String): Result<Unit> = runCatching {
        require(actorUserId.isNotBlank()) { "You must be signed in to delete a report." }
        val existing = reportDao.getById(reportId)
            ?: error("Report could not be found.")
        check(existing.ownerId == actorUserId) {
            "You do not have permission to delete another user's report."
        }
        val deleted = if (existing.syncState == SyncState.SYNCED.name && !existing.cloudId.isNullOrBlank()) {
            reportDao.markDeletedLocally(reportId, nowProvider()) > 0
        } else {
            reportDao.deleteById(reportId) > 0
        }
        check(deleted) {
            "Report could not be deleted."
        }
    }
}
