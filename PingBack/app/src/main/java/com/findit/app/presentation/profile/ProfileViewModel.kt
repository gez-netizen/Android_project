package com.findit.app.presentation.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.ReportStatus
import com.findit.app.domain.model.ThemeMode
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModel(
    reportRepository: ReportRepository,
    recoveryRequestRepository: RecoveryRequestRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val activeUserFlow = userPreferencesRepository.preferences
        .map { it.activeUserId }
        .distinctUntilChanged()

    private val ownerReportsFlow = activeUserFlow.flatMapLatest { ownerId ->
        reportRepository.observeReportsByOwner(ownerId)
    }

    private val submittedRequestsFlow = activeUserFlow.flatMapLatest { userId ->
        recoveryRequestRepository.observeSubmittedRequests(userId)
    }

    private val incomingRequestsFlow = activeUserFlow.flatMapLatest { userId ->
        recoveryRequestRepository.observeIncomingRequests(userId)
    }

    val uiState: StateFlow<ProfileUiState> = combine(
        ownerReportsFlow,
        submittedRequestsFlow,
        incomingRequestsFlow,
        userPreferencesRepository.preferences,
    ) { reports, submitted, incoming, prefs ->
        ProfileUiState(
            activePersona = prefs.activePersona,
            openCount = reports.count { it.status == ReportStatus.OPEN },
            resolvedCount = reports.count { it.status == ReportStatus.RESOLVED },
            totalCount = reports.size,
            submittedRequestsCount = submitted.size,
            incomingPendingCount = incoming.count { it.request.status == RecoveryRequestStatus.PENDING },
            themeMode = prefs.themeMode,
            pushAlertsEnabled = prefs.pushAlertsEnabled,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProfileUiState(),
    )

    fun onPersonaSelected(persona: DemoPersona) {
        userPreferencesRepository.setActiveUserId(persona.userId)
    }

    fun onThemeModeSelected(themeMode: ThemeMode) {
        userPreferencesRepository.setThemeMode(themeMode)
    }

    fun onPushAlertsChanged(enabled: Boolean) {
        userPreferencesRepository.setPushAlertsEnabled(enabled)
    }

    fun logoutGuestSession() {
        userPreferencesRepository.setGuestSignedIn(false)
    }

    companion object {
        fun factory(
            reportRepository: ReportRepository,
            recoveryRequestRepository: RecoveryRequestRepository,
            userPreferencesRepository: UserPreferencesRepository,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    ProfileViewModel(
                        reportRepository = reportRepository,
                        recoveryRequestRepository = recoveryRequestRepository,
                        userPreferencesRepository = userPreferencesRepository,
                    )
                }
            }
        }
    }
}
