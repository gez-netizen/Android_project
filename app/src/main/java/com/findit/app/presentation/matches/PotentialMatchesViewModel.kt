package com.findit.app.presentation.matches

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.repository.MatchRepository
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PotentialMatchesViewModel(
    highlightedMatchId: Long?,
    private val matchRepository: MatchRepository,
    private val recoveryRequestRepository: RecoveryRequestRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val syncCoordinator: SyncCoordinator? = null,
) : ViewModel() {

    private data class ControlState(
        val selectedFilter: MatchFilter = MatchFilter.ALL,
        val highlightedMatchId: Long? = null,
        val isRefreshing: Boolean = false,
        val errorMessage: String? = null,
        val statusMessage: String? = null,
    )

    private val controlState = MutableStateFlow(
        ControlState(highlightedMatchId = highlightedMatchId?.takeIf { it > 0L }),
    )

    private val activeUserFlow = userPreferencesRepository.preferences
        .map { it.activeUserId }
        .distinctUntilChanged()

    private val matchesFlow = activeUserFlow.flatMapLatest { userId ->
        if (userId.isBlank()) flowOf(emptyList()) else matchRepository.observeMatchesForUser(userId)
    }

    private val submittedRequestsFlow = activeUserFlow.flatMapLatest { userId ->
        if (userId.isBlank()) flowOf(emptyList()) else recoveryRequestRepository.observeSubmittedRequests(userId)
    }

    val uiState: StateFlow<PotentialMatchesUiState> = combine(
        matchesFlow,
        submittedRequestsFlow,
        activeUserFlow,
        controlState,
    ) { matches, submittedRequests, activeUserId, control ->
        val activeRequestByItemId = submittedRequests
            .map { it.request }
            .filter {
                it.status == RecoveryRequestStatus.PENDING || it.status == RecoveryRequestStatus.APPROVED
            }
            .associateBy { it.itemId }

        val items = matches.mapNotNull { candidate ->
            val userOwned = candidate.userOwnedReport(activeUserId) ?: return@mapNotNull null
            val counterpart = candidate.counterpartReport(activeUserId) ?: return@mapNotNull null
            PotentialMatchItem(
                match = candidate,
                isCurrentUserLostOwner = candidate.lostReport.ownerId == activeUserId,
                userReport = userOwned,
                counterpartReport = counterpart,
                activeRecoveryRequest = activeRequestByItemId[counterpart.id],
            )
        }

        PotentialMatchesUiState(
            items = items,
            selectedFilter = control.selectedFilter,
            highlightedMatchId = control.highlightedMatchId,
            isLoading = false,
            isRefreshing = control.isRefreshing,
            errorMessage = control.errorMessage,
            statusMessage = control.statusMessage,
        )
    }.catch { error ->
        emit(
            PotentialMatchesUiState(
                isLoading = false,
                errorMessage = error.message ?: "Unable to load potential matches.",
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PotentialMatchesUiState(),
    )

    fun onFilterSelected(filter: MatchFilter) {
        controlState.update { it.copy(selectedFilter = filter) }
    }

    fun refreshMatches() {
        if (controlState.value.isRefreshing) return
        val activeUserId = userPreferencesRepository.preferences.value.activeUserId
        if (activeUserId.isBlank()) return

        controlState.update { it.copy(isRefreshing = true, errorMessage = null) }
        viewModelScope.launch {
            syncCoordinator?.syncNow()
            val result = matchRepository.recomputeAllActiveMatches(actorUserId = activeUserId)
            result.fold(
                onSuccess = {
                    controlState.update {
                        it.copy(
                            isRefreshing = false,
                            statusMessage = "Match scan complete",
                        )
                    }
                },
                onFailure = { error ->
                    controlState.update {
                        it.copy(
                            isRefreshing = false,
                            errorMessage = error.message ?: "Unable to recompute matches.",
                        )
                    }
                },
            )
        }
    }

    fun dismissMatch(matchId: Long) {
        val activeUserId = userPreferencesRepository.preferences.value.activeUserId
        if (activeUserId.isBlank()) return
        val item = uiState.value.items.firstOrNull { it.match.id == matchId }
        viewModelScope.launch {
            val result = matchRepository.dismissMatch(matchId, activeUserId)
            result.fold(
                onSuccess = {
                    val lostCloud = item?.match?.lostReport?.cloudId
                    val foundCloud = item?.match?.foundReport?.cloudId
                    val pairKey = if (!lostCloud.isNullOrBlank() && !foundCloud.isNullOrBlank()) {
                        "${lostCloud}_$foundCloud"
                    } else {
                        "${item?.match?.lostReport?.id}:${item?.match?.foundReport?.id}"
                    }
                    syncCoordinator?.onMatchDismissed(activeUserId, pairKey)
                    controlState.update { it.copy(statusMessage = "Suggestion dismissed") }
                },
                onFailure = { error ->
                    controlState.update {
                        it.copy(errorMessage = error.message ?: "Unable to dismiss suggestion.")
                    }
                },
            )
        }
    }

    fun clearStatusMessage() {
        controlState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    companion object {
        fun factory(
            highlightedMatchId: Long?,
            matchRepository: MatchRepository,
            recoveryRequestRepository: RecoveryRequestRepository,
            userPreferencesRepository: UserPreferencesRepository,
            syncCoordinator: SyncCoordinator? = null,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    PotentialMatchesViewModel(
                        highlightedMatchId = highlightedMatchId,
                        matchRepository = matchRepository,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                        syncCoordinator = syncCoordinator,
                    )
                }
            }
        }
    }
}
