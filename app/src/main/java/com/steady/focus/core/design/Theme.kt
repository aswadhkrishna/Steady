package com.steady.focus.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SteadyDarkColorScheme = darkColorScheme(
    primary = SteadyColors.AccentMint,
    onPrimary = SteadyColors.BgPrimary,
    secondary = SteadyColors.AccentMint,
    onSecondary = SteadyColors.BgPrimary,
    background = SteadyColors.BgPrimary,
    onBackground = SteadyColors.TextPrimary,
    surface = SteadyColors.SurfaceElevated,
    onSurface = SteadyColors.TextPrimary,
    surfaceVariant = SteadyColors.SurfaceGlass,
    onSurfaceVariant = SteadyColors.TextMuted,
    outline = SteadyColors.BorderHairline,
    error = SteadyColors.SemanticRoastRed,
    onError = SteadyColors.TextPrimary
)

@Composable
fun SteadyTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SteadyDarkColorScheme,
        typography = SteadyTypography,
        content = content
    )
}
