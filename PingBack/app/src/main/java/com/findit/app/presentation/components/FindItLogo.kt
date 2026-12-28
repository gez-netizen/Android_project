package com.findit.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.findItStatusColors

/**
 * Reusable FindIt brand mark used across Splash, Onboarding, and Welcome.
 */
@Composable
fun FindItLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    iconSize: Dp = 32.dp,
    onDarkSurface: Boolean = false,
) {
    val containerColor = if (onDarkSurface) {
        MaterialTheme.colorScheme.primary
    } else {
        findItStatusColors().navy
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_findit_pin),
            contentDescription = "FindIt logo",
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun FindItBrandLockup(
    modifier: Modifier = Modifier,
    onDarkSurface: Boolean = false,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FindItLogoBadge(
            size = 40.dp,
            iconSize = 22.dp,
            onDarkSurface = onDarkSurface,
        )
        Spacer(modifier = Modifier.width(FindItSpacing.sm))
        Text(
            text = "FindIt",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = if (onDarkSurface) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onBackground
            },
        )
    }
}
