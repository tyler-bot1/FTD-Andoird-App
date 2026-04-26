package com.fullthrottlediag.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val FtdDarkColors = darkColorScheme(
    primary                 = FtdCyan,
    onPrimary               = FtdGray950,
    primaryContainer        = FtdCyanDark,
    onPrimaryContainer      = FtdGray100,
    secondary               = FtdTeal,
    onSecondary             = FtdGray950,
    secondaryContainer      = FtdTealDark,
    onSecondaryContainer    = FtdGray100,
    tertiary                = FtdInfo,
    background              = FtdGray950,
    onBackground            = FtdGray100,
    surface                 = FtdGray900,
    onSurface               = FtdGray100,
    surfaceVariant          = FtdGray800,
    onSurfaceVariant        = FtdGray400,
    surfaceContainerLowest  = FtdGray950,
    surfaceContainerLow     = FtdCardBg,
    surfaceContainer        = FtdGray700,
    surfaceContainerHigh    = FtdGray600,
    surfaceContainerHighest = Color(0xFF222B3A),
    outline                 = Color(0xFF2E3D50),
    outlineVariant          = FtdBorder,
    error                   = FtdError,
    onError                 = FtdGray100,
    errorContainer          = Color(0xFF3B1420),
    onErrorContainer        = Color(0xFFF4B8C4),
    tertiaryContainer       = Color(0xFF0F2A33),
    onTertiaryContainer     = FtdCyanLight,
)

private val FtdLightColors = lightColorScheme(
    primary            = FtdCyanDark,
    onPrimary          = FtdSurface,
    primaryContainer   = FtdCyanLight,
    onPrimaryContainer = FtdGray900,
    secondary          = FtdTealDark,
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
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) FtdDarkColors else FtdLightColors,
        typography  = FtdTypography,
        content     = content,
    )
}
