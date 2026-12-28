package com.findit.app.presentation.profile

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.ThemeMode
import com.findit.app.presentation.components.FeatureComingSoonDialog
import com.findit.app.presentation.components.FindItCard
import com.findit.app.presentation.components.FindItPillBadge
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.theme.findItStatusColors

@Composable
fun ProfileScreen(
    uiState: ProfileUiState,
    onPersonaSelected: (DemoPersona) -> Unit,
    onOpenRecoveryRequestsClick: () -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onPushAlertsChanged: (Boolean) -> Unit,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    pendingDialog?.let { (title, message) ->
        FeatureComingSoonDialog(
            title = title,
            description = message,
            onDismiss = { pendingDialog = null },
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
            Text(
                text = "Profile",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        item {
            FindItCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(findItStatusColors().navy),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = uiState.activePersona.initials,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.width(FindItSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                        ) {
                            Text(
                                text = uiState.activePersona.displayName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(modifier = Modifier.height(FindItSpacing.xs))
                        Text(
                            text = uiState.activePersona.roleLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(FindItSpacing.md))
                Text(
                    text = "Switch Demo Persona (for testing two-party recovery offline)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.xs))

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    DemoPersona.entries.forEachIndexed { index, persona ->
                        SegmentedButton(
                            selected = uiState.activePersona == persona,
                            onClick = { onPersonaSelected(persona) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = DemoPersona.entries.size,
                            ),
                        ) {
                            Text(
                                text = if (persona == DemoPersona.GUEST_OWNER) "Alex (Demo 1)" else "Sam (Demo 2)",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }

        item {
            FindItCard(
                modifier = Modifier.clickable(onClick = onOpenRecoveryRequestsClick),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield_check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(FindItSpacing.sm))
                        Column {
                            Text(
                                text = "My Recovery Requests",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${uiState.submittedRequestsCount} submitted • ${uiState.incomingPendingCount} pending review",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (uiState.incomingPendingCount > 0) {
                        FindItPillBadge(
                            label = "${uiState.incomingPendingCount} new",
                            backgroundColor = findItStatusColors().warningContainer,
                            contentColor = findItStatusColors().onWarningContainer,
                        )
                        Spacer(modifier = Modifier.width(FindItSpacing.xs))
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_forward),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        item {
            FindItCard {
                Text(
                    text = "Your Activity",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    ProfileStatItem(
                        value = uiState.totalCount.toString(),
                        label = "Saved",
                        modifier = Modifier.weight(1f),
                    )
                    ProfileStatItem(
                        value = uiState.openCount.toString(),
                        label = "Open",
                        modifier = Modifier.weight(1f),
                    )
                    ProfileStatItem(
                        value = uiState.resolvedCount.toString(),
                        label = "Resolved",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            FindItCard {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.xs))
                Text(
                    text = "Switch between System, Light, and Dark themes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.md))

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = uiState.themeMode == mode,
                            onClick = { onThemeModeSelected(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ThemeMode.entries.size,
                            ),
                        ) {
                            Text(mode.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        item {
            FindItCard {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.sm))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = FindItSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Match & Recovery Alerts",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Notify when recovery claims or approvals happen",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(FindItSpacing.sm))
                    Switch(
                        checked = uiState.pushAlertsEnabled,
                        onCheckedChange = onPushAlertsChanged,
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = FindItSpacing.sm),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            pendingDialog = "Firebase & Campus Auth" to
                                "Live multi-device authentication and cloud verification are reserved for a later phase. Offline local demo verification is active right now."
                        }
                        .padding(vertical = FindItSpacing.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Account & Cloud Sync",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Offline demo mode active",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_forward),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onLogoutClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_logout),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(FindItSpacing.sm))
                Text(
                    text = "Log Out",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun ProfileStatItem(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(FindItSpacing.xs))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    FindItTheme {
        ProfileScreen(
            uiState = ProfileUiState(openCount = 1, resolvedCount = 2, totalCount = 3),
            onPersonaSelected = {},
            onOpenRecoveryRequestsClick = {},
            onThemeModeSelected = {},
            onPushAlertsChanged = {},
            onLogoutClick = {},
        )
    }
}
