package com.findit.app.presentation.recovery.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.repository.UserPreferencesRepository
import com.findit.app.domain.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RecoveryRequestDetailViewModel(
    private val requestId: Long,
    private val recoveryRequestRepository: RecoveryRequestRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val userRepository: UserRepository? = null,
    private val syncCoordinator: SyncCoordinator? = null,
) : ViewModel() {

    private data class MutationState(
        val isMutating: Boolean = false,
        val actionError: String? = null,
        val statusMessage: String? = null,
    )

    private val mutationState = MutableStateFlow(MutationState())

    val uiState: StateFlow<RecoveryRequestDetailUiState> = combine(
        recoveryRequestRepository.observeRequestDetail(requestId),
        userPreferencesRepository.preferences,
        mutationState,
    ) { detail, prefs, mutation ->
        val activeUserId = prefs.activeUserId
        val isParticipant = activeUserId.isNotBlank() &&
            detail != null &&
            (detail.request.reporterId == activeUserId || detail.request.requesterId == activeUserId)
        val requesterName = if (isParticipant) {
            resolveParticipantDisplayName(detail.request.requesterId)
        } else {
            ""
        }
        val reporterName = if (isParticipant) {
            resolveParticipantDisplayName(detail.request.reporterId)
        } else {
            ""
        }
        RecoveryRequestDetailUiState(
            detail = detail,
            activeUserId = activeUserId,
            requesterDisplayName = requesterName,
            reporterDisplayName = reporterName,
            isLoading = false,
            isMutating = mutation.isMutating,
            actionError = mutation.actionError,
            statusMessage = mutation.statusMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RecoveryRequestDetailUiState(),
    )

    private suspend fun resolveParticipantDisplayName(userId: String): String {
        DemoPersona.entries.firstOrNull { it.userId == userId }?.let { return it.displayName }
        return userRepository?.getUserById(userId)?.fullName ?: "FindIt Member"
    }

    fun approveRequest() {
        if (mutationState.value.isMutating) return
        val actorId = userPreferencesRepository.preferences.value.activeUserId
        mutationState.update { it.copy(isMutating = true, actionError = null) }
        viewModelScope.launch {
            val result = recoveryRequestRepository.approveRequest(requestId, actorId)
            result.fold(
                onSuccess = {
                    syncCoordinator?.requestSync()
                    mutationState.update {
                        it.copy(
                            isMutating = false,
                            statusMessage = "Request approved. Complete physical handover to resolve.",
                        )
                    }
                },
                onFailure = { error ->
                    mutationState.update {
                        it.copy(isMutating = false, actionError = error.message ?: "Approval failed.")
                    }
                },
            )
        }
    }

    fun rejectRequest() {
        if (mutationState.value.isMutating) return
        val actorId = userPreferencesRepository.preferences.value.activeUserId
        mutationState.update { it.copy(isMutating = true, actionError = null) }
        viewModelScope.launch {
            val result = recoveryRequestRepository.rejectRequest(requestId, actorId)
            result.fold(
                onSuccess = {
                    syncCoordinator?.requestSync()
                    mutationState.update {
                        it.copy(isMutating = false, statusMessage = "Request declined.")
                    }
                },
                onFailure = { error ->
                    mutationState.update {
                        it.copy(isMutating = false, actionError = error.message ?: "Rejection failed.")
                    }
                },
            )
        }
    }

    fun confirmHandoverAsReporter() {
        if (mutationState.value.isMutating) return
        val actorId = userPreferencesRepository.preferences.value.activeUserId
        mutationState.update { it.copy(isMutating = true, actionError = null) }
        viewModelScope.launch {
            val result = recoveryRequestRepository.confirmHandoverAsReporter(requestId, actorId)
            result.fold(
                onSuccess = { status ->
                    syncCoordinator?.requestSync()
                    val message = if (status == RecoveryRequestStatus.COMPLETED) {
                        "Recovery completed and item marked as Resolved"
                    } else {
                        "Handover confirmed. Waiting for requester acknowledgment."
                    }
                    mutationState.update { it.copy(isMutating = false, statusMessage = message) }
                },
                onFailure = { error ->
                    mutationState.update {
                        it.copy(isMutating = false, actionError = error.message ?: "Confirmation failed.")
                    }
                },
            )
        }
    }

    fun acknowledgeRecoveryAsRequester() {
        if (mutationState.value.isMutating) return
        val actorId = userPreferencesRepository.preferences.value.activeUserId
        mutationState.update { it.copy(isMutating = true, actionError = null) }
        viewModelScope.launch {
            val result = recoveryRequestRepository.acknowledgeRecoveryAsRequester(requestId, actorId)
            result.fold(
                onSuccess = { status ->
                    syncCoordinator?.requestSync()
                    val message = if (status == RecoveryRequestStatus.COMPLETED) {
                        "Recovery completed and item marked as Resolved"
                    } else {
                        "Receipt acknowledged. Waiting for reporter confirmation."
                    }
                    mutationState.update { it.copy(isMutating = false, statusMessage = message) }
                },
                onFailure = { error ->
                    mutationState.update {
                        it.copy(isMutating = false, actionError = error.message ?: "Acknowledgment failed.")
                    }
                },
            )
        }
    }

    fun clearMessage() {
        mutationState.update { it.copy(statusMessage = null, actionError = null) }
    }

    companion object {
        fun factory(
            requestId: Long,
            recoveryRequestRepository: RecoveryRequestRepository,
            userPreferencesRepository: UserPreferencesRepository,
            userRepository: UserRepository? = null,
            syncCoordinator: SyncCoordinator? = null,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    RecoveryRequestDetailViewModel(
                        requestId = requestId,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                        userRepository = userRepository,
                        syncCoordinator = syncCoordinator,
                    )
                }
            }
        }
    }
}
