package com.findit.app.presentation.reports

import com.findit.app.domain.model.ReportKind
import com.findit.app.presentation.model.ReportFeedItem

data class MyReportsUiState(
    val selectedSegment: ReportKind = ReportKind.LOST,
    val lostReports: List<ReportFeedItem> = emptyList(),
    val foundReports: List<ReportFeedItem> = emptyList(),
    val isGuestDemo: Boolean = false,
    val isLoading: Boolean = true,
) {
    val activeReports: List<ReportFeedItem>
        get() = when (selectedSegment) {
            ReportKind.LOST -> lostReports
            ReportKind.FOUND -> foundReports
        }
}
