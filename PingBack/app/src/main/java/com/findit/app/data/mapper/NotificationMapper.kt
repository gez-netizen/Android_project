package com.findit.app.data.mapper

import com.findit.app.data.local.entity.NotificationEntity
import com.findit.app.domain.model.AppNotification
import com.findit.app.domain.model.NotificationType

fun NotificationEntity.toDomain(): AppNotification {
    return AppNotification(
        id = id,
        recipientId = recipientId,
        relatedReportId = relatedReportId,
        relatedRequestId = relatedRequestId,
        type = NotificationType.fromStorageName(type),
        title = title,
        message = message,
        isUnread = isUnread,
        createdAtEpochMillis = createdAtEpochMillis,
    )
}

fun AppNotification.toEntity(): NotificationEntity {
    return NotificationEntity(
        id = id,
        recipientId = recipientId,
        relatedReportId = relatedReportId,
        relatedRequestId = relatedRequestId,
        type = type.name,
        title = title,
        message = message,
        isUnread = isUnread,
        createdAtEpochMillis = createdAtEpochMillis,
    )
}
