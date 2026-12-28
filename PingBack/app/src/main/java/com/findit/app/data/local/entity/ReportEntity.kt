package com.findit.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reports")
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
)
