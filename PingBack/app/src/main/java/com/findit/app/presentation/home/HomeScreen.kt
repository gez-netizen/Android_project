package com.findit.app.presentation.home

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.domain.model.ItemCategory
import com.findit.app.presentation.components.FindItEmptyState
import com.findit.app.presentation.components.FindItPillBadge
import com.findit.app.presentation.components.FindItReportCard
import com.findit.app.presentation.components.FindItSearchBar
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.theme.findItStatusColors

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelected: (ItemCategory?) -> Unit,
    onClearFilters: () -> Unit,
    onReportLostClick: () -> Unit,
    onReportFoundClick: () -> Unit,
    onReportClick: (Long) -> Unit,
    onNavigateToExplore: () -> Unit,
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
            HomeGreetingHeader(
                openReportCount = uiState.openReportCount,
                isLoading = uiState.isLoading,
            )
        }

        item {
            FindItSearchBar(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = "Search items, descriptions, locations...",
                onSearch = onNavigateToExplore,
            )
        }

        item {
            HomeQuickActionsRow(
                onReportLostClick = onReportLostClick,
                onReportFoundClick = onReportFoundClick,
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(FindItSpacing.sm)) {
                Text(
                    text = "Categories",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                val categoryOptions: List<ItemCategory?> = listOf(null) + ItemCategory.entries
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                ) {
                    items(categoryOptions) { category ->
                        val selected = uiState.selectedCategory == category
                        FilterChip(
                            selected = selected,
                            onClick = { onCategorySelected(category) },
                            label = {
                                Text(
                                    text = category?.label ?: "All",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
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
                Text(
                    text = "Recently reported",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                TextButton(onClick = onNavigateToExplore) {
                    Text(
                        text = "See all",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        if (!uiState.isLoading && uiState.recentItems.isEmpty()) {
            item {
                if (uiState.totalReportCount == 0 && !uiState.hasActiveFilters) {
                    FindItEmptyState(
                        iconRes = R.drawable.ic_findit_pin,
                        title = "No reports yet",
                        message = "Be the first to log a lost or found item. Saved reports appear here and stay available offline.",
                        actionLabel = "Report a lost item",
                        onActionClick = onReportLostClick,
                    )
                } else {
                    FindItEmptyState(
                        iconRes = R.drawable.ic_search,
                        title = "No matching items",
                        message = "Try a different keyword or reset the category filter to browse recent reports.",
                        actionLabel = "Reset filters",
                        onActionClick = onClearFilters,
                    )
                }
            }
        } else {
            items(uiState.recentItems, key = { it.id }) { item ->
                FindItReportCard(
                    item = item,
                    onClick = { onReportClick(item.id) },
                )
            }
        }
    }
}

@Composable
private fun HomeGreetingHeader(
    openReportCount: Int,
    isLoading: Boolean,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_brand).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            FindItPillBadge(
                label = if (isLoading) "Open: —" else "Open reports: $openReportCount",
                backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(modifier = Modifier.height(FindItSpacing.xs))
        Text(
            text = "Welcome back",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = stringResource(R.string.home_tagline),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun HomeQuickActionsRow(
    onReportLostClick: () -> Unit,
    onReportFoundClick: () -> Unit,
) {
    val statusColors = findItStatusColors()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
    ) {
        QuickActionCard(
            title = "Report Lost",
            subtitle = "Missing an item",
            iconRes = R.drawable.ic_lost_badge,
            accentColor = statusColors.warning,
            containerColor = statusColors.warningContainer,
            onClick = onReportLostClick,
            modifier = Modifier.weight(1f),
        )
        QuickActionCard(
            title = "Report Found",
            subtitle = "Turned something in",
            iconRes = R.drawable.ic_found_badge,
            accentColor = statusColors.success,
            containerColor = statusColors.successContainer,
            onClick = onReportFoundClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    @DrawableRes iconRes: Int,
    accentColor: Color,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(FindItSpacing.md)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(containerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.height(FindItSpacing.sm))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    FindItTheme {
        HomeScreen(
            uiState = HomeUiState(openReportCount = 0, totalReportCount = 0, isLoading = false),
            onSearchQueryChange = {},
            onCategorySelected = {},
            onClearFilters = {},
            onReportLostClick = {},
            onReportFoundClick = {},
            onReportClick = {},
            onNavigateToExplore = {},
        )
    }
}
