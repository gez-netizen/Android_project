package com.findit.app.data.mapper

import com.findit.app.data.local.entity.RecoveryRequestEntity
import com.findit.app.domain.model.RecoveryRequest
import com.findit.app.domain.model.RecoveryRequestStatus

fun RecoveryRequestEntity.toDomain(): RecoveryRequest {
    return RecoveryRequest(
        id = id,
        itemId = itemId,
        requesterId = requesterId,
        reporterId = reporterId,
        message = message,
        privateVerificationDetails = privateVerificationDetails,
        additionalNote = additionalNote,
        status = RecoveryRequestStatus.fromStorageName(status),
        reporterConfirmedRecovery = reporterConfirmedRecovery,
        requesterAcknowledgedRecovery = requesterAcknowledgedRecovery,
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis,
    )
}

fun RecoveryRequest.toEntity(): RecoveryRequestEntity {
    return RecoveryRequestEntity(
        id = id,
        itemId = itemId,
        requesterId = requesterId,
        reporterId = reporterId,
        message = message,
        privateVerificationDetails = privateVerificationDetails,
        additionalNote = additionalNote,
        status = status.name,
        reporterConfirmedRecovery = reporterConfirmedRecovery,
        requesterAcknowledgedRecovery = requesterAcknowledgedRecovery,
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis,
    )
}
