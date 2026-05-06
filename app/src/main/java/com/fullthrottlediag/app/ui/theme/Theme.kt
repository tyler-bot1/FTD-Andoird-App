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
    primary                 = FtdCyanDark,
    onPrimary               = Color(0xFFFFFFFF),
    primaryContainer        = FtdCyanLight,
    onPrimaryContainer      = FtdGray950,
    secondary               = FtdTealDark,
    onSecondary             = Color(0xFFFFFFFF),
    secondaryContainer      = Color(0xFFB6F3EE),
    onSecondaryContainer    = FtdGray950,
    tertiary                = FtdInfo,
    onTertiary              = Color(0xFFFFFFFF),
    tertiaryContainer       = Color(0xFFCFF3FA),
    onTertiaryContainer     = FtdGray950,
    background              = FtdBackground,
    onBackground            = FtdGray950,
    surface                 = FtdSurface,
    onSurface               = FtdGray950,
    surfaceVariant          = Color(0xFFE7EBF0),
    onSurfaceVariant        = Color(0xFF4A5566),
    surfaceContainerLowest  = Color(0xFFFFFFFF),
    surfaceContainerLow     = Color(0xFFF7F8FA),
    surfaceContainer        = Color(0xFFEFF1F5),
    surfaceContainerHigh    = Color(0xFFE7EAEF),
    surfaceContainerHighest = Color(0xFFDFE3EA),
    outline                 = Color(0xFFB0B8C4),
    outlineVariant          = Color(0xFFD3D8E0),
    error                   = FtdError,
    onError                 = Color(0xFFFFFFFF),
    errorContainer          = Color(0xFFFADADF),
    onErrorContainer        = Color(0xFF5A0E18),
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
