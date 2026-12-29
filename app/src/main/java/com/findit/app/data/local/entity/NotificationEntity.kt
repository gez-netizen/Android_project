package com.findit.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.findit.app.domain.model.SyncState

@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["recipientId"]),
        Index(value = ["recipientId", "eventKey"], unique = true),
        Index(value = ["cloudId"], unique = true),
    ],
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipientId: String,
    val relatedReportId: Long?,
    val relatedRequestId: Long?,
    val relatedMatchId: Long? = null,
    val destination: String? = null,
    val eventKey: String? = null,
    val type: String,
    val title: String,
    val message: String,
    val isUnread: Boolean = true,
    val createdAtEpochMillis: Long,
    val cloudId: String? = null,
    val syncState: String = SyncState.PENDING_UPLOAD.name,
)
