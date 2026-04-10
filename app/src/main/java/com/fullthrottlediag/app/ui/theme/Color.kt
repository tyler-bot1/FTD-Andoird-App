package com.fullthrottlediag.app.ui.theme

import androidx.compose.ui.graphics.Color

// ── FTD Web-App-Matching Palette ─────────────────────────────────────────────
// Background: hsl(226, 45%, 7%)  = #0F1522  (dark navy, NOT pure black)
// Primary:    hsl(38,  92%, 50%) = #FCA311  (amber/orange)
// Card:       hsl(226, 45%, 10%)= #161E2E
// Secondary:  hsl(226, 30%, 18%)= #3B4866
// Muted:      hsl(226, 30%, 15%)= #30394A

val FtdNavy          = Color(0xFF0F1522)   // main background
val FtdNavyCard      = Color(0xFF161E2E)   // card surface
val FtdNavyElevated  = Color(0xFF1E2A3F)   // slightly elevated surfaces
val FtdNavyBorder    = Color(0xFF2A3A54)   // borders & outlines

val FtdAmber         = Color(0xFFFCA311)   // primary / accent (web: hsl 38 92% 50%)
val FtdAmberDark     = Color(0xFFD48A00)   // primaryContainer
val FtdAmberLight    = Color(0xFFFFD05A)   // light variant

val FtdSlate         = Color(0xFF3B4866)   // secondary (web: hsl 226 30% 18%)
val FtdMuted         = Color(0xFF30394A)   // muted backgrounds
val FtdMutedText     = Color(0xFF8A9BB5)   // secondary text (web: hsl 215 20% 65%)

val FtdOnDark        = Color(0xFFF5F5F8)   // primary text on dark (near-white)
val FtdOnDarkSub     = Color(0xFFB0BDD0)   // secondary text

// Semantic status colors
val FtdSuccess       = Color(0xFF4ADE80)   // green — connected, ok
val FtdWarning       = Color(0xFFFB923C)   // orange — warning thresholds
val FtdError         = Color(0xFFF87171)   // red — critical / error
val FtdInfo          = Color(0xFF60A5FA)   // blue — informational

// Chart palette
val FtdChartOrange   = Color(0xFFFCA311)
val FtdChartRed      = Color(0xFFF87171)
val FtdChartGreen    = Color(0xFF4ADE80)
val FtdChartBlue     = Color(0xFF60A5FA)
val FtdChartPurple   = Color(0xFFC084FC)

// Light theme fallbacks (app is dark-first)
val FtdLightBg       = Color(0xFFF5F5F8)
val FtdLightSurface  = Color(0xFFFFFFFF)
