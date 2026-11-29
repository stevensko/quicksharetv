package com.quickshare.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

private val QuickShareTvColorScheme = darkColorScheme(
    primary = TvPrimary,
    onPrimary = TvOnPrimary,
    primaryContainer = TvPrimaryContainer,
    onPrimaryContainer = TvOnPrimaryContainer,
    secondary = TvSecondary,
    onSecondary = TvOnSecondary,
    background = TvBackground,
    onBackground = TvOnSurface,
    surface = TvSurface,
    onSurface = TvOnSurface,
    surfaceVariant = TvSurfaceVariant,
    onSurfaceVariant = TvOnSurfaceMuted,
    error = StatusError,
    onError = TvOnPrimary,
    border = TvBorderSubtle
)

@Composable
fun QuickShareTVTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = QuickShareTvColorScheme,
        typography = Typography,
        content = content
    )
}
