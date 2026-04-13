package com.fullthrottlediag.app.ui.theme

import androidx.compose.ui.graphics.Color

// FTD brand palette — matches web app design language
val FtdOrange        = Color(0xFFFF6B00)
val FtdOrangeDark    = Color(0xFFE05A00)
val FtdOrangeLight   = Color(0xFFFF8C33)
val FtdAmber         = Color(0xFFFFB347)

// Dark surface palette (app is dark-theme first)
val FtdGray950       = Color(0xFF0A0A0A)
val FtdGray900       = Color(0xFF111111)
val FtdGray800       = Color(0xFF1A1A1A)
val FtdGray700       = Color(0xFF2A2A2A)
val FtdGray600       = Color(0xFF3A3A3A)
val FtdGray400       = Color(0xFF9A9A9A)
val FtdGray300       = Color(0xFFB0B0B0)
val FtdGray100       = Color(0xFFE8E8E8)

// Bordered diagnostic cards (web parity)
val FtdBorder        = Color(0xFF2A2A2A) // matches FtdGray700 — explicit alias for outlines
val FtdCardBg        = Color(0xFF141414) // elevated card surface

// Semantic
val FtdSuccess       = Color(0xFF22C55E)
val FtdWarning       = Color(0xFFF59E0B)
val FtdError         = Color(0xFFEF4444)
val FtdInfo          = Color(0xFF3B82F6)

// Light theme (minimal — app is dark-first)
val FtdSurface       = Color(0xFFFAFAFA)
val FtdBackground    = Color(0xFFF5F5F5)
