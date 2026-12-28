package com.findit.app.presentation.explore

import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.presentation.model.ReportFeedItem

data class ExploreUiState(
    val searchQuery: String = "",
    val selectedCategory: ItemCategory? = null,
    val selectedKind: ReportKind? = null,
    val selectedStatus: ReportStatus? = null,
    val totalReportCount: Int = 0,
    val items: List<ReportFeedItem> = emptyList(),
    val isLoading: Boolean = true,
) {
    val hasActiveFilters: Boolean
        get() = searchQuery.isNotBlank() ||
            selectedCategory != null ||
            selectedKind != null ||
            selectedStatus != null
}
