package com.findit.app.presentation.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.presentation.components.FindItEmptyState
import com.findit.app.presentation.components.FindItReportCard
import com.findit.app.presentation.model.ReportFeedItem
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme

@Composable
fun MyReportsScreen(
    uiState: MyReportsUiState,
    onSegmentSelected: (ReportKind) -> Unit,
    onCreateReportClick: (ReportKind) -> Unit,
    onReportClick: (Long) -> Unit,
    onEditReportClick: (Long) -> Unit,
    onToggleReportStatus: (Long, ReportStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingStatusItem by remember { mutableStateOf<ReportFeedItem?>(null) }

    pendingStatusItem?.let { item ->
        val isOpen = item.status == ReportStatus.OPEN
        AlertDialog(
            onDismissRequest = { pendingStatusItem = null },
            title = { Text(if (isOpen) "Mark report as resolved?" else "Reopen report?") },
            text = {
                Text(
                    if (isOpen) {
                        "Mark \"${item.title}\" as recovered/resolved?"
                    } else {
                        "Reopen \"${item.title}\" as an active Open report?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingStatusItem = null
                        onToggleReportStatus(item.id, item.status)
                    },
                ) {
                    Text(if (isOpen) "Resolve" else "Reopen")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingStatusItem = null }) {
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
                        text = "My Reports",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (uiState.isGuestDemo) {
                            "Manage your Guest Demo Lost & Found submissions."
                        } else {
                            "Manage your personal Lost & Found submissions."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FilledTonalButton(
                    onClick = { onCreateReportClick(uiState.selectedSegment) },
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(FindItSpacing.xs))
                    Text("New")
                }
            }
        }

        item {
            val segments = listOf(
                ReportKind.LOST to "Lost (${uiState.lostReports.size})",
                ReportKind.FOUND to "Found (${uiState.foundReports.size})",
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                segments.forEachIndexed { index, (kind, label) ->
                    SegmentedButton(
                        selected = uiState.selectedSegment == kind,
                        onClick = { onSegmentSelected(kind) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = segments.size,
                        ),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        val activeItems = uiState.activeReports
        if (activeItems.isEmpty() && !uiState.isLoading) {
            item {
                val segmentName = if (uiState.selectedSegment == ReportKind.LOST) "Lost" else "Found"
                FindItEmptyState(
                    iconRes = R.drawable.ic_nav_reports,
                    title = "No $segmentName reports yet",
                    message = "Your saved $segmentName reports will appear here so you can edit, resolve, or reopen them anytime.",
                    actionLabel = "Report $segmentName Item",
                    onActionClick = { onCreateReportClick(uiState.selectedSegment) },
                )
            }
        } else {
            items(activeItems, key = { it.id }) { item ->
                FindItReportCard(
                    item = item,
                    onClick = { onReportClick(item.id) },
                    footerContent = {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(bottom = FindItSpacing.xs),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = { onEditReportClick(item.id) }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_edit),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(FindItSpacing.xs))
                                Text("Edit")
                            }
                            TextButton(onClick = { pendingStatusItem = item }) {
                                Text(
                                    text = if (item.status == ReportStatus.OPEN) {
                                        "Mark Resolved"
                                    } else {
                                        "Reopen"
                                    },
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MyReportsScreenPreview() {
    FindItTheme {
        MyReportsScreen(
            uiState = MyReportsUiState(isLoading = false),
            onSegmentSelected = {},
            onCreateReportClick = {},
            onReportClick = {},
            onEditReportClick = {},
            onToggleReportStatus = { _, _ -> },
        )
    }
}
