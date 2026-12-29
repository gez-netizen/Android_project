package com.findit.app.presentation.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val Navy = Color(0xFF172554)
val Blue = Color(0xFF2563EB)
val Background = Color(0xFFF8FAFC)
val White = Color(0xFFFFFFFF)
val SuccessGreen = Color(0xFF16A34A)
val WarningAmber = Color(0xFFF59E0B)
val Ink = Color(0xFF0F172A)

val BlueContainer = Color(0xFFDBEAFE)
val SlateMuted = Color(0xFF475569)
val SlateLine = Color(0xFFE2E8F0)
val Outline = Color(0xFFCBD5E1)
val SurfaceMuted = Color(0xFFF1F5F9)
val SuccessContainer = Color(0xFFDCFCE7)
val SuccessInk = Color(0xFF14532D)
val WarningContainer = Color(0xFFFEF3C7)
val WarningInk = Color(0xFF78350F)
val WarningNightContainer = Color(0xFF451A03)
val ErrorRed = Color(0xFFDC2626)

val BlueBright = Color(0xFF60A5FA)
val Night = Color(0xFF0F172A)
val NightSurface = Color(0xFF1E293B)
val NightLine = Color(0xFF334155)
val NightMuted = Color(0xFFCBD5E1)
val BlueDeep = Color(0xFF1E3A8A)
val SuccessBright = Color(0xFF4ADE80)
val WarningBright = Color(0xFFFBBF24)
val ErrorBright = Color(0xFFF87171)
val ErrorInk = Color(0xFF450A0A)

/**
 * Brand colors that are not part of the main Material roles.
 * Read them with findItStatusColors().
 */
@Immutable
data class FindItStatusColors(
    val navy: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
)

val LightStatusColors = FindItStatusColors(
    navy = Navy,
    success = SuccessGreen,
    onSuccess = White,
    successContainer = SuccessContainer,
    onSuccessContainer = SuccessInk,
    warning = WarningAmber,
    onWarning = Ink,
    warningContainer = WarningContainer,
    onWarningContainer = WarningInk,
)

val DarkStatusColors = FindItStatusColors(
    navy = Navy,
    success = SuccessBright,
    onSuccess = SuccessInk,
    successContainer = SuccessInk,
    onSuccessContainer = SuccessContainer,
    warning = WarningBright,
    onWarning = Ink,
    warningContainer = WarningNightContainer,
    onWarningContainer = WarningContainer,
)

val LocalFindItStatusColors = staticCompositionLocalOf { LightStatusColors }
