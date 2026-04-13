package com.fullthrottlediag.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val FtdDarkColors = darkColorScheme(
    primary            = FtdOrange,
    onPrimary          = FtdGray950,
    primaryContainer   = FtdOrangeDark,
    onPrimaryContainer = FtdGray100,
    secondary          = FtdAmber,
    onSecondary        = FtdGray950,
    tertiary           = FtdInfo,
    background         = FtdGray950,
    onBackground       = FtdGray100,
    surface            = FtdGray900,
    onSurface          = FtdGray100,
    surfaceVariant     = FtdGray800,
    onSurfaceVariant   = FtdGray300,
    surfaceContainerLowest = FtdGray950,
    surfaceContainerLow    = FtdCardBg,
    surfaceContainer       = FtdGray800,
    surfaceContainerHigh   = FtdGray700,
    surfaceContainerHighest = FtdGray600,
    outline            = FtdGray600,
    outlineVariant     = FtdBorder,
    error              = FtdError,
    onError            = FtdGray100,
)

private val FtdLightColors = lightColorScheme(
    primary            = FtdOrangeDark,
    onPrimary          = FtdSurface,
    primaryContainer   = FtdOrangeLight,
    onPrimaryContainer = FtdGray900,
    secondary          = FtdAmber,
    onSecondary        = FtdGray900,
    background         = FtdBackground,
    onBackground       = FtdGray900,
    surface            = FtdSurface,
    onSurface          = FtdGray900,
    outlineVariant     = FtdGray300,
    error              = FtdError,
    onError            = FtdSurface,
)

@Composable
fun FtdTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) FtdDarkColors else FtdLightColors,
        typography  = FtdTypography,
        content     = content,
    )
}
