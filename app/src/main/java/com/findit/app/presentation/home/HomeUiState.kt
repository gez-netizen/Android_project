package com.findit.app.presentation.home

import com.findit.app.domain.model.CloudSyncStatus
import com.findit.app.domain.model.ItemCategory
import com.findit.app.presentation.model.ReportFeedItem

/**
 * Everything the home dashboard needs to draw.
 * The screen does not read the database directly.
 */
data class HomeUiState(
    val greetingName: String? = null,
    val openReportCount: Int = 0,
    val totalReportCount: Int = 0,
    val potentialMatchesCount: Int = 0,
    val syncStatus: CloudSyncStatus = CloudSyncStatus.LocalOnly,
    val searchQuery: String = "",
    val selectedCategory: ItemCategory? = null,
    val recentItems: List<ReportFeedItem> = emptyList(),
    val isLoading: Boolean = true,
) {
    val hasActiveFilters: Boolean
        get() = searchQuery.isNotBlank() || selectedCategory != null
}
