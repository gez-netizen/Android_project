package com.findit.app.presentation.recovery.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.repository.RecoveryRequestRepository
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

@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryRequestsViewModel(
    initialTab: RecoveryRequestsTab,
    recoveryRequestRepository: RecoveryRequestRepository,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val selectedTab = MutableStateFlow(initialTab)

    private val activeUserFlow = userPreferencesRepository.preferences
        .map { it.activeUserId }
        .distinctUntilChanged()

    private val submittedFlow = activeUserFlow.flatMapLatest { userId ->
        if (userId.isBlank()) flowOf(emptyList()) else recoveryRequestRepository.observeSubmittedRequests(userId)
    }

    private val incomingFlow = activeUserFlow.flatMapLatest { userId ->
        if (userId.isBlank()) flowOf(emptyList()) else recoveryRequestRepository.observeIncomingRequests(userId)
    }

    val uiState: StateFlow<RecoveryRequestsUiState> = combine(
        submittedFlow,
        incomingFlow,
        selectedTab,
    ) { submitted, incoming, tab ->
        RecoveryRequestsUiState(
            selectedTab = tab,
            submittedRequests = submitted,
            incomingRequests = incoming,
            isLoading = false,
            errorMessage = null,
        )
    }.catch { error ->
        emit(
            RecoveryRequestsUiState(
                selectedTab = selectedTab.value,
                isLoading = false,
                errorMessage = error.message ?: "Unable to load recovery requests.",
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RecoveryRequestsUiState(),
    )

    fun onTabSelected(tab: RecoveryRequestsTab) {
        selectedTab.value = tab
    }

    companion object {
        fun factory(
            initialTab: RecoveryRequestsTab = RecoveryRequestsTab.SUBMITTED,
            recoveryRequestRepository: RecoveryRequestRepository,
            userPreferencesRepository: UserPreferencesRepository,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    RecoveryRequestsViewModel(
                        initialTab = initialTab,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                    )
                }
            }
        }
    }
}
