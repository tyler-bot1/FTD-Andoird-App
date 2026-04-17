package com.fullthrottlediag.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Monospace + tabular figures for RPM, volts, live PID readouts */
val FtdNumericStyle = TextStyle(
    fontFamily      = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
)

/** Compact uppercase tile label — "ENGINE RPM", "SPEED". Small, very letter-spaced. */
val FtdHudTileLabel = TextStyle(
    fontFamily    = FontFamily.Default,
    fontWeight    = FontWeight.Medium,
    fontSize      = 9.sp,
    lineHeight    = 12.sp,
    letterSpacing = 0.8.sp,
)

/** Large monospace value inside sensor tiles — "1823", "97.4" */
val FtdHudTileValue = TextStyle(
    fontFamily          = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
    fontWeight          = FontWeight.Bold,
    fontSize            = 18.sp,
    lineHeight          = 22.sp,
)

/** Small unit label beneath the large value — "RPM", "MPH", "g/s" */
val FtdHudTileUnit = TextStyle(
    fontFamily    = FontFamily.Monospace,
    fontWeight    = FontWeight.Normal,
    fontSize      = 9.sp,
    lineHeight    = 12.sp,
    letterSpacing = 0.4.sp,
)

/**
 * Uppercase section headers — "ADVANCED TOOLS", "ACTIVE SESSIONS".
 * Use with `text.uppercase()` in composables.
 */
fun ftdSectionHeaderStyle(base: TextStyle): TextStyle = base.copy(
    fontWeight    = FontWeight.SemiBold,
    letterSpacing = 1.2.sp,
)

@Composable
fun ftdSectionHeaderTextStyle(): TextStyle =
    ftdSectionHeaderStyle(MaterialTheme.typography.labelLarge)

val FtdTypography = Typography(
    displayLarge  = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,   fontSize = 32.sp, lineHeight = 40.sp),
    displayMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,   fontSize = 28.sp, lineHeight = 36.sp),
    displaySmall  = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    titleLarge    = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    titleMedium   = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    titleSmall    = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge     = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium    = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall     = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge    = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium   = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall    = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)
