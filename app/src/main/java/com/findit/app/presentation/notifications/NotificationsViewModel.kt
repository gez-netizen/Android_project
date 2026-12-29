package com.findit.app.presentation.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.model.AppNotification
import com.findit.app.domain.model.NotificationDestination
import com.findit.app.domain.repository.MatchRepository
import com.findit.app.domain.repository.NotificationRepository
import com.findit.app.domain.repository.RecoveryRequestRepository
import com.findit.app.domain.repository.ReportRepository
import com.findit.app.domain.repository.SyncCoordinator
import com.findit.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModel(
    private val notificationRepository: NotificationRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val reportRepository: ReportRepository? = null,
    private val recoveryRequestRepository: RecoveryRequestRepository? = null,
    private val matchRepository: MatchRepository? = null,
    private val syncCoordinator: SyncCoordinator? = null,
) : ViewModel() {

    private val _clickEvents = MutableSharedFlow<NotificationClickResult>(extraBufferCapacity = 4)
    val clickEvents: SharedFlow<NotificationClickResult> = _clickEvents.asSharedFlow()

    val uiState: StateFlow<NotificationsUiState> = userPreferencesRepository.preferences
        .map { it.activeUserId }
        .distinctUntilChanged()
        .flatMapLatest { recipientId ->
            if (recipientId.isBlank()) {
                flowOf(emptyList())
            } else {
                notificationRepository.observeNotifications(recipientId)
            }
        }
        .map { items ->
            NotificationsUiState(
                notifications = items,
                isLoading = false,
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = NotificationsUiState(),
        )

    fun onNotificationClicked(notification: AppNotification) {
        val activeUserId = userPreferencesRepository.preferences.value.activeUserId
        if (activeUserId.isBlank() || notification.recipientId != activeUserId) return
        viewModelScope.launch {
            notificationRepository.markAsReadForRecipient(notification.id, activeUserId)
            syncCoordinator?.requestSync()
            val result = resolveClickTarget(notification)
            if (result != null) {
                _clickEvents.emit(result)
            }
        }
    }

    private suspend fun resolveClickTarget(notification: AppNotification): NotificationClickResult? {
        return when (notification.resolveDestination()) {
            NotificationDestination.POTENTIAL_MATCHES -> {
                val matchId = notification.relatedMatchId
                if (matchId != null && matchRepository != null) {
                    val match = matchRepository.getMatchById(matchId)
                    if (match == null) {
                        return NotificationClickResult.Unavailable(
                            "This match is no longer active because a linked report was resolved or deleted.",
                        )
                    }
                }
                NotificationClickResult.OpenPotentialMatches(matchId)
            }

            NotificationDestination.RECOVERY_REQUEST_DETAIL -> {
                val requestId = notification.relatedRequestId
                    ?: return NotificationClickResult.Unavailable("This recovery request is no longer available.")
                if (recoveryRequestRepository != null && recoveryRequestRepository.getRequestById(requestId) == null) {
                    return NotificationClickResult.Unavailable("This recovery request is no longer available.")
                }
                NotificationClickResult.OpenRecoveryRequest(requestId)
            }

            NotificationDestination.REPORT_DETAIL -> {
                val reportId = notification.relatedReportId
                    ?: return NotificationClickResult.Unavailable("This report is no longer available.")
                if (reportRepository != null && reportRepository.getReportById(reportId) == null) {
                    return NotificationClickResult.Unavailable(
                        "This report was deleted and is no longer available.",
                    )
                }
                NotificationClickResult.OpenReport(reportId)
            }

            NotificationDestination.NONE -> null
        }
    }

    fun markAsRead(notificationId: Long) {
        val activeUserId = userPreferencesRepository.preferences.value.activeUserId
        if (activeUserId.isBlank()) return
        viewModelScope.launch {
            notificationRepository.markAsReadForRecipient(notificationId, activeUserId)
            syncCoordinator?.requestSync()
        }
    }

    fun markAllAsRead() {
        val activeUserId = userPreferencesRepository.preferences.value.activeUserId
        if (activeUserId.isBlank()) return
        viewModelScope.launch {
            notificationRepository.markAllAsRead(activeUserId)
            syncCoordinator?.requestSync()
        }
    }

    fun clearAll() {
        val activeUserId = userPreferencesRepository.preferences.value.activeUserId
        if (activeUserId.isBlank()) return
        viewModelScope.launch {
            notificationRepository.clearAll(activeUserId)
            syncCoordinator?.onNotificationsCleared(activeUserId)
        }
    }

    companion object {
        fun factory(
            notificationRepository: NotificationRepository,
            userPreferencesRepository: UserPreferencesRepository,
            reportRepository: ReportRepository? = null,
            recoveryRequestRepository: RecoveryRequestRepository? = null,
            matchRepository: MatchRepository? = null,
            syncCoordinator: SyncCoordinator? = null,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    NotificationsViewModel(
                        notificationRepository = notificationRepository,
                        userPreferencesRepository = userPreferencesRepository,
                        reportRepository = reportRepository,
                        recoveryRequestRepository = recoveryRequestRepository,
                        matchRepository = matchRepository,
                        syncCoordinator = syncCoordinator,
                    )
                }
            }
        }
    }
}
