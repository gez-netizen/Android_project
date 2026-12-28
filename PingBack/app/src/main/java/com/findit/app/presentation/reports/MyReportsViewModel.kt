package com.findit.app.presentation.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.UserPreferencesRepository
import com.findit.app.presentation.model.toFeedItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MyReportsViewModel(
    private val reportRepository: ReportRepository,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val selectedSegment = MutableStateFlow(ReportKind.LOST)

    private val userReportsFlow = userPreferencesRepository.preferences
        .map { it.activeUserId }
        .distinctUntilChanged()
        .flatMapLatest { ownerId ->
            reportRepository.observeReportsByOwner(ownerId)
        }

    val uiState: StateFlow<MyReportsUiState> = combine(
        userReportsFlow,
        selectedSegment,
    ) { reports, segment ->
        val feedItems = reports
            .sortedByDescending { it.reportedAtEpochMillis }
            .map { it.toFeedItem() }
        MyReportsUiState(
            selectedSegment = segment,
            lostReports = feedItems.filter { it.kind == ReportKind.LOST },
            foundReports = feedItems.filter { it.kind == ReportKind.FOUND },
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
        val nextStatus = if (currentStatus == ReportStatus.OPEN) {
            ReportStatus.RESOLVED
        } else {
            ReportStatus.OPEN
        }
        viewModelScope.launch {
            reportRepository.updateReportStatus(reportId, nextStatus)
        }
    }

    companion object {
        fun factory(
            reportRepository: ReportRepository,
            userPreferencesRepository: UserPreferencesRepository,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    MyReportsViewModel(reportRepository, userPreferencesRepository)
                }
            }
        }
    }
}
