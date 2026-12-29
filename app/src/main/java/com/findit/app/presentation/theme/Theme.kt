package com.findit.app.presentation.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = Blue,
    onPrimary = White,
    primaryContainer = BlueContainer,
    onPrimaryContainer = Navy,
    secondary = Navy,
    onSecondary = White,
    secondaryContainer = SlateLine,
    onSecondaryContainer = Navy,
    tertiary = SuccessGreen,
    onTertiary = White,
    tertiaryContainer = SuccessContainer,
    onTertiaryContainer = SuccessInk,
    background = Background,
    onBackground = Ink,
    surface = White,
    onSurface = Ink,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = SlateMuted,
    outline = Outline,
    outlineVariant = SlateLine,
    error = ErrorRed,
    onError = White,
)

private val DarkColorScheme = darkColorScheme(
    primary = BlueBright,
    onPrimary = Night,
    primaryContainer = BlueDeep,
    onPrimaryContainer = BlueContainer,
    secondary = BlueBright,
    onSecondary = Night,
    secondaryContainer = Navy,
    onSecondaryContainer = NightMuted,
    tertiary = SuccessBright,
    onTertiary = SuccessInk,
    tertiaryContainer = SuccessInk,
    onTertiaryContainer = SuccessContainer,
    background = Night,
    onBackground = Background,
    surface = NightSurface,
    onSurface = Background,
    surfaceVariant = Navy,
    onSurfaceVariant = NightMuted,
    outline = SlateMuted,
    outlineVariant = NightLine,
    error = ErrorBright,
    onError = ErrorInk,
)

private val FindItShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun FindItTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !darkTheme
            insets.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalFindItStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FindItTypography,
            shapes = FindItShapes,
            content = content,
        )
    }
}

/** Success, warning, and navy for screens that need them. */
@Composable
fun findItStatusColors(): FindItStatusColors = LocalFindItStatusColors.current
