package com.findit.app.presentation.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.presentation.components.FindItBrandLockup
import com.findit.app.presentation.components.FindItCard
import com.findit.app.presentation.components.FindItPrimaryButton
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.theme.findItStatusColors
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val stepLabel: String,
    val title: String,
    val description: String,
    @param:DrawableRes val iconRes: Int,
    val highlightLabel: String,
    val isAccentSuccess: Boolean = false,
    val isAccentWarning: Boolean = false,
)

@Composable
fun OnboardingScreen(
    onCompleteOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages = listOf(
        OnboardingPage(
            stepLabel = "01 • REPORT LOST",
            title = "Report lost items in seconds",
            description = "Share clear item details, category, and last seen location so people nearby know what to watch for.",
            iconRes = R.drawable.ic_lost_badge,
            highlightLabel = "Structured details make matching faster",
            isAccentWarning = true,
        ),
        OnboardingPage(
            stepLabel = "02 • LOG FOUND",
            title = "Turn in what you find",
            description = "Post discovered belongings with drop-off location details so rightful owners can spot them quickly.",
            iconRes = R.drawable.ic_found_badge,
            highlightLabel = "Trusted campus & community handoffs",
            isAccentSuccess = true,
        ),
        OnboardingPage(
            stepLabel = "03 • RECOVER SAFELY",
            title = "Track & recover belongings",
            description = "Filter active posts, follow status updates from Open to Resolved, and get notified on potential matches.",
            iconRes = R.drawable.ic_shield_check,
            highlightLabel = "Transparent status tracking end to end",
        ),
    )

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val isLastPage = pagerState.currentPage == pages.lastIndex

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = FindItSpacing.lg, vertical = FindItSpacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FindItBrandLockup()
                TextButton(onClick = onCompleteOnboarding) {
                    Text(
                        text = "Skip",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { pageIndex ->
                OnboardingPageContent(page = pages[pageIndex])
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = FindItSpacing.lg),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(pages.size) { index ->
                    val isSelected = pagerState.currentPage == index
                    val width by animateDpAsState(
                        targetValue = if (isSelected) 24.dp else 8.dp,
                        label = "dotWidth",
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .height(8.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            ),
                    )
                }
            }

            FindItPrimaryButton(
                text = if (isLastPage) "Get Started" else "Next",
                onClick = {
                    if (isLastPage) {
                        onCompleteOnboarding()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
            )
            Spacer(modifier = Modifier.height(FindItSpacing.sm))
        }
    }
}

@Composable
private fun OnboardingPageContent(
    page: OnboardingPage,
) {
    val statusColors = findItStatusColors()
    val containerColor: Color
    val iconTint: Color
    when {
        page.isAccentWarning -> {
            containerColor = statusColors.warningContainer
            iconTint = statusColors.warning
        }
        page.isAccentSuccess -> {
            containerColor = statusColors.successContainer
            iconTint = statusColors.success
        }
        else -> {
            containerColor = MaterialTheme.colorScheme.primaryContainer
            iconTint = MaterialTheme.colorScheme.primary
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = FindItSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(page.iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(56.dp),
            )
        }

        Spacer(modifier = Modifier.height(FindItSpacing.xl))

        Text(
            text = page.stepLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )

        Spacer(modifier = Modifier.height(FindItSpacing.sm))

        Text(
            text = page.title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(FindItSpacing.md))

        Text(
            text = page.description,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(FindItSpacing.lg))

        FindItCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_shield_check),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(FindItSpacing.sm))
                Text(
                    text = page.highlightLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingScreenPreview() {
    FindItTheme {
        OnboardingScreen(onCompleteOnboarding = {})
    }
}
