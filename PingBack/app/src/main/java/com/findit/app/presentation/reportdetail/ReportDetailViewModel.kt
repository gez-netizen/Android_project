package com.findit.app.presentation.reportdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.ReportImageStorage
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ReportDetailViewModel(
    private val reportId: Long,
    private val reportRepository: ReportRepository,
    private val recoveryRequestRepository: RecoveryRequestRepository,
    private val reportImageStorage: ReportImageStorage,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private data class MutationState(
        val isMutating: Boolean = false,
        val actionError: String? = null,
        val statusMessage: String? = null,
        val isDeleted: Boolean = false,
    )

    private val mutationState = MutableStateFlow(MutationState())

    val uiState: StateFlow<ReportDetailUiState> = combine(
        reportRepository.observeReportById(reportId),
        recoveryRequestRepository.observeRequestsForItem(reportId),
        userPreferencesRepository.preferences,
        mutationState,
    ) { report, itemRequests, prefs, mutation ->
        ReportDetailUiState(
            report = report,
            activeUserId = prefs.activeUserId,
            itemRequests = itemRequests,
            isLoading = false,
            isMutating = mutation.isMutating,
            actionError = mutation.actionError,
            statusMessage = mutation.statusMessage,
            isDeleted = mutation.isDeleted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReportDetailUiState(),
    )

    fun toggleResolvedStatus() {
        val state = uiState.value
        val report = state.report ?: return
        if (!state.isOwner || mutationState.value.isMutating) return

        val nextStatus = if (report.status == ReportStatus.OPEN) {
            ReportStatus.RESOLVED
        } else {
            ReportStatus.OPEN
        }
        mutationState.update { it.copy(isMutating = true, actionError = null) }
        viewModelScope.launch {
            try {
                val updated = reportRepository.updateReportStatus(reportId, nextStatus)
                if (updated) {
                    val message = if (nextStatus == ReportStatus.RESOLVED) {
                        "Report marked as Resolved"
                    } else {
                        "Report reopened"
                    }
                    mutationState.update { it.copy(isMutating = false, statusMessage = message) }
                } else {
                    mutationState.update {
                        it.copy(isMutating = false, actionError = "Unable to update report status.")
                    }
                }
            } catch (e: Exception) {
                mutationState.update {
                    it.copy(isMutating = false, actionError = e.message ?: "Failed to update status.")
                }
            }
        }
    }

    fun deleteReport() {
        val state = uiState.value
        if (!state.isOwner || mutationState.value.isMutating) return
        val imagePath = state.report?.imageUri
        mutationState.update { it.copy(isMutating = true, actionError = null) }
        viewModelScope.launch {
            try {
                val deleted = reportRepository.deleteReport(reportId)
                if (deleted) {
                    reportImageStorage.deleteImage(imagePath)
                    mutationState.update {
                        it.copy(
                            isMutating = false,
                            isDeleted = true,
                            statusMessage = "Report deleted",
                        )
                    }
                } else {
                    mutationState.update {
                        it.copy(isMutating = false, actionError = "Report could not be deleted.")
                    }
                }
            } catch (e: Exception) {
                mutationState.update {
                    it.copy(isMutating = false, actionError = e.message ?: "Failed to delete report.")
                }
            }
        }
    }

    fun clearStatusMessage() {
        mutationState.update { it.copy(statusMessage = null, actionError = null) }
    }

    companion object {
        fun factory(
            reportId: Long,
            reportRepository: ReportRepository,
            recoveryRequestRepository: RecoveryRequestRepository,
            reportImageStorage: ReportImageStorage,
            userPreferencesRepository: UserPreferencesRepository,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    ReportDetailViewModel(
                        reportId = reportId,
                        reportRepository = reportRepository,
                        recoveryRequestRepository = recoveryRequestRepository,
                        reportImageStorage = reportImageStorage,
                        userPreferencesRepository = userPreferencesRepository,
                    )
                }
            }
        }
    }
}
