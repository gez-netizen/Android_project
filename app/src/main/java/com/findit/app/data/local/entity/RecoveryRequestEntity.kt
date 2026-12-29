package com.findit.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.findit.app.domain.model.SyncState

@Entity(
    tableName = "recovery_requests",
    foreignKeys = [
        ForeignKey(
            entity = ReportEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["itemId"]),
        Index(value = ["requesterId"]),
        Index(value = ["reporterId"]),
        Index(value = ["itemId", "requesterId"]),
        Index(value = ["cloudId"], unique = true),
    ],
)
data class RecoveryRequestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val requesterId: String,
    val reporterId: String,
    val message: String,
    val privateVerificationDetails: String,
    val additionalNote: String?,
    val status: String,
    val reporterConfirmedRecovery: Boolean = false,
    val requesterAcknowledgedRecovery: Boolean = false,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val cloudId: String? = null,
    val itemCloudId: String? = null,
    val syncState: String = SyncState.PENDING_UPLOAD.name,
)
