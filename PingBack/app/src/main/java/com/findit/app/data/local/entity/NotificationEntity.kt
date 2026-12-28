package com.findit.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["recipientId"]),
    ],
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipientId: String,
    val relatedReportId: Long?,
    val relatedRequestId: Long?,
    val type: String,
    val title: String,
    val message: String,
    val isUnread: Boolean = true,
    val createdAtEpochMillis: Long,
)
