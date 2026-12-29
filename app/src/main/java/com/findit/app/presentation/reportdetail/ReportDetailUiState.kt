package com.findit.app.presentation.reportdetail

import com.findit.app.domain.model.RecoveryRequest
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportStatus

data class ReportDetailUiState(
    val report: Report? = null,
    val activeUserId: String = "",
    val itemRequests: List<RecoveryRequest> = emptyList(),
    val isLoading: Boolean = true,
    val isMutating: Boolean = false,
    val actionError: String? = null,
    val statusMessage: String? = null,
    val isDeleted: Boolean = false,
) {
    val isOwner: Boolean
        get() = activeUserId.isNotBlank() && report != null && report.ownerId == activeUserId

    val activeRequestByCurrentUser: RecoveryRequest?
        get() = if (activeUserId.isBlank()) {
            null
        } else {
            itemRequests.firstOrNull {
                it.requesterId == activeUserId &&
                    (it.status == RecoveryRequestStatus.PENDING || it.status == RecoveryRequestStatus.APPROVED)
            }
        }

    val canRequestRecovery: Boolean
        get() = activeUserId.isNotBlank() &&
            report != null &&
            !isOwner &&
            report.status == ReportStatus.OPEN &&
            activeRequestByCurrentUser == null

    val pendingIncomingCount: Int
        get() = itemRequests.count { it.status == RecoveryRequestStatus.PENDING }
}
