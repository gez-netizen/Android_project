package com.findit.app.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.presentation.model.toFeedItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Turns live Room repository data and home filter selections into [HomeUiState].
 */
class HomeViewModel(
    reportRepository: ReportRepository,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<ItemCategory?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        reportRepository.observeReports(),
        searchQuery,
        selectedCategory,
    ) { reports, query, category ->
        val sortedReports = reports.sortedByDescending { it.reportedAtEpochMillis }
        val trimmed = query.trim()

        val filtered = sortedReports.filter { report ->
            val matchesCategory = category == null || report.category == category
            val matchesQuery = trimmed.isEmpty() ||
                report.title.contains(trimmed, ignoreCase = true) ||
                report.description.contains(trimmed, ignoreCase = true) ||
                report.location.contains(trimmed, ignoreCase = true)
            matchesCategory && matchesQuery
        }.take(6).map { it.toFeedItem() }

        HomeUiState(
            openReportCount = sortedReports.count { it.status == ReportStatus.OPEN },
            totalReportCount = sortedReports.size,
            searchQuery = query,
            selectedCategory = category,
            recentItems = filtered,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onCategorySelected(category: ItemCategory?) {
        selectedCategory.value = category
    }

    fun clearFilters() {
        searchQuery.value = ""
        selectedCategory.value = null
    }

    companion object {
        fun factory(reportRepository: ReportRepository): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    HomeViewModel(reportRepository)
                }
            }
        }
    }
}
