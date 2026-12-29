package com.findit.app.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.AuthState
import com.findit.app.domain.model.CloudSyncStatus
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.repository.MatchRepository
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.service.AuthService
import com.findit.app.presentation.model.toFeedItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Turns live Room repository data and home filter selections into [HomeUiState].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    reportRepository: ReportRepository,
    authService: AuthService? = null,
    matchRepository: MatchRepository? = null,
    private val syncCoordinator: SyncCoordinator? = null,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<ItemCategory?>(null)
    private val authFlow = authService?.authState ?: flowOf(AuthState.Unauthenticated)
    private val syncFlow = syncCoordinator?.syncStatus ?: flowOf(CloudSyncStatus.LocalOnly)

    private val matchesCountFlow = authFlow
        .map { (it as? AuthState.Authenticated)?.user?.id.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { userId ->
            if (userId.isBlank() || matchRepository == null) {
                flowOf(0)
            } else {
                matchRepository.observeMatchesForUser(userId).map { it.size }
            }
        }

    val uiState: StateFlow<HomeUiState> = combine(
        reportRepository.observeReports(),
        searchQuery,
        selectedCategory,
        authFlow,
        matchesCountFlow,
        syncFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val reports = values[0] as List<com.findit.app.domain.model.Report>
        val query = values[1] as String
        val category = values[2] as ItemCategory?
        val auth = values[3] as AuthState
        val matchesCount = values[4] as Int
        val syncStatus = values[5] as CloudSyncStatus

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

        val greetingName = (auth as? AuthState.Authenticated)
            ?.takeIf { !it.isGuest }
            ?.user
            ?.firstName

        HomeUiState(
            greetingName = greetingName,
            openReportCount = sortedReports.count { it.status == ReportStatus.OPEN },
            totalReportCount = sortedReports.size,
            potentialMatchesCount = matchesCount,
            syncStatus = syncStatus,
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

    fun triggerSync() {
        syncCoordinator?.requestSync()
    }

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
        fun factory(
            reportRepository: ReportRepository,
            authService: AuthService? = null,
            matchRepository: MatchRepository? = null,
            syncCoordinator: SyncCoordinator? = null,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    HomeViewModel(reportRepository, authService, matchRepository, syncCoordinator)
                }
            }
        }
    }
}
