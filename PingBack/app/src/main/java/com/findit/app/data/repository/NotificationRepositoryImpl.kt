package com.findit.app.data.repository

import com.findit.app.data.local.dao.NotificationDao
import com.findit.app.data.mapper.toDomain
import com.findit.app.data.mapper.toEntity
import com.findit.app.domain.model.AppNotification
import com.findit.app.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class NotificationRepositoryImpl(
    private val notificationDao: NotificationDao,
) : NotificationRepository {

    override fun observeNotifications(recipientId: String): Flow<List<AppNotification>> {
        return notificationDao.observeByRecipient(recipientId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun createNotification(notification: AppNotification): Long {
        return notificationDao.insert(notification.toEntity())
    }

    override suspend fun markAsRead(notificationId: Long) {
        notificationDao.markAsRead(notificationId)
    }

    override suspend fun markAllAsRead(recipientId: String) {
        notificationDao.markAllAsRead(recipientId)
    }

    override suspend fun clearAll(recipientId: String) {
        notificationDao.clearForRecipient(recipientId)
    }
}
