package com.fullthrottlediag.app.feature.live

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.fullthrottlediag.app.feature.hub.ALL_PIDS
import com.fullthrottlediag.app.feature.hub.DEFAULT_VISIBLE_PID_KEYS
import com.fullthrottlediag.app.feature.hub.PID_INDEX
import com.fullthrottlediag.app.feature.hub.PidCategory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persistent per-PID visibility toggle for the Live Data view.
 *
 * Two operating modes selectable by the user:
 *  - [PidVisibilityMode.CriticalOnly] — default; only the ~15 PIDs flagged
 *    `isCritical = true` in [ALL_PIDS] render tiles. Keeps the first-time
 *    view uncluttered while every PID still polls in the background.
 *  - [PidVisibilityMode.Custom] — uses [visiblePidKeys] as an explicit
 *    allow-list. Techs drop into this mode the moment they flip any tile or
 *    category in the "Manage PIDs" sheet.
 *
 * Persisted via SharedPreferences (same pattern as [MockDataManager]) so
 * process death / cold start restore the tech's last tile selection.
 */
enum class PidVisibilityMode { CriticalOnly, Custom }

data class PidVisibilityState(
    val mode: PidVisibilityMode,
    /** Effective set of visible PID keys given [mode]. Always resolved, never empty when data exists. */
    val visiblePidKeys: Set<String>,
)

@Singleton
class PidPreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readInitial())
    val state: StateFlow<PidVisibilityState> = _state.asStateFlow()

    private val _showGraphPidPresets = MutableStateFlow(readShowGraphPidPresets())
    val showGraphPidPresets: StateFlow<Boolean> = _showGraphPidPresets.asStateFlow()

    /** Synchronous snapshot of visible PID keys respecting [mode]. */
    val visiblePidKeys: Set<String> get() = _state.value.visiblePidKeys

    /** Toggle a single PID. Switches to [PidVisibilityMode.Custom] if not already. */
    fun togglePid(key: String) {
        val current = _state.value.visiblePidKeys
        val next = if (key in current) current - key else current + key
        writeCustom(next)
    }

    /** Toggle every PID in a category. If any PID in the category is hidden, turn them all on; else turn them all off. */
    fun toggleCategory(category: PidCategory) {
        val current = _state.value.visiblePidKeys
        val categoryKeys = ALL_PIDS.filter { it.category == category }.map { it.key }
        val anyHidden = categoryKeys.any { it !in current }
        val next = if (anyHidden) current + categoryKeys else current - categoryKeys.toSet()
        writeCustom(next)
    }

    /** Set the visible set exactly. Switches to [PidVisibilityMode.Custom]. */
    fun setVisible(keys: Set<String>) = writeCustom(keys)

    /** Revert to the default critical set. */
    fun resetToDefault() {
        prefs.edit {
            putString(KEY_MODE, PidVisibilityMode.CriticalOnly.name)
            remove(KEY_VISIBLE_KEYS)
        }
        _state.value = PidVisibilityState(
            mode = PidVisibilityMode.CriticalOnly,
            visiblePidKeys = DEFAULT_VISIBLE_PID_KEYS,
        )
    }

    /** Show every PID known to the app. Switches to [PidVisibilityMode.Custom]. */
    fun showAll() = writeCustom(ALL_PIDS.map { it.key }.toSet())

    fun setShowGraphPidPresets(show: Boolean) {
        prefs.edit { putBoolean(KEY_SHOW_GRAPH_PID_PRESETS, show) }
        _showGraphPidPresets.value = show
    }

    /** True when the category has every PID visible. */
    fun isCategoryFullyVisible(category: PidCategory): Boolean {
        val cur = _state.value.visiblePidKeys
        return ALL_PIDS.filter { it.category == category }.all { it.key in cur }
    }

    /** True when the category has at least one PID visible. */
    fun isCategoryPartiallyVisible(category: PidCategory): Boolean {
        val cur = _state.value.visiblePidKeys
        return ALL_PIDS.filter { it.category == category }.any { it.key in cur }
    }

    private fun writeCustom(keys: Set<String>) {
        // Filter to only PID keys the app actually knows about so stale entries
        // from prior versions can't outlive a rename.
        val sanitized = keys.filter { it in PID_INDEX }.toSet()
        prefs.edit {
            putString(KEY_MODE, PidVisibilityMode.Custom.name)
            putStringSet(KEY_VISIBLE_KEYS, sanitized)
        }
        _state.value = PidVisibilityState(
            mode = PidVisibilityMode.Custom,
            visiblePidKeys = sanitized,
        )
    }

    private fun readInitial(): PidVisibilityState {
        val mode = runCatching {
            PidVisibilityMode.valueOf(prefs.getString(KEY_MODE, null) ?: PidVisibilityMode.CriticalOnly.name)
        }.getOrDefault(PidVisibilityMode.CriticalOnly)
        val visible = when (mode) {
            PidVisibilityMode.CriticalOnly -> DEFAULT_VISIBLE_PID_KEYS
            PidVisibilityMode.Custom -> prefs.getStringSet(KEY_VISIBLE_KEYS, null)
                ?.filter { it in PID_INDEX }
                ?.toSet()
                ?.ifEmpty { DEFAULT_VISIBLE_PID_KEYS }
                ?: DEFAULT_VISIBLE_PID_KEYS
        }
        return PidVisibilityState(mode = mode, visiblePidKeys = visible)
    }

    private fun readShowGraphPidPresets(): Boolean =
        prefs.getBoolean(KEY_SHOW_GRAPH_PID_PRESETS, true)

    companion object {
        private const val PREFS_NAME = "ftd_pid_prefs"
        private const val KEY_MODE = "pid_visibility_mode"
        private const val KEY_VISIBLE_KEYS = "pid_visibility_visible_keys"
        private const val KEY_SHOW_GRAPH_PID_PRESETS = "pid_visibility_show_graph_presets"
    }
}
