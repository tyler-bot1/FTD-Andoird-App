package com.fullthrottlediag.app.ui.theme

import androidx.compose.ui.graphics.Color

// ── Navy background ramp ────────────────────────────────────────────────
val FtdGray950       = Color(0xFF07090F)   // deepest background
val FtdGray900       = Color(0xFF0C0F18)   // scaffold / nav bar
val FtdGray800       = Color(0xFF121827)   // alternate background band
val FtdGray700       = Color(0xFF161D2B)   // card surface
val FtdGray600       = Color(0xFF1B2331)   // elevated surface
val FtdGray400       = Color(0xFF9AA3B2)   // secondary text
val FtdGray300       = Color(0xFFB4BCCA)   // tertiary text
val FtdGray100       = Color(0xFFF4F6F8)   // primary text

// ── Bordered diagnostic cards ───────────────────────────────────────────
val FtdBorder        = Color(0xFF243646)   // cool blue-gray outline
val FtdCardBg        = Color(0xFF161D2B)   // card surface (alias of FtdGray700)

// ── Primary accent — cyan ───────────────────────────────────────────────
val FtdCyan          = Color(0xFF31D8F0)   // active / live / AI / primary CTA
val FtdCyanDark      = Color(0xFF1BA8C0)   // pressed / container variant
val FtdCyanLight     = Color(0xFF6EE7F7)   // light tint for badges

// ── Secondary accent — teal ─────────────────────────────────────────────
val FtdTeal          = Color(0xFF25E3D8)   // supporting accent
val FtdTealDark      = Color(0xFF18A89F)   // container variant

// ── Legacy aliases (keep names so existing imports compile, values now map to new palette)
val FtdOrange        = FtdCyan             // primary accent alias
val FtdOrangeDark    = FtdCyanDark
val FtdOrangeLight   = FtdCyanLight
val FtdAmber         = FtdTeal             // secondary accent alias
val FtdAmberBorder   = FtdBorder           // amber border → standard border

// ── Semantic ────────────────────────────────────────────────────────────
val FtdSuccess       = Color(0xFF23C96B)
val FtdWarning       = Color(0xFFD7A63A)
val FtdError         = Color(0xFFE03A4A)
val FtdInfo          = Color(0xFF31D8F0)   // same as cyan for consistency

// ── Light theme (minimal — app is dark-first) ───────────────────────────
val FtdSurface       = Color(0xFFFAFAFA)
val FtdBackground    = Color(0xFFF5F5F5)

// ── HUD dashboard accent tokens ─────────────────────────────────────────
val FtdSparkline     = Color(0xFF31D8F0)   // cyan sparkline in sensor tiles
val FtdErrorSurface  = Color(0xFF1A0F14)   // near-black with red cast, DTC fault card background
