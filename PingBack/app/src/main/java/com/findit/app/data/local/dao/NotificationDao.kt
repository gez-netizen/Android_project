package com.findit.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.findit.app.data.local.entity.NotificationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE recipientId = :recipientId ORDER BY createdAtEpochMillis DESC")
    fun observeByRecipient(recipientId: String): Flow<List<NotificationEntity>>

    @Insert
    suspend fun insert(entity: NotificationEntity): Long

    @Query("UPDATE notifications SET isUnread = 0 WHERE id = :notificationId")
    suspend fun markAsRead(notificationId: Long): Int

    @Query("UPDATE notifications SET isUnread = 0 WHERE recipientId = :recipientId AND isUnread = 1")
    suspend fun markAllAsRead(recipientId: String): Int

    @Query("DELETE FROM notifications WHERE recipientId = :recipientId")
    suspend fun clearForRecipient(recipientId: String): Int
}
