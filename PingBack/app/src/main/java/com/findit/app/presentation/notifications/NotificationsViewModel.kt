package com.findit.app.presentation.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.findit.app.domain.repository.NotificationRepository
import com.findit.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModel(
    private val notificationRepository: NotificationRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val uiState: StateFlow<NotificationsUiState> = userPreferencesRepository.preferences
        .map { it.activeUserId }
        .distinctUntilChanged()
        .flatMapLatest { recipientId ->
            notificationRepository.observeNotifications(recipientId)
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

    fun markAsRead(notificationId: Long) {
        viewModelScope.launch {
            notificationRepository.markAsRead(notificationId)
        }
    }

    fun markAllAsRead() {
        val activeUserId = userPreferencesRepository.preferences.value.activeUserId
        viewModelScope.launch {
            notificationRepository.markAllAsRead(activeUserId)
        }
    }

    fun clearAll() {
        val activeUserId = userPreferencesRepository.preferences.value.activeUserId
        viewModelScope.launch {
            notificationRepository.clearAll(activeUserId)
        }
    }

    companion object {
        fun factory(
            notificationRepository: NotificationRepository,
            userPreferencesRepository: UserPreferencesRepository,
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    NotificationsViewModel(notificationRepository, userPreferencesRepository)
                }
            }
        }
    }
}
