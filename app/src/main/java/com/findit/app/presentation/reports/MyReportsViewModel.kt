package com.findit.app.presentation.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.repository.MatchRepository
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.repository.UserPreferencesRepository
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MyReportsViewModel(
    private val reportRepository: ReportRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val matchRepository: MatchRepository? = null,
    private val syncCoordinator: SyncCoordinator? = null,
) : ViewModel() {

    private val selectedSegment = MutableStateFlow(ReportKind.LOST)

    private val userReportsFlow = userPreferencesRepository.preferences
        .map { it.activeUserId }
        .distinctUntilChanged()
        .flatMapLatest { ownerId ->
            if (ownerId.isBlank()) {
                flowOf(emptyList())
            } else {
                reportRepository.observeReportsByOwner(ownerId)
            }
        }

    val uiState: StateFlow<MyReportsUiState> = combine(
        userReportsFlow,
        selectedSegment,
        userPreferencesRepository.preferences,
    ) { reports, segment, prefs ->
        val feedItems = reports
            .sortedByDescending { it.reportedAtEpochMillis }
            .map { it.toFeedItem() }
        MyReportsUiState(
            selectedSegment = segment,
            lostReports = feedItems.filter { it.kind == ReportKind.LOST },
            foundReports = feedItems.filter { it.kind == ReportKind.FOUND },
            isGuestDemo = prefs.isGuestSignedIn,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MyReportsUiState(),
    )

    fun onSegmentSelected(kind: ReportKind) {
        selectedSegment.value = kind
    }

    fun toggleReportStatus(reportId: Long, currentStatus: ReportStatus) {
        val activeUserId = userPreferencesRepository.preferences.value.activeUserId
        if (activeUserId.isBlank()) return
        val nextStatus = if (currentStatus == ReportStatus.OPEN) {
            ReportStatus.RESOLVED
        } else {
            ReportStatus.OPEN
        }
        viewModelScope.launch {
            val result = reportRepository.updateReportStatusForOwner(reportId, nextStatus, activeUserId)
            if (result.isSuccess) {
                matchRepository?.recomputeMatchesForReport(reportId, activeUserId)
                syncCoordinator?.requestSync()
            }
        }
    }

    companion object {
        fun factory(
            reportRepository: ReportRepository,
            userPreferencesRepository: UserPreferencesRepository,
            matchRepository: MatchRepository? = null,
            syncCoordinator: SyncCoordinator? = null,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    MyReportsViewModel(reportRepository, userPreferencesRepository, matchRepository, syncCoordinator)
                }
            }
        }
    }
}
