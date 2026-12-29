package com.findit.app.presentation.recovery.list

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.domain.model.RecoveryRequestWithItem
import com.findit.app.presentation.components.FindItEmptyState
import com.findit.app.presentation.components.RecoveryRequestStatusBadge
import com.findit.app.presentation.components.ReportKindBadge
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.util.formatReportDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryRequestsScreen(
    uiState: RecoveryRequestsUiState,
    onTabSelected: (RecoveryRequestsTab) -> Unit,
    onRequestClick: (Long) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Recovery Requests", style = MaterialTheme.typography.titleLarge) },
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = FindItSpacing.lg,
                end = FindItSpacing.lg,
                top = FindItSpacing.sm,
                bottom = FindItSpacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(FindItSpacing.md),
        ) {
            item {
                Text(
                    text = "Review ownership claims you submitted and incoming requests on your reports.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                val tabs = listOf(
                    RecoveryRequestsTab.SUBMITTED to "Submitted (${uiState.submittedRequests.size})",
                    RecoveryRequestsTab.INCOMING to "Incoming (${uiState.incomingRequests.size})",
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, (tab, label) ->
                        SegmentedButton(
                            selected = uiState.selectedTab == tab,
                            onClick = { onTabSelected(tab) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = tabs.size,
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

            when {
                uiState.isLoading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = FindItSpacing.xl),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                uiState.errorMessage != null -> {
                    item {
                        FindItEmptyState(
                            iconRes = R.drawable.ic_shield_check,
                            title = "Could not load requests",
                            message = uiState.errorMessage,
                        )
                    }
                }

                uiState.activeList.isEmpty() -> {
                    item {
                        val isSubmitted = uiState.selectedTab == RecoveryRequestsTab.SUBMITTED
                        FindItEmptyState(
                            iconRes = R.drawable.ic_shield_check,
                            title = if (isSubmitted) {
                                "No submitted requests"
                            } else {
                                "No incoming requests"
                            },
                            message = if (isSubmitted) {
                                "Open an item report posted by another user and tap \"Request Recovery\" to claim it."
                            } else {
                                "When someone submits an ownership claim for one of your reports, it will appear here."
                            },
                        )
                    }
                }

                else -> {
                    items(uiState.activeList, key = { it.request.id }) { item ->
                        RecoveryRequestCard(
                            entry = item,
                            onClick = { onRequestClick(item.request.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecoveryRequestCard(
    entry: RecoveryRequestWithItem,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(FindItSpacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RecoveryRequestStatusBadge(status = entry.request.status)
                    ReportKindBadge(kind = entry.itemKind)
                }
                Text(
                    text = entry.itemCategory.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(FindItSpacing.sm))

            Text(
                text = entry.itemTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(FindItSpacing.xs))

            Text(
                text = entry.request.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(FindItSpacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Requested ${formatReportDate(entry.request.createdAtEpochMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Updated ${formatReportDate(entry.request.updatedAtEpochMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RecoveryRequestsScreenPreview() {
    FindItTheme {
        RecoveryRequestsScreen(
            uiState = RecoveryRequestsUiState(isLoading = false),
            onTabSelected = {},
            onRequestClick = {},
            onNavigateBack = {},
        )
    }
}
