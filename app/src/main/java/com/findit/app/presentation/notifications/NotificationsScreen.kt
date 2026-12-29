package com.findit.app.presentation.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.domain.model.AppNotification
import com.findit.app.domain.model.NotificationType
import com.findit.app.presentation.components.FindItEmptyState
import com.findit.app.presentation.components.FindItPillBadge
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.theme.findItStatusColors
import com.findit.app.presentation.util.formatRelativeTime

@Composable
fun NotificationsScreen(
    uiState: NotificationsUiState,
    onNotificationClick: (AppNotification) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear all notifications?") },
            text = {
                Text(
                    "This removes all alerts from your inbox. You can still view active reports and recovery requests from their screens.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearAll()
                    },
                ) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = FindItSpacing.lg,
            end = FindItSpacing.lg,
            top = FindItSpacing.md,
            bottom = FindItSpacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(FindItSpacing.md),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Notifications",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (uiState.unreadCount > 0) {
                            "${uiState.unreadCount} unread updates"
                        } else {
                            "All caught up"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (uiState.notifications.isNotEmpty()) {
                    Row {
                        if (uiState.unreadCount > 0) {
                            TextButton(onClick = onMarkAllRead) {
                                Text("Mark read")
                            }
                        }
                        TextButton(onClick = { showClearConfirmDialog = true }) {
                            Text("Clear")
                        }
                    }
                }
            }
        }

        if (!uiState.isLoading && uiState.notifications.isEmpty()) {
            item {
                FindItEmptyState(
                    iconRes = R.drawable.ic_nav_notifications,
                    title = "No notifications yet",
                    message = "You will see real alerts here when recovery requests are submitted, approved, declined, or completed.",
                )
            }
        } else {
            items(uiState.notifications, key = { it.id }) { item ->
                NotificationCard(
                    item = item,
                    onClick = { onNotificationClick(item) },
                )
            }
        }
    }
}

@Composable
private fun NotificationCard(
    item: AppNotification,
    onClick: () -> Unit,
) {
    val statusColors = findItStatusColors()
    val (tagBg, tagFg) = when (item.type) {
        NotificationType.POTENTIAL_MATCH ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        NotificationType.NEW_RECOVERY_REQUEST ->
            statusColors.warningContainer to statusColors.onWarningContainer
        NotificationType.REQUEST_APPROVED ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        NotificationType.REQUEST_REJECTED ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        NotificationType.HANDOVER_CONFIRMED ->
            statusColors.warningContainer to statusColors.onWarningContainer
        NotificationType.ITEM_RECOVERED ->
            statusColors.successContainer to statusColors.onSuccessContainer
        NotificationType.REPORT_STATUS_CHANGED ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = if (item.isUnread) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (item.isUnread) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(modifier = Modifier.padding(FindItSpacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.isUnread) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Spacer(modifier = Modifier.width(FindItSpacing.sm))
                    }
                    FindItPillBadge(
                        label = item.type.tag,
                        backgroundColor = tagBg,
                        contentColor = tagFg,
                    )
                }
                Text(
                    text = formatRelativeTime(item.createdAtEpochMillis),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(FindItSpacing.sm))

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.height(FindItSpacing.xs))

            Text(
                text = item.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun NotificationsScreenPreview() {
    FindItTheme {
        NotificationsScreen(
            uiState = NotificationsUiState(isLoading = false),
            onNotificationClick = {},
            onMarkAllRead = {},
            onClearAll = {},
        )
    }
}
