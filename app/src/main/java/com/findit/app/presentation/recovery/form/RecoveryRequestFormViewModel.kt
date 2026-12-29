package com.findit.app.presentation.recovery.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RecoveryRequestFormViewModel(
    private val itemId: Long,
    private val reportRepository: ReportRepository,
    private val recoveryRequestRepository: RecoveryRequestRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val syncCoordinator: SyncCoordinator? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RecoveryRequestFormUiState())
    val uiState: StateFlow<RecoveryRequestFormUiState> = _uiState.asStateFlow()

    init {
        observeEligibility()
    }

    private fun observeEligibility() {
        viewModelScope.launch {
            combine(
                reportRepository.observeReportById(itemId),
                recoveryRequestRepository.observeRequestsForItem(itemId),
                userPreferencesRepository.preferences,
            ) { report, requests, prefs ->
                val userId = prefs.activeUserId
                val hasActiveRequest = requests.any {
                    it.requesterId == userId &&
                        (it.status == RecoveryRequestStatus.PENDING || it.status == RecoveryRequestStatus.APPROVED)
                }
                val eligibilityError = when {
                    userId.isBlank() -> "Please sign in to submit a recovery request."
                    report == null -> "This report could not be found."
                    report.ownerId == userId -> "You cannot request recovery for your own report."
                    report.status == ReportStatus.RESOLVED -> "This item is already marked as resolved."
                    hasActiveRequest -> "You already have an active recovery request for this item."
                    else -> null
                }
                report to eligibilityError
            }.collect { (report, eligibilityError) ->
                _uiState.update { state ->
                    state.copy(
                        report = report,
                        isLoading = false,
                        eligibilityError = eligibilityError,
                    )
                }
            }
        }
    }

    fun onExplanationChange(value: String) {
        _uiState.update { it.copy(explanation = value, explanationError = null, submitError = null) }
    }

    fun onVerificationDetailsChange(value: String) {
        _uiState.update {
            it.copy(privateVerificationDetails = value, verificationError = null, submitError = null)
        }
    }

    fun onAdditionalNoteChange(value: String) {
        _uiState.update { it.copy(additionalNote = value, submitError = null) }
    }

    fun submit() {
        val current = _uiState.value
        if (current.isSubmitting || current.isLoading || current.eligibilityError != null) return

        val trimmedExplanation = current.explanation.trim()
        val trimmedVerification = current.privateVerificationDetails.trim()

        val explanationError = when {
            trimmedExplanation.isEmpty() -> "Please explain why this item belongs to you."
            trimmedExplanation.length < 10 -> "Please enter at least 10 characters explaining your claim."
            else -> null
        }
        val verificationError = when {
            trimmedVerification.isEmpty() -> "Private verification details are required."
            trimmedVerification.length < 5 -> "Please enter at least 5 characters of private identifying details."
            else -> null
        }

        if (explanationError != null || verificationError != null) {
            _uiState.update {
                it.copy(
                    explanationError = explanationError,
                    verificationError = verificationError,
                )
            }
            return
        }

        _uiState.update { it.copy(isSubmitting = true, submitError = null) }
        val activeUserId = userPreferencesRepository.preferences.value.activeUserId

        viewModelScope.launch {
            val result = recoveryRequestRepository.submitRequest(
                itemId = itemId,
                requesterId = activeUserId,
                message = trimmedExplanation,
                privateVerificationDetails = trimmedVerification,
                additionalNote = current.additionalNote,
            )
            result.fold(
                onSuccess = {
                    syncCoordinator?.requestSync()
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            successMessage = "Recovery request submitted",
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            submitError = error.message ?: "Unable to submit recovery request.",
                        )
                    }
                },
            )
        }
    }

    companion object {
        fun factory(
            itemId: Long,
            reportRepository: ReportRepository,
            recoveryRequestRepository: RecoveryRequestRepository,
            userPreferencesRepository: UserPreferencesRepository,
            syncCoordinator: SyncCoordinator? = null,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    RecoveryRequestFormViewModel(
                        itemId = itemId,
                        reportRepository = reportRepository,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                        syncCoordinator = syncCoordinator,
                    )
                }
            }
        }
    }
}
