package com.findit.app.presentation.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.presentation.components.FindItLogoBadge
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.theme.Navy
import com.findit.app.presentation.theme.White
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    isAuthReady: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alpha = remember { Animatable(0f) }
    val scale = remember { Animatable(0.9f) }
    var splashDelayDone by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
            )
        }
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
            )
        }
        delay(1100)
        splashDelayDone = true
    }

    LaunchedEffect(splashDelayDone, isAuthReady) {
        if (splashDelayDone && isAuthReady) {
            onFinished()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Navy)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(FindItSpacing.lg),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .alpha(alpha.value)
                .scale(scale.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            FindItLogoBadge(
                size = 84.dp,
                iconSize = 42.dp,
                onDarkSurface = true,
            )
            Spacer(modifier = Modifier.height(FindItSpacing.lg))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = White,
            )
            Spacer(modifier = Modifier.height(FindItSpacing.xs))
            Text(
                text = "${stringResource(R.string.home_headline)} ${stringResource(R.string.home_tagline)}",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFCBD5E1),
            )
        }

        Text(
            text = "Smart Lost & Found",
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFF93C5FD),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = FindItSpacing.lg)
                .alpha(alpha.value),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SplashScreenPreview() {
    FindItTheme {
        SplashScreen(isAuthReady = true, onFinished = {})
    }
}
