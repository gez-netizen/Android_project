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

    override suspend fun getNotificationById(notificationId: Long): AppNotification? {
        return notificationDao.getById(notificationId)?.toDomain()
    }

    override suspend fun createNotification(notification: AppNotification): Long {
        return notificationDao.insert(notification.toEntity())
    }

    override suspend fun markAsRead(notificationId: Long) {
        notificationDao.markAsRead(notificationId)
    }

    override suspend fun markAsReadForRecipient(notificationId: Long, recipientId: String): Result<Unit> = runCatching {
        require(recipientId.isNotBlank()) { "You must be signed in to manage notifications." }
        val existing = notificationDao.getById(notificationId) ?: return@runCatching
        check(existing.recipientId == recipientId) {
            "You do not have permission to access another user's notification."
        }
        notificationDao.markAsReadForRecipient(notificationId, recipientId)
    }

    override suspend fun markAllAsRead(recipientId: String) {
        notificationDao.markAllAsRead(recipientId)
    }

    override suspend fun clearAll(recipientId: String) {
        notificationDao.clearForRecipient(recipientId)
    }
}
