package com.findit.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "report_matches",
    foreignKeys = [
        ForeignKey(
            entity = ReportEntity::class,
            parentColumns = ["id"],
            childColumns = ["lostReportId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ReportEntity::class,
            parentColumns = ["id"],
            childColumns = ["foundReportId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["lostReportId", "foundReportId"], unique = true),
        Index(value = ["lostReportId"]),
        Index(value = ["foundReportId"]),
        Index(value = ["lostOwnerId"]),
        Index(value = ["foundOwnerId"]),
    ],
)
data class ReportMatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lostReportId: Long,
    val foundReportId: Long,
    val lostOwnerId: String,
    val foundOwnerId: String,
    val score: Int,
    val matchLevel: String,
    val reasonsText: String,
    val dismissedByLostOwner: Boolean = false,
    val dismissedByFoundOwner: Boolean = false,
    val notifiedLostOwner: Boolean = false,
    val notifiedFoundOwner: Boolean = false,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)
