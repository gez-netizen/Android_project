package com.findit.app.presentation.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.presentation.model.toFeedItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class ExploreViewModel(
    reportRepository: ReportRepository,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<ItemCategory?>(null)
    private val selectedKind = MutableStateFlow<ReportKind?>(null)
    private val selectedStatus = MutableStateFlow<ReportStatus?>(null)

    val uiState: StateFlow<ExploreUiState> = combine(
        reportRepository.observeReports(),
        searchQuery,
        selectedCategory,
        selectedKind,
        selectedStatus,
    ) { reports, query, category, kind, status ->
        val sorted = reports.sortedByDescending { it.reportedAtEpochMillis }
        val trimmed = query.trim()

        val filtered = sorted.filter { report ->
            val matchesCategory = category == null || report.category == category
            val matchesKind = kind == null || report.kind == kind
            val matchesStatus = status == null || report.status == status
            val matchesQuery = trimmed.isEmpty() ||
                report.title.contains(trimmed, ignoreCase = true) ||
                report.description.contains(trimmed, ignoreCase = true) ||
                report.location.contains(trimmed, ignoreCase = true)
            matchesCategory && matchesKind && matchesStatus && matchesQuery
        }.map { it.toFeedItem() }

        ExploreUiState(
            searchQuery = query,
            selectedCategory = category,
            selectedKind = kind,
            selectedStatus = status,
            totalReportCount = sorted.size,
            items = filtered,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExploreUiState(),
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onCategorySelected(category: ItemCategory?) {
        selectedCategory.value = category
    }

    fun onKindSelected(kind: ReportKind?) {
        selectedKind.value = kind
    }

    fun onStatusSelected(status: ReportStatus?) {
        selectedStatus.value = status
    }

    fun clearFilters() {
        searchQuery.value = ""
        selectedCategory.value = null
        selectedKind.value = null
        selectedStatus.value = null
    }

    companion object {
        fun factory(reportRepository: ReportRepository): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    ExploreViewModel(reportRepository)
                }
            }
        }
    }
}
