package com.findit.app.presentation.notifications

import com.findit.app.domain.model.AppNotification

data class NotificationsUiState(
    val notifications: List<AppNotification> = emptyList(),
    val isLoading: Boolean = true,
) {
    val unreadCount: Int
        get() = notifications.count { it.isUnread }
}
