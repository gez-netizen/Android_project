package com.findit.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.findit.app.data.local.entity.NotificationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE recipientId = :recipientId ORDER BY createdAtEpochMillis DESC")
    fun observeByRecipient(recipientId: String): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM notifications WHERE id = :notificationId LIMIT 1")
    suspend fun getById(notificationId: Long): NotificationEntity?

    @Query("SELECT * FROM notifications WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getByCloudId(cloudId: String): NotificationEntity?

    @Query("SELECT * FROM notifications WHERE syncState != 'SYNCED'")
    suspend fun getPendingSync(): List<NotificationEntity>

    @Query("UPDATE notifications SET recipientId = :newUserId, syncState = 'PENDING_UPLOAD' WHERE recipientId = :oldUserId")
    suspend fun reassignRecipient(oldUserId: String, newUserId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: NotificationEntity): Long

    @Query("UPDATE notifications SET isUnread = 0, syncState = 'PENDING_UPLOAD' WHERE id = :notificationId")
    suspend fun markAsRead(notificationId: Long): Int

    @Query(
        "UPDATE notifications SET isUnread = 0, syncState = 'PENDING_UPLOAD' " +
            "WHERE id = :notificationId AND recipientId = :recipientId",
    )
    suspend fun markAsReadForRecipient(notificationId: Long, recipientId: String): Int

    @Query("UPDATE notifications SET isUnread = 0, syncState = 'PENDING_UPLOAD' WHERE recipientId = :recipientId AND isUnread = 1")
    suspend fun markAllAsRead(recipientId: String): Int

    @Query("UPDATE notifications SET cloudId = :cloudId, syncState = 'SYNCED' WHERE id = :notificationId")
    suspend fun markSynced(notificationId: Long, cloudId: String): Int

    @Query("DELETE FROM notifications WHERE recipientId = :recipientId")
    suspend fun clearForRecipient(recipientId: String): Int

    @Query("DELETE FROM notifications WHERE recipientId = :recipientId AND syncState = 'SYNCED'")
    suspend fun deleteSyncedForRecipient(recipientId: String): Int

    @Query("SELECT DISTINCT relatedReportId FROM notifications WHERE relatedReportId IS NOT NULL")
    suspend fun getReferencedReportIds(): List<Long>
}
