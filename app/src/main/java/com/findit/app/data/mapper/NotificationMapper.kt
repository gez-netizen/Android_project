package com.findit.app.data.mapper

import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.domain.model.AppNotification
import com.findit.app.domain.model.NotificationDestination
import com.findit.app.domain.model.NotificationType
import com.findit.app.domain.model.SyncState

fun NotificationEntity.toDomain(): AppNotification {
    return AppNotification(
        id = id,
        recipientId = recipientId,
        relatedReportId = relatedReportId,
        relatedRequestId = relatedRequestId,
        relatedMatchId = relatedMatchId,
        destination = NotificationDestination.fromStorageName(destination),
        eventKey = eventKey,
        type = NotificationType.fromStorageName(type),
        title = title,
        message = message,
        isUnread = isUnread,
        createdAtEpochMillis = createdAtEpochMillis,
        cloudId = cloudId,
        syncState = SyncState.fromStorageName(syncState),
    )
}

fun AppNotification.toEntity(): NotificationEntity {
    return NotificationEntity(
        id = id,
        recipientId = recipientId,
        relatedReportId = relatedReportId,
        relatedRequestId = relatedRequestId,
        relatedMatchId = relatedMatchId,
        destination = resolveDestination().name,
        eventKey = eventKey,
        type = type.name,
        title = title,
        message = message,
        isUnread = isUnread,
        createdAtEpochMillis = createdAtEpochMillis,
        cloudId = cloudId,
        syncState = syncState.name,
    )
}
