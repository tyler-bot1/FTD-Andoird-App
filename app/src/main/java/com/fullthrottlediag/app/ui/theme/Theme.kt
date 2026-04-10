package com.fullthrottlediag.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val FtdDarkColors = darkColorScheme(
    primary              = FtdAmber,
    onPrimary            = FtdNavy,
    primaryContainer     = FtdAmberDark,
    onPrimaryContainer   = FtdOnDark,
    secondary            = FtdSlate,
    onSecondary          = FtdOnDark,
    secondaryContainer   = FtdMuted,
    onSecondaryContainer = FtdOnDark,
    tertiary             = FtdInfo,
    onTertiary           = FtdNavy,
    background           = FtdNavy,
    onBackground         = FtdOnDark,
    surface              = FtdNavyCard,
    onSurface            = FtdOnDark,
    surfaceVariant       = FtdNavyElevated,
    onSurfaceVariant     = FtdMutedText,
    outline              = FtdNavyBorder,
    outlineVariant       = FtdMuted,
    error                = FtdError,
    onError              = FtdNavy,
    errorContainer       = Color(0xFF7F1D1D),
    onErrorContainer     = FtdError,
    inverseSurface       = FtdOnDark,
    inverseOnSurface     = FtdNavy,
)

private val FtdLightColors = lightColorScheme(
    primary              = FtdAmberDark,
    onPrimary            = FtdLightSurface,
    primaryContainer     = FtdAmberLight,
    onPrimaryContainer   = FtdNavy,
    secondary            = FtdSlate,
    onSecondary          = FtdLightSurface,
    background           = FtdLightBg,
    onBackground         = FtdNavy,
    surface              = FtdLightSurface,
    onSurface            = FtdNavy,
    error                = FtdError,
    onError              = FtdLightSurface,
)

@Composable
fun FtdTheme(
    content: @Composable () -> Unit,
) {
    // FTD is always dark — matches web app which forces class="dark"
    MaterialTheme(
        colorScheme = FtdDarkColors,
        typography  = FtdTypography,
        content     = content,
    )
}
