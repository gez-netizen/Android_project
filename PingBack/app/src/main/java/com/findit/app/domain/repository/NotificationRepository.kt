package com.findit.app.domain.repository

import com.findit.app.domain.model.AppNotification
import kotlinx.coroutines.flow.Flow

interface NotificationRepository {
    fun observeNotifications(recipientId: String): Flow<List<AppNotification>>

    suspend fun createNotification(notification: AppNotification): Long

    suspend fun markAsRead(notificationId: Long)

    suspend fun markAllAsRead(recipientId: String)

    suspend fun clearAll(recipientId: String)
}
