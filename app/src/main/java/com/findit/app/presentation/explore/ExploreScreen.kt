package com.findit.app.presentation.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.findit.app.R
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.presentation.components.FindItEmptyState
import com.findit.app.presentation.components.FindItReportCard
import com.findit.app.presentation.components.FindItSearchBar
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme

@Composable
fun ExploreScreen(
    uiState: ExploreUiState,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelected: (ItemCategory?) -> Unit,
    onKindSelected: (ReportKind?) -> Unit,
    onStatusSelected: (ReportStatus?) -> Unit,
    onClearFilters: () -> Unit,
    onReportClick: (Long) -> Unit,
    onCreateReportClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            Column(verticalArrangement = Arrangement.spacedBy(FindItSpacing.xs)) {
                Text(
                    text = "Explore",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Search active lost and found reports sorted newest first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            FindItSearchBar(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = "Search title, description, or location...",
            )
        }

        item {
            val kindOptions: List<Pair<ReportKind?, String>> = listOf(
                null to "All",
                ReportKind.LOST to "Lost",
                ReportKind.FOUND to "Found",
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                kindOptions.forEachIndexed { index, (kind, label) ->
                    SegmentedButton(
                        selected = uiState.selectedKind == kind,
                        onClick = { onKindSelected(kind) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = kindOptions.size,
                        ),
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(FindItSpacing.sm)) {
                val categoryOptions: List<ItemCategory?> = listOf(null) + ItemCategory.entries
                LazyRow(horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm)) {
                    items(categoryOptions) { category ->
                        FilterChip(
                            selected = uiState.selectedCategory == category,
                            onClick = { onCategorySelected(category) },
                            label = { Text(category?.label ?: "All") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }

                val statusOptions: List<Pair<ReportStatus?, String>> = listOf(
                    null to "Any status",
                    ReportStatus.OPEN to "Open",
                    ReportStatus.RESOLVED to "Resolved",
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm)) {
                    items(statusOptions) { (status, label) ->
                        FilterChip(
                            selected = uiState.selectedStatus == status,
                            onClick = { onStatusSelected(status) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val countLabel = if (uiState.items.size == 1) "1 report" else "${uiState.items.size} reports"
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (!uiState.isLoading && uiState.items.isEmpty()) {
            item {
                if (uiState.totalReportCount == 0 && !uiState.hasActiveFilters) {
                    FindItEmptyState(
                        iconRes = R.drawable.ic_nav_explore,
                        title = "No reports saved yet",
                        message = "Create a Lost or Found report to start building your searchable local feed.",
                        actionLabel = "Create a report",
                        onActionClick = onCreateReportClick,
                    )
                } else {
                    FindItEmptyState(
                        iconRes = R.drawable.ic_nav_explore,
                        title = "No reports match these filters",
                        message = "Adjust your search query, category, or Lost/Found status to see more posts.",
                        actionLabel = "Clear all filters",
                        onActionClick = onClearFilters,
                    )
                }
            }
        } else {
            items(uiState.items, key = { it.id }) { item ->
                FindItReportCard(
                    item = item,
                    onClick = { onReportClick(item.id) },
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ExploreScreenPreview() {
    FindItTheme {
        ExploreScreen(
            uiState = ExploreUiState(isLoading = false),
            onSearchQueryChange = {},
            onCategorySelected = {},
            onKindSelected = {},
            onStatusSelected = {},
            onClearFilters = {},
            onReportClick = {},
            onCreateReportClick = {},
        )
    }
}
