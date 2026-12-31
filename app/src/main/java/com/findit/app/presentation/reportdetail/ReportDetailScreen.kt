package com.findit.app.presentation.reportdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.Report
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.presentation.components.FindItCard
import com.findit.app.presentation.components.FindItEmptyState
import com.findit.app.presentation.components.FindItPillBadge
import com.findit.app.presentation.components.FindItReportImage
import com.findit.app.presentation.components.ReportKindBadge
import com.findit.app.presentation.components.ReportStatusBadge
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.theme.findItStatusColors
import com.findit.app.presentation.util.formatReportDate
import com.findit.app.presentation.util.formatReportDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportDetailScreen(
    uiState: ReportDetailUiState,
    onNavigateBack: () -> Unit,
    onEditClick: (Long) -> Unit,
    onRequestRecoveryClick: (Long) -> Unit,
    onOpenRecoveryRequestClick: (Long) -> Unit,
    onOpenIncomingRequestsClick: () -> Unit,
    onConfirmStatusToggle: () -> Unit,
    onConfirmDelete: () -> Unit,
    onDeletedHandled: () -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showStatusDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) {
            onDeletedHandled()
        }
    }

    LaunchedEffect(uiState.statusMessage, uiState.actionError) {
        val message = uiState.statusMessage ?: uiState.actionError
        if (message != null && !uiState.isDeleted) {
            snackbarHostState.showSnackbar(message)
            onMessageShown()
        }
    }

    val report = uiState.report

    if (showDeleteDialog && report != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete report?") },
            text = {
                Text(
                    "\"${report.title}\" will be permanently removed from this device. This action cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onConfirmDelete()
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showStatusDialog && report != null) {
        val isOpen = report.status == ReportStatus.OPEN
        AlertDialog(
            onDismissRequest = { showStatusDialog = false },
            title = {
                Text(if (isOpen) "Mark report as resolved?" else "Reopen this report?")
            },
            text = {
                Text(
                    if (isOpen) {
                        "Mark \"${report.title}\" as recovered/resolved. You can reopen it anytime."
                    } else {
                        "Reopen \"${report.title}\" so it appears as an active Open report again."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStatusDialog = false
                        onConfirmStatusToggle()
                    },
                ) {
                    Text(if (isOpen) "Mark Resolved" else "Reopen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStatusDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Report Details", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    if (report != null && uiState.isOwner) {
                        IconButton(
                            onClick = { onEditClick(report.id) },
                            enabled = !uiState.isMutating,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_edit),
                                contentDescription = "Edit report",
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            report == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(FindItSpacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    FindItEmptyState(
                        iconRes = R.drawable.ic_nav_reports,
                        title = "Report unavailable",
                        message = "This report may have been deleted.",
                        actionLabel = "Go back",
                        onActionClick = onNavigateBack,
                    )
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = FindItSpacing.lg, vertical = FindItSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(FindItSpacing.md),
                ) {
                    FindItReportImage(
                        imageUri = report.imageUri,
                        kind = report.kind,
                        contentDescription = report.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        shape = MaterialTheme.shapes.large,
                    )

                    if (report.isImageLocalOnly) {
                        Text(
                            text = "Photo stored locally on this device (not uploaded to cloud).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ReportKindBadge(kind = report.kind)
                        ReportStatusBadge(status = report.status)
                        FindItPillBadge(
                            label = report.category.label,
                            backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Text(
                        text = report.title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )

                    if (report.kind == ReportKind.LOST && !report.reward.isNullOrBlank()) {
                        val statusColors = findItStatusColors()
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = statusColors.warningContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(FindItSpacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Reward offered: ${report.reward}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = statusColors.onWarningContainer,
                                )
                            }
                        }
                    }

                    FindItCard {
                        Text(
                            text = "Description",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(FindItSpacing.xs))
                        Text(
                            text = report.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        if (!report.identifyingCharacteristics.isNullOrBlank()) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = FindItSpacing.md),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            Text(
                                text = "Identifying characteristics",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(FindItSpacing.xs))
                            Text(
                                text = report.identifyingCharacteristics,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    FindItCard {
                        DetailMetadataRow(label = "Category", value = report.category.label)
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = FindItSpacing.sm),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        DetailMetadataRow(label = "Location", value = report.location)
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = FindItSpacing.sm),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        DetailMetadataRow(
                            label = if (report.kind == ReportKind.LOST) "Date lost" else "Date found",
                            value = formatReportDate(report.eventDateEpochMillis),
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = FindItSpacing.sm),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        DetailMetadataRow(
                            label = "Created",
                            value = formatReportDateTime(report.reportedAtEpochMillis),
                        )
                    }

                    // Recovery workflow actions
                    if (uiState.isOwner) {
                        if (uiState.itemRequests.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = onOpenIncomingRequestsClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_shield_check),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(FindItSpacing.sm))
                                val badgeText = if (uiState.pendingIncomingCount > 0) {
                                    "Review Recovery Requests (${uiState.pendingIncomingCount} pending)"
                                } else {
                                    "View Recovery Requests (${uiState.itemRequests.size})"
                                }
                                Text(badgeText, style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(FindItSpacing.sm)) {
                            Button(
                                onClick = { showStatusDialog = true },
                                enabled = !uiState.isMutating,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = MaterialTheme.shapes.medium,
                            ) {
                                Text(
                                    text = if (report.status == ReportStatus.OPEN) {
                                        "Mark as Resolved"
                                    } else {
                                        "Reopen Report"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                            ) {
                                OutlinedButton(
                                    onClick = { onEditClick(report.id) },
                                    enabled = !uiState.isMutating,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = MaterialTheme.shapes.medium,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_edit),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(FindItSpacing.xs))
                                    Text("Edit")
                                }

                                OutlinedButton(
                                    onClick = { showDeleteDialog = true },
                                    enabled = !uiState.isMutating,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(FindItSpacing.xs))
                                    Text(
                                        text = "Delete",
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    } else {
                        val existingClaim = uiState.activeRequestByCurrentUser
                        when {
                            existingClaim != null -> {
                                FilledTonalButton(
                                    onClick = { onOpenRecoveryRequestClick(existingClaim.id) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = MaterialTheme.shapes.medium,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_shield_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(FindItSpacing.sm))
                                    Text(
                                        text = "View Recovery Request (${existingClaim.status.label})",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }

                            uiState.canRequestRecovery -> {
                                Button(
                                    onClick = { onRequestRecoveryClick(report.id) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = MaterialTheme.shapes.medium,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_shield_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(FindItSpacing.sm))
                                    Text("Request Recovery", style = MaterialTheme.typography.labelLarge)
                                }
                            }

                            report.status == ReportStatus.RESOLVED -> {
                                FindItCard {
                                    Text(
                                        text = "Item resolved",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(modifier = Modifier.height(FindItSpacing.xs))
                                    Text(
                                        text = "This item has been marked as resolved and is no longer accepting recovery requests.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(FindItSpacing.lg))
                }
            }
        }
    }
}

@Composable
private fun DetailMetadataRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(FindItSpacing.md))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ReportDetailScreenPreview() {
    FindItTheme {
        ReportDetailScreen(
            uiState = ReportDetailUiState(
                isLoading = false,
                activeUserId = "other",
                report = Report(
                    id = 1L,
                    title = "Space Gray MacBook Air",
                    description = "Left in a charcoal sleeve near the 2nd floor outlets.",
                    category = ItemCategory.ELECTRONICS,
                    kind = ReportKind.LOST,
                    status = ReportStatus.OPEN,
                    location = "Central Library, Floor 2",
                    eventDateEpochMillis = System.currentTimeMillis(),
                    identifyingCharacteristics = "Small blue sticker on bottom cover",
                    reward = "$30",
                    reportedAtEpochMillis = System.currentTimeMillis(),
                ),
            ),
            onNavigateBack = {},
            onEditClick = {},
            onRequestRecoveryClick = {},
            onOpenRecoveryRequestClick = {},
            onOpenIncomingRequestsClick = {},
            onConfirmStatusToggle = {},
            onConfirmDelete = {},
            onDeletedHandled = {},
            onMessageShown = {},
        )
    }
}
