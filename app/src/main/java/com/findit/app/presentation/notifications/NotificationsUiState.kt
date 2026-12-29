package com.findit.app.presentation.notifications

import com.findit.app.domain.model.AppNotification

sealed interface NotificationClickResult {
    data class OpenReport(val reportId: Long) : NotificationClickResult
    data class OpenRecoveryRequest(val requestId: Long) : NotificationClickResult
    data class OpenPotentialMatches(val matchId: Long?) : NotificationClickResult
    data class Unavailable(val message: String) : NotificationClickResult
}

data class NotificationsUiState(
    val notifications: List<AppNotification> = emptyList(),
    val isLoading: Boolean = true,
) {
    val unreadCount: Int
        get() = notifications.count { it.isUnread }
}
