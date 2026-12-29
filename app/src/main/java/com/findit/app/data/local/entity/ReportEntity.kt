package com.findit.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.findit.app.domain.model.SyncState

@Entity(
    tableName = "reports",
    indices = [
        Index(value = ["ownerId"]),
        Index(value = ["cloudId"], unique = true),
    ],
)
data class ReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String,
    val category: String,
    val kind: String,
    val status: String,
    val location: String,
    val eventDateEpochMillis: Long,
    val identifyingCharacteristics: String?,
    val imageUri: String?,
    val reward: String?,
    val ownerId: String,
    val reportedAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val cloudId: String? = null,
    val cloudImagePath: String? = null,
    val syncState: String = SyncState.PENDING_UPLOAD.name,
    val isDeletedLocally: Boolean = false,
)
