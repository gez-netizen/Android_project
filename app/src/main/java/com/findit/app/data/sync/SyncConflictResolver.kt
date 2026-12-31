package com.findit.app.data.sync

import com.findit.app.data.local.entity.RecoveryRequestEntity
import com.findit.app.data.local.entity.ReportEntity
import com.findit.app.data.remote.CloudRecoveryRequestDto
import com.findit.app.data.remote.CloudReportDto
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.SyncState

sealed interface ReportMergeDecision {
    data object InsertRemote : ReportMergeDecision
    data object ApplyRemote : ReportMergeDecision
    data object KeepLocal : ReportMergeDecision
    data object DeleteLocal : ReportMergeDecision
}

data class RecoveryRequestMergeDecision(
    val action: Action,
    val mergedReporterConfirmed: Boolean,
    val mergedRequesterAcknowledged: Boolean,
    val mergedStatus: String,
) {
    enum class Action {
        INSERT_REMOTE,
        APPLY_REMOTE,
        KEEP_LOCAL,
    }
}

/**
 * Deterministic, timestamp-based conflict resolver for offline-first synchronization.
 *
 * Rules:
 * 1. Remote deletion by owner wins cleanly so deleted reports do not resurrect.
 * 2. Pending local edits win ONLY when `local.updatedAtEpochMillis > remote.updatedAtEpochMillis`.
 * 3. Otherwise newer or equal remote cloud state wins without overwriting fresh cloud updates.
 * 4. Recovery request confirmation flags are monotonic (once true, never revert to false)
 *    and terminal states (`COMPLETED`, `REJECTED`) cannot be downgraded.
 */
object SyncConflictResolver {

    fun resolveReportConflict(
        local: ReportEntity?,
        remote: CloudReportDto,
    ): ReportMergeDecision {
        if (remote.isDeleted) {
            return ReportMergeDecision.DeleteLocal
        }
        if (local == null) {
            return ReportMergeDecision.InsertRemote
        }
        if (local.syncState == SyncState.PENDING_DELETE.name) {
            return ReportMergeDecision.KeepLocal
        }
        val hasPendingLocalImage = !local.imageUri.isNullOrBlank() &&
            local.cloudImagePath.isNullOrBlank() &&
            remote.cloudImagePath.isNullOrBlank()
        if (local.syncState == SyncState.PENDING_UPLOAD.name &&
            (local.updatedAtEpochMillis > remote.updatedAtEpochMillis ||
                (hasPendingLocalImage && local.updatedAtEpochMillis >= remote.updatedAtEpochMillis))
        ) {
            return ReportMergeDecision.KeepLocal
        }
        return ReportMergeDecision.ApplyRemote
    }

    fun resolveRecoveryRequestConflict(
        local: RecoveryRequestEntity?,
        remote: CloudRecoveryRequestDto,
    ): RecoveryRequestMergeDecision {
        if (local == null) {
            return RecoveryRequestMergeDecision(
                action = RecoveryRequestMergeDecision.Action.INSERT_REMOTE,
                mergedReporterConfirmed = remote.reporterConfirmedRecovery,
                mergedRequesterAcknowledged = remote.requesterAcknowledgedRecovery,
                mergedStatus = remote.status,
            )
        }

        val mergedReporterConfirmed = local.reporterConfirmedRecovery || remote.reporterConfirmedRecovery
        val mergedRequesterAcknowledged = local.requesterAcknowledgedRecovery || remote.requesterAcknowledgedRecovery

        val localIsTerminal = local.status == RecoveryRequestStatus.COMPLETED.name ||
            local.status == RecoveryRequestStatus.REJECTED.name
        val remoteIsTerminal = remote.status == RecoveryRequestStatus.COMPLETED.name ||
            remote.status == RecoveryRequestStatus.REJECTED.name

        val keepLocal = local.syncState == SyncState.PENDING_UPLOAD.name &&
            local.updatedAtEpochMillis > remote.updatedAtEpochMillis &&
            !remoteIsTerminal

        val baseStatus = when {
            mergedReporterConfirmed && mergedRequesterAcknowledged -> RecoveryRequestStatus.COMPLETED.name
            remote.status == RecoveryRequestStatus.COMPLETED.name -> RecoveryRequestStatus.COMPLETED.name
            local.status == RecoveryRequestStatus.COMPLETED.name -> RecoveryRequestStatus.COMPLETED.name
            remoteIsTerminal && !localIsTerminal -> remote.status
            keepLocal -> local.status
            else -> remote.status
        }

        return RecoveryRequestMergeDecision(
            action = if (keepLocal) {
                RecoveryRequestMergeDecision.Action.KEEP_LOCAL
            } else {
                RecoveryRequestMergeDecision.Action.APPLY_REMOTE
            },
            mergedReporterConfirmed = mergedReporterConfirmed,
            mergedRequesterAcknowledged = mergedRequesterAcknowledged,
            mergedStatus = baseStatus,
        )
    }
}
