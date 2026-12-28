package com.findit.app.presentation.model

import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.presentation.util.formatRelativeTime

/**
 * UI projection of a persisted [Report] used in Home, Explore, and My Reports.
 */
data class ReportFeedItem(
    val id: Long,
    val title: String,
    val description: String,
    val category: ItemCategory,
    val kind: ReportKind,
    val status: ReportStatus,
    val location: String,
    val timeLabel: String,
    val imageUri: String?,
    val reward: String?,
)

fun Report.toFeedItem(nowMillis: Long = System.currentTimeMillis()): ReportFeedItem {
    return ReportFeedItem(
        id = id,
        title = title,
        description = description,
        category = category,
        kind = kind,
        status = status,
        location = location,
        timeLabel = formatRelativeTime(reportedAtEpochMillis, nowMillis),
        imageUri = imageUri,
        reward = reward,
    )
}
