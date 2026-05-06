package com.fullthrottlediag.app.core.units

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Compose-side handle to the active [UnitSystem]. Provided once near the
 * app/Activity root from [UnitPreferences.system] so leaf composables (PID
 * tiles, chart axes, freeze-frame rows) don't have to thread the value
 * through every parameter list.
 *
 * Default is the same [UnitPreferences.DEFAULT] used by the persisted store
 * so previews and tests don't NPE if no provider is installed.
 */
val LocalUnitSystem = staticCompositionLocalOf { UnitPreferences.DEFAULT }
