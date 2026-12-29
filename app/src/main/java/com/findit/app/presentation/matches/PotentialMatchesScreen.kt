package com.findit.app.presentation.matches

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.domain.model.MatchLevel
import com.findit.app.domain.model.Report
import com.findit.app.presentation.components.FindItEmptyState
import com.findit.app.presentation.components.FindItPillBadge
import com.findit.app.presentation.components.FindItReportImage
import com.findit.app.presentation.components.ReportKindBadge
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.theme.findItStatusColors
import com.findit.app.presentation.util.formatReportDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PotentialMatchesScreen(
    uiState: PotentialMatchesUiState,
    onFilterSelected: (MatchFilter) -> Unit,
    onRefreshClick: () -> Unit,
    onOpenReportClick: (Long) -> Unit,
    onDismissMatchClick: (Long) -> Unit,
    onRequestRecoveryClick: (Long) -> Unit,
    onOpenRecoveryRequestClick: (Long) -> Unit,
    onNavigateBack: () -> Unit,
    onExploreClick: () -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onMessageShown()
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Potential Matches", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    if (uiState.isRefreshing) {
                        Box(
                            modifier = Modifier
                                .padding(end = FindItSpacing.md)
                                .size(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        }
                    } else {
                        IconButton(onClick = onRefreshClick) {
                            Icon(
                                painter = painterResource(R.drawable.ic_refresh),
                                contentDescription = "Recompute matches",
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

            uiState.errorMessage != null && uiState.items.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(FindItSpacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    FindItEmptyState(
                        iconRes = R.drawable.ic_sparkles,
                        title = "Unable to load matches",
                        message = uiState.errorMessage,
                        actionLabel = "Retry scan",
                        onActionClick = onRefreshClick,
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(MaterialTheme.colorScheme.background),
                    contentPadding = PaddingValues(
                        start = FindItSpacing.lg,
                        end = FindItSpacing.lg,
                        top = FindItSpacing.sm,
                        bottom = FindItSpacing.xl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(FindItSpacing.md),
                ) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(FindItSpacing.md),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_shield_check),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(FindItSpacing.sm))
                                Text(
                                    text = "Matches are local suggestions based on public report details. Always verify ownership before approving a recovery.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }

                    if (uiState.items.isNotEmpty()) {
                        item {
                            val counts = mapOf(
                                MatchFilter.ALL to "All (${uiState.items.size})",
                                MatchFilter.STRONG to "Strong (${uiState.strongCount})",
                                MatchFilter.POSSIBLE to "Possible (${uiState.possibleCount})",
                            )
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                            ) {
                                items(MatchFilter.entries) { filter ->
                                    FilterChip(
                                        selected = uiState.selectedFilter == filter,
                                        onClick = { onFilterSelected(filter) },
                                        label = { Text(counts[filter] ?: filter.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.filteredItems.isEmpty()) {
                        item {
                            if (uiState.items.isEmpty()) {
                                FindItEmptyState(
                                    iconRes = R.drawable.ic_sparkles,
                                    title = "No potential matches yet",
                                    message = "When another community member posts an item matching one of your open Lost or Found reports, it will appear here.",
                                    actionLabel = "Scan for matches",
                                    onActionClick = onRefreshClick,
                                )
                                Spacer(modifier = Modifier.height(FindItSpacing.sm))
                                OutlinedButton(
                                    onClick = onExploreClick,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                ) {
                                    Text("Browse All Reports")
                                }
                            } else {
                                FindItEmptyState(
                                    iconRes = R.drawable.ic_sparkles,
                                    title = "No ${uiState.selectedFilter.label.lowercase()} matches",
                                    message = "Switch the filter above to view your other match suggestions.",
                                    actionLabel = "Show all matches",
                                    onActionClick = { onFilterSelected(MatchFilter.ALL) },
                                )
                            }
                        }
                    } else {
                        items(uiState.filteredItems, key = { it.match.id }) { item ->
                            PotentialMatchCard(
                                item = item,
                                isHighlighted = uiState.highlightedMatchId == item.match.id,
                                onOpenReportClick = onOpenReportClick,
                                onDismissClick = { onDismissMatchClick(item.match.id) },
                                onRequestRecoveryClick = { onRequestRecoveryClick(item.counterpartReport.id) },
                                onOpenRecoveryRequestClick = { reqId -> onOpenRecoveryRequestClick(reqId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PotentialMatchCard(
    item: PotentialMatchItem,
    isHighlighted: Boolean,
    onOpenReportClick: (Long) -> Unit,
    onDismissClick: () -> Unit,
    onRequestRecoveryClick: () -> Unit,
    onOpenRecoveryRequestClick: (Long) -> Unit,
) {
    val statusColors = findItStatusColors()
    val match = item.match
    val (levelBg, levelFg, levelDot) = when (match.level) {
        MatchLevel.STRONG -> Triple(
            statusColors.successContainer,
            statusColors.onSuccessContainer,
            statusColors.success,
        )
        MatchLevel.POSSIBLE -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.primary,
        )
        MatchLevel.LOW -> Triple(
            statusColors.warningContainer,
            statusColors.onWarningContainer,
            statusColors.warning,
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isHighlighted) 2.dp else 1.dp,
            color = if (isHighlighted) {
                MaterialTheme.colorScheme.primary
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FindItPillBadge(
                        label = match.level.label,
                        backgroundColor = levelBg,
                        contentColor = levelFg,
                        dotColor = levelDot,
                    )
                    FindItPillBadge(
                        label = "${match.score}% score",
                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDismissClick) {
                    Text("Dismiss", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(FindItSpacing.sm))

            MatchReportBlock(
                roleLabel = if (item.isCurrentUserLostOwner) "Your Lost Report" else "Your Found Report",
                report = item.userReport,
                onClick = { onOpenReportClick(item.userReport.id) },
            )

            Spacer(modifier = Modifier.height(FindItSpacing.sm))

            MatchReportBlock(
                roleLabel = if (item.isCurrentUserLostOwner) "Matched Found Report" else "Matched Lost Report",
                report = item.counterpartReport,
                onClick = { onOpenReportClick(item.counterpartReport.id) },
            )

            Spacer(modifier = Modifier.height(FindItSpacing.md))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(FindItSpacing.sm))

            Text(
                text = "Why these reports may match",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(FindItSpacing.xs))
            match.reasons.forEach { reason ->
                Row(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = FindItSpacing.xs),
                    )
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(FindItSpacing.md))

            when {
                item.activeRecoveryRequest != null -> {
                    FilledTonalButton(
                        onClick = { onOpenRecoveryRequestClick(item.activeRecoveryRequest.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield_check),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(FindItSpacing.xs))
                        Text("View Recovery Request (${item.activeRecoveryRequest.status.label})")
                    }
                }

                item.canRequestRecovery -> {
                    Button(
                        onClick = onRequestRecoveryClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield_check),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(FindItSpacing.xs))
                        Text("Request Recovery")
                    }
                }

                else -> {
                    OutlinedButton(
                        onClick = { onOpenReportClick(item.counterpartReport.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text("Inspect Matched Report")
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchReportBlock(
    roleLabel: String,
    report: Report,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(FindItSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FindItReportImage(
                imageUri = report.imageUri,
                kind = report.kind,
                contentDescription = report.title,
                modifier = Modifier.size(60.dp),
                compactFallback = true,
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(FindItSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ReportKindBadge(kind = report.kind)
                        Text(
                            text = roleLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = formatReportDate(report.eventDateEpochMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = report.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = "${report.category.label} • ${report.location}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = report.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                painter = painterResource(R.drawable.ic_arrow_forward),
                contentDescription = "Open report details",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PotentialMatchesScreenPreview() {
    FindItTheme {
        PotentialMatchesScreen(
            uiState = PotentialMatchesUiState(isLoading = false),
            onFilterSelected = {},
            onRefreshClick = {},
            onOpenReportClick = {},
            onDismissMatchClick = {},
            onRequestRecoveryClick = {},
            onOpenRecoveryRequestClick = {},
            onNavigateBack = {},
            onExploreClick = {},
            onMessageShown = {},
        )
    }
}
