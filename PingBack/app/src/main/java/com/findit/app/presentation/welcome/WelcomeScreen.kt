package com.findit.app.presentation.welcome

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.presentation.components.FeatureComingSoonDialog
import com.findit.app.presentation.components.FindItBrandLockup
import com.findit.app.presentation.components.FindItCard
import com.findit.app.presentation.components.FindItPrimaryButton
import com.findit.app.presentation.components.FindItSecondaryButton
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.theme.findItStatusColors

@Composable
fun WelcomeScreen(
    onGuestDemoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingAuthAction by remember { mutableStateOf<String?>(null) }

    pendingAuthAction?.let { actionTitle ->
        FeatureComingSoonDialog(
            title = "$actionTitle coming in Phase 3",
            description = "Account sign-in and registration are scheduled for the authentication phase. Use Guest Demo below to explore the full FindIt interface right now.",
            onDismiss = { pendingAuthAction = null },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FindItSpacing.lg, vertical = FindItSpacing.xl),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                FindItBrandLockup()

                Spacer(modifier = Modifier.height(FindItSpacing.xl))

                Text(
                    text = stringResource(R.string.home_headline),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.home_tagline),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.primary,
                )

                Spacer(modifier = Modifier.height(FindItSpacing.md))

                Text(
                    text = "A smart, community-powered way to report missing valuables, log found items, and verify safe recoveries.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(FindItSpacing.lg))

                FindItCard {
                    WelcomeHighlightRow(
                        iconRes = R.drawable.ic_lost_badge,
                        title = "Structured Lost & Found Posts",
                        subtitle = "Categorized items with clear pickup & location details.",
                        isWarning = true,
                    )
                    Spacer(modifier = Modifier.height(FindItSpacing.md))
                    WelcomeHighlightRow(
                        iconRes = R.drawable.ic_found_badge,
                        title = "Live Recovery Status",
                        subtitle = "Track items cleanly from Open to Resolved.",
                        isSuccess = true,
                    )
                }
            }

            Spacer(modifier = Modifier.height(FindItSpacing.xl))

            Column(
                verticalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
            ) {
                FindItPrimaryButton(
                    text = "Continue as Guest Demo",
                    onClick = onGuestDemoClick,
                )

                FilledTonalButton(
                    onClick = { pendingAuthAction = "Login" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(
                        text = "Log In",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                FindItSecondaryButton(
                    text = "Create Account",
                    onClick = { pendingAuthAction = "Registration" },
                )

                Spacer(modifier = Modifier.height(FindItSpacing.xs))

                Text(
                    text = "Guest Demo lets you preview all screens, filters, and theme controls without an account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WelcomeHighlightRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    isSuccess: Boolean = false,
    isWarning: Boolean = false,
) {
    val statusColors = findItStatusColors()
    val tint = when {
        isSuccess -> statusColors.success
        isWarning -> statusColors.warning
        else -> MaterialTheme.colorScheme.primary
    }

    Row(verticalAlignment = Alignment.Top) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp),
        )
        Spacer(modifier = Modifier.width(FindItSpacing.sm))
        Column {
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
private fun WelcomeScreenPreview() {
    FindItTheme {
        WelcomeScreen(onGuestDemoClick = {})
    }
}
