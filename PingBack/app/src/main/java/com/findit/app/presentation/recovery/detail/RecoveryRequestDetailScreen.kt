package com.findit.app.presentation.recovery.detail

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
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.ReportStatus
import com.findit.app.presentation.components.FindItCard
import com.findit.app.presentation.components.FindItEmptyState
import com.findit.app.presentation.components.FindItPillBadge
import com.findit.app.presentation.components.RecoveryRequestStatusBadge
import com.findit.app.presentation.components.ReportKindBadge
import com.findit.app.presentation.components.ReportStatusBadge
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.theme.findItStatusColors
import com.findit.app.presentation.util.formatReportDateTime

private enum class PendingConfirmationAction {
    REJECT,
    CONFIRM_REPORTER,
    ACKNOWLEDGE_REQUESTER,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryRequestDetailScreen(
    uiState: RecoveryRequestDetailUiState,
    onNavigateBack: () -> Unit,
    onOpenItemClick: (Long) -> Unit,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit,
    onConfirmHandoverClick: () -> Unit,
    onAcknowledgeRecoveryClick: () -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingDialog by remember { mutableStateOf<PendingConfirmationAction?>(null) }

    LaunchedEffect(uiState.statusMessage, uiState.actionError) {
        val message = uiState.statusMessage ?: uiState.actionError
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onMessageShown()
        }
    }

    pendingDialog?.let { action ->
        val (title, body, confirmText, isDestructive) = when (action) {
            PendingConfirmationAction.REJECT -> listOf(
                "Reject recovery request?",
                "Declining this request notifies the requester and keeps your item listing Open.",
                "Reject Request",
                true,
            )
            PendingConfirmationAction.CONFIRM_REPORTER -> listOf(
                "Confirm item returned?",
                "Confirm that you physically handed over this item. Once the requester also acknowledges receipt, the item will be marked as Resolved.",
                "Confirm Return",
                false,
            )
            PendingConfirmationAction.ACKNOWLEDGE_REQUESTER -> listOf(
                "Acknowledge item recovery?",
                "Confirm that you physically received your item. Once the reporter also confirms handover, recovery will be marked Completed.",
                "Acknowledge",
                false,
            )
        }
        AlertDialog(
            onDismissRequest = { pendingDialog = null },
            title = { Text(title as String) },
            text = { Text(body as String, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDialog = null
                        when (action) {
                            PendingConfirmationAction.REJECT -> onRejectClick()
                            PendingConfirmationAction.CONFIRM_REPORTER -> onConfirmHandoverClick()
                            PendingConfirmationAction.ACKNOWLEDGE_REQUESTER -> onAcknowledgeRecoveryClick()
                        }
                    },
                ) {
                    Text(
                        text = confirmText as String,
                        color = if (isDestructive as Boolean) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDialog = null }) {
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
                title = { Text("Recovery Review", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        val detail = uiState.detail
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

            detail == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(FindItSpacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    FindItEmptyState(
                        iconRes = R.drawable.ic_shield_check,
                        title = "Request unavailable",
                        message = "This recovery request or its item report could not be found.",
                        actionLabel = "Go back",
                        onActionClick = onNavigateBack,
                    )
                }
            }

            !uiState.isAuthorizedParticipant -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(FindItSpacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    FindItEmptyState(
                        iconRes = R.drawable.ic_shield_check,
                        title = "Private verification details",
                        message = "Only the item reporter and the submitting requester can view or manage this recovery request.",
                        actionLabel = "Go back",
                        onActionClick = onNavigateBack,
                    )
                }
            }

            else -> {
                val request = detail.request
                val statusColors = findItStatusColors()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = FindItSpacing.lg, vertical = FindItSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(FindItSpacing.md),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RecoveryRequestStatusBadge(status = request.status)
                        FindItPillBadge(
                            label = if (uiState.isReporter) "Incoming Claim" else "Your Claim",
                            backgroundColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }

                    FindItCard {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ReportKindBadge(kind = detail.itemKind)
                            ReportStatusBadge(status = detail.itemStatus)
                        }
                        Spacer(modifier = Modifier.height(FindItSpacing.sm))
                        Text(
                            text = detail.itemTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(FindItSpacing.xs))
                        Text(
                            text = "${detail.itemCategory.label} • ${detail.itemLocation}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(FindItSpacing.sm))
                        TextButton(onClick = { onOpenItemClick(request.itemId) }) {
                            Text("View item report")
                        }
                    }

                    FindItCard {
                        val requesterLabel = DemoPersona.fromUserId(request.requesterId).displayName
                        val reporterLabel = DemoPersona.fromUserId(request.reporterId).displayName
                        Text(
                            text = "Claim Summary",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(FindItSpacing.sm))
                        RequestMetaRow("Requester", requesterLabel)
                        Spacer(modifier = Modifier.height(FindItSpacing.xs))
                        RequestMetaRow("Reporter", reporterLabel)
                        Spacer(modifier = Modifier.height(FindItSpacing.xs))
                        RequestMetaRow("Submitted", formatReportDateTime(request.createdAtEpochMillis))
                        Spacer(modifier = Modifier.height(FindItSpacing.xs))
                        RequestMetaRow("Last updated", formatReportDateTime(request.updatedAtEpochMillis))

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = FindItSpacing.md),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )

                        Text(
                            text = "Ownership Explanation",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(FindItSpacing.xs))
                        Text(
                            text = request.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        if (!request.additionalNote.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(FindItSpacing.md))
                            Text(
                                text = "Additional Note",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(FindItSpacing.xs))
                            Text(
                                text = request.additionalNote,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(FindItSpacing.lg)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_shield_check),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "Private Verification Details",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(modifier = Modifier.height(FindItSpacing.xs))
                            Text(
                                text = "Visible only to the reporter and requester. University demo verification only.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(FindItSpacing.sm))
                            Text(
                                text = request.privateVerificationDetails,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    when (request.status) {
                        RecoveryRequestStatus.PENDING -> {
                            if (uiState.isReporter && detail.itemStatus == ReportStatus.OPEN) {
                                Column(verticalArrangement = Arrangement.spacedBy(FindItSpacing.sm)) {
                                    Button(
                                        onClick = onApproveClick,
                                        enabled = !uiState.isMutating,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp),
                                        shape = MaterialTheme.shapes.medium,
                                    ) {
                                        Text("Approve Request", style = MaterialTheme.typography.labelLarge)
                                    }

                                    OutlinedButton(
                                        onClick = { pendingDialog = PendingConfirmationAction.REJECT },
                                        enabled = !uiState.isMutating,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp),
                                        shape = MaterialTheme.shapes.medium,
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.6f),
                                        ),
                                    ) {
                                        Text(
                                            text = "Reject Request",
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            } else {
                                FindItCard {
                                    Text(
                                        text = "Awaiting reporter review",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(modifier = Modifier.height(FindItSpacing.xs))
                                    Text(
                                        text = "The item reporter will compare your private details before approving handover.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        RecoveryRequestStatus.APPROVED -> {
                            FindItCard {
                                Text(
                                    text = "Handover & Recovery Confirmation",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(FindItSpacing.xs))
                                Text(
                                    text = "Approving keeps the item Open until both parties confirm the physical handover.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(FindItSpacing.md))

                                RequestMetaRow(
                                    label = "Reporter handover confirmed",
                                    value = if (request.reporterConfirmedRecovery) "Confirmed" else "Pending",
                                )
                                Spacer(modifier = Modifier.height(FindItSpacing.xs))
                                RequestMetaRow(
                                    label = "Requester receipt acknowledged",
                                    value = if (request.requesterAcknowledgedRecovery) "Acknowledged" else "Pending",
                                )
                            }

                            if (detail.itemStatus == ReportStatus.OPEN) {
                                if (uiState.isReporter && !request.reporterConfirmedRecovery) {
                                    Button(
                                        onClick = { pendingDialog = PendingConfirmationAction.CONFIRM_REPORTER },
                                        enabled = !uiState.isMutating,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp),
                                        shape = MaterialTheme.shapes.medium,
                                    ) {
                                        Text("Confirm Item Returned", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                if (uiState.isRequester && !request.requesterAcknowledgedRecovery) {
                                    Button(
                                        onClick = { pendingDialog = PendingConfirmationAction.ACKNOWLEDGE_REQUESTER },
                                        enabled = !uiState.isMutating,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp),
                                        shape = MaterialTheme.shapes.medium,
                                    ) {
                                        Text("Acknowledge Recovery", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }

                        RecoveryRequestStatus.COMPLETED -> {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = statusColors.successContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(FindItSpacing.md)) {
                                    Text(
                                        text = "Recovery Completed",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = statusColors.onSuccessContainer,
                                    )
                                    Spacer(modifier = Modifier.height(FindItSpacing.xs))
                                    Text(
                                        text = "Both parties confirmed handover and the item report has been marked as Resolved.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = statusColors.onSuccessContainer,
                                    )
                                }
                            }
                        }

                        RecoveryRequestStatus.REJECTED -> {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(FindItSpacing.md)) {
                                    Text(
                                        text = "Request Declined",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Spacer(modifier = Modifier.height(FindItSpacing.xs))
                                    Text(
                                        text = "This recovery request was declined and did not resolve the item listing.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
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
private fun RequestMetaRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(FindItSpacing.md))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun RecoveryRequestDetailScreenPreview() {
    FindItTheme {
        RecoveryRequestDetailScreen(
            uiState = RecoveryRequestDetailUiState(isLoading = false),
            onNavigateBack = {},
            onOpenItemClick = {},
            onApproveClick = {},
            onRejectClick = {},
            onConfirmHandoverClick = {},
            onAcknowledgeRecoveryClick = {},
            onMessageShown = {},
        )
    }
}
