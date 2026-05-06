package com.fullthrottlediag.app.core.units

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tech-facing measurement system. Drives how every PID's value/unit pair is
 * rendered in the Live Data view, DTC freeze frame, and Leroy summaries.
 *
 *  - [Metric] keeps values in the canonical OBD-II SI units (km/h, °C, kPa,
 *    g/s, km, L/h). This is what the ECU actually returns and the historical
 *    default for the app.
 *  - [Imperial] (a.k.a. US Customary) converts to mph, °F, psi or inHg, lb/min,
 *    miles, and gal/h. Most US technicians read pressures in psi (boost) or
 *    inHg (vacuum/baro) — kPa is essentially a foreign language to them.
 */
enum class UnitSystem { Metric, Imperial }

/**
 * Persisted singleton holding the tech's preferred [UnitSystem]. Mirrors the
 * pattern of [com.fullthrottlediag.app.feature.live.PidPreferences]: simple
 * SharedPreferences-backed store with a [StateFlow] so Compose surfaces
 * recompose automatically on change.
 */
@Singleton
class UnitPreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _system = MutableStateFlow(readInitial())
    val system: StateFlow<UnitSystem> = _system.asStateFlow()

    val current: UnitSystem get() = _system.value

    fun set(system: UnitSystem) {
        prefs.edit { putString(KEY_SYSTEM, system.name) }
        _system.value = system
    }

    private fun readInitial(): UnitSystem = runCatching {
        UnitSystem.valueOf(prefs.getString(KEY_SYSTEM, null) ?: DEFAULT.name)
    }.getOrDefault(DEFAULT)

    companion object {
        private const val PREFS_NAME = "ftd_unit_prefs"
        private const val KEY_SYSTEM = "unit_system"

        // Default to Imperial because the FTD launch market is US repair shops.
        // Anyone outside the US can flip the toggle in Settings.
        val DEFAULT = UnitSystem.Imperial
    }
}
