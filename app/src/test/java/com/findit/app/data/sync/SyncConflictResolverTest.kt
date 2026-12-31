package com.findit.app.data.sync

import com.findit.app.data.local.entity.RecoveryRequestEntity
import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.data.remote.CloudRecoveryRequestDto
import com.findit.app.data.remote.CloudReportDto
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncConflictResolverTest {

    private fun reportEntity(
        updatedAt: Long,
        syncState: SyncState = SyncState.SYNCED,
        isDeletedLocally: Boolean = false,
    ) = ReportEntity(
        id = 1L,
        title = "Black Wallet",
        description = "Leather bifold wallet",
        category = "WALLET_IDS",
        kind = "LOST",
        status = "OPEN",
        location = "Library",
        eventDateEpochMillis = 10_000L,
        identifyingCharacteristics = "Blue stripe",
        imageUri = null,
        reward = null,
        ownerId = "uid_1",
        reportedAtEpochMillis = 10_000L,
        updatedAtEpochMillis = updatedAt,
        cloudId = "cloud_r_1",
        cloudImagePath = null,
        syncState = syncState.name,
        isDeletedLocally = isDeletedLocally,
    )

    private fun remoteReport(
        updatedAt: Long,
        isDeleted: Boolean = false,
    ) = CloudReportDto(
        cloudId = "cloud_r_1",
        title = "Black Wallet Remote",
        description = "Leather bifold wallet",
        category = "WALLET_IDS",
        kind = "LOST",
        status = "OPEN",
        location = "Student Center",
        eventDateEpochMillis = 10_000L,
        identifyingCharacteristics = "Blue stripe",
        cloudImagePath = null,
        reward = null,
        ownerId = "uid_1",
        reportedAtEpochMillis = 10_000L,
        updatedAtEpochMillis = updatedAt,
        isDeleted = isDeleted,
    )

    private fun recoveryEntity(
        status: RecoveryRequestStatus,
        updatedAt: Long,
        reporterConfirmed: Boolean = false,
        requesterAcknowledged: Boolean = false,
        syncState: SyncState = SyncState.SYNCED,
    ) = RecoveryRequestEntity(
        id = 10L,
        itemId = 1L,
        requesterId = "uid_req",
        reporterId = "uid_rep",
        message = "My wallet",
        privateVerificationDetails = "Card ending 4421",
        additionalNote = null,
        status = status.name,
        reporterConfirmedRecovery = reporterConfirmed,
        requesterAcknowledgedRecovery = requesterAcknowledged,
        createdAtEpochMillis = 10_000L,
        updatedAtEpochMillis = updatedAt,
        cloudId = "cloud_req_1",
        itemCloudId = "cloud_r_1",
        syncState = syncState.name,
    )

    private fun remoteRecovery(
        status: RecoveryRequestStatus,
        updatedAt: Long,
        reporterConfirmed: Boolean = false,
        requesterAcknowledged: Boolean = false,
    ) = CloudRecoveryRequestDto(
        cloudId = "cloud_req_1",
        itemCloudId = "cloud_r_1",
        requesterId = "uid_req",
        reporterId = "uid_rep",
        message = "My wallet",
        privateVerificationDetails = "Card ending 4421",
        additionalNote = null,
        status = status.name,
        reporterConfirmedRecovery = reporterConfirmed,
        requesterAcknowledgedRecovery = requesterAcknowledged,
        createdAtEpochMillis = 10_000L,
        updatedAtEpochMillis = updatedAt,
    )

    @Test
    fun remoteDeletedReportWinsOverStaleOrPendingLocalEdit() {
        val local = reportEntity(updatedAt = 99_000L, syncState = SyncState.PENDING_UPLOAD)
        val remote = remoteReport(updatedAt = 50_000L, isDeleted = true)

        assertEquals(ReportMergeDecision.DeleteLocal, SyncConflictResolver.resolveReportConflict(local, remote))
    }

    @Test
    fun newerPendingLocalEditIsPreservedOverOlderCloudVersion() {
        val local = reportEntity(updatedAt = 50_000L, syncState = SyncState.PENDING_UPLOAD)
        val remote = remoteReport(updatedAt = 40_000L)

        assertEquals(ReportMergeDecision.KeepLocal, SyncConflictResolver.resolveReportConflict(local, remote))
    }

    @Test
    fun newerCloudVersionOverridesOlderLocalPendingEdit() {
        val local = reportEntity(updatedAt = 40_000L, syncState = SyncState.PENDING_UPLOAD)
        val remote = remoteReport(updatedAt = 60_000L)

        assertEquals(ReportMergeDecision.ApplyRemote, SyncConflictResolver.resolveReportConflict(local, remote))
    }

    @Test
    fun missingLocalReportInsertsRemoteVersion() {
        val remote = remoteReport(updatedAt = 60_000L)

        assertEquals(ReportMergeDecision.InsertRemote, SyncConflictResolver.resolveReportConflict(null, remote))
    }

    @Test
    fun pendingLocalImageWithEqualTimestampIsPreservedOverCloudEchoWithoutImage() {
        val local = reportEntity(updatedAt = 50_000L, syncState = SyncState.PENDING_UPLOAD)
            .copy(imageUri = "/local/photo.jpg", cloudImagePath = null)
        val remote = remoteReport(updatedAt = 50_000L)

        assertEquals(ReportMergeDecision.KeepLocal, SyncConflictResolver.resolveReportConflict(local, remote))
    }

    @Test
    fun recoveryConfirmationsAreMonotonicAndCompleteWhenBothPartiesConfirm() {
        val local = recoveryEntity(
            status = RecoveryRequestStatus.APPROVED,
            updatedAt = 70_000L,
            reporterConfirmed = true,
            requesterAcknowledged = false,
            syncState = SyncState.PENDING_UPLOAD,
        )
        val remote = remoteRecovery(
            status = RecoveryRequestStatus.APPROVED,
            updatedAt = 80_000L,
            reporterConfirmed = false,
            requesterAcknowledged = true,
        )

        val decision = SyncConflictResolver.resolveRecoveryRequestConflict(local, remote)

        assertTrue(decision.mergedReporterConfirmed)
        assertTrue(decision.mergedRequesterAcknowledged)
        assertEquals(RecoveryRequestStatus.COMPLETED.name, decision.mergedStatus)
    }

    @Test
    fun terminalCompletedCloudStateCannotBeDowngradedByPendingLocalEdit() {
        val local = recoveryEntity(
            status = RecoveryRequestStatus.APPROVED,
            updatedAt = 90_000L,
            syncState = SyncState.PENDING_UPLOAD,
        )
        val remote = remoteRecovery(
            status = RecoveryRequestStatus.COMPLETED,
            updatedAt = 50_000L,
            reporterConfirmed = true,
            requesterAcknowledged = true,
        )

        val decision = SyncConflictResolver.resolveRecoveryRequestConflict(local, remote)

        assertEquals(RecoveryRequestMergeDecision.Action.APPLY_REMOTE, decision.action)
        assertEquals(RecoveryRequestStatus.COMPLETED.name, decision.mergedStatus)
    }
}
