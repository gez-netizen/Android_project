package com.findit.app.domain.model

/**
 * Represents an ownership recovery claim submitted for a reported Lost or Found item.
 */
data class RecoveryRequest(
    val id: Long = 0,
    val itemId: Long,
    val requesterId: String,
    val reporterId: String,
    val message: String,
    val privateVerificationDetails: String,
    val additionalNote: String? = null,
    val status: RecoveryRequestStatus = RecoveryRequestStatus.PENDING,
    val reporterConfirmedRecovery: Boolean = false,
    val requesterAcknowledgedRecovery: Boolean = false,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long = createdAtEpochMillis,
    val cloudId: String? = null,
    val itemCloudId: String? = null,
    val syncState: SyncState = SyncState.PENDING_UPLOAD,
)

enum class RecoveryRequestStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    COMPLETED("Completed"),
    ;

    companion object {
        fun fromStorageName(raw: String?): RecoveryRequestStatus {
            return entries.firstOrNull { it.name == raw } ?: PENDING
        }
    }
}

/**
 * Combined domain view of a [RecoveryRequest] and its associated [Report] metadata
 * so list and detail screens do not issue separate queries.
 */
data class RecoveryRequestWithItem(
    val request: RecoveryRequest,
    val itemTitle: String,
    val itemKind: ReportKind,
    val itemStatus: ReportStatus,
    val itemLocation: String,
    val itemCategory: ItemCategory,
)
