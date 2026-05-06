package com.fullthrottlediag.app.core.bt

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.fullthrottlediag.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single source of truth for mock-data toggle and active vehicle scenario.
 *
 * The admin screen can flip [setMockEnabled] and [setScenario] at runtime;
 * all reactive consumers pick up new values automatically.
 *
 * Only functional in DEBUG builds — no-ops in release.
 */
@Singleton
class MockDataManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isMockEnabled = MutableStateFlow(readPersistedEnabled())
    val isMockEnabled: StateFlow<Boolean> = _isMockEnabled.asStateFlow()

    private val _activeScenario = MutableStateFlow(readPersistedScenario())
    val activeScenario: StateFlow<MockVehicleScenario> = _activeScenario.asStateFlow()

    /** Synchronous read — safe to call from non-Compose code. */
    val isEnabled: Boolean get() = _isMockEnabled.value

    init {
        if (!BuildConfig.MOCK_OBD) {
            MockObdConfig.runtimeOverride = false
            _isMockEnabled.value = false
        } else {
            MockObdConfig.runtimeOverride = _isMockEnabled.value
        }
        MockObdFrameSource.scenario = _activeScenario.value
        Timber.tag("MockData").i(
            "MockDataManager init — enabled=${_isMockEnabled.value} scenario=${_activeScenario.value.name}"
        )
    }

    fun setMockEnabled(enabled: Boolean) {
        if (!BuildConfig.DEBUG) return
        prefs.edit { putBoolean(KEY_MOCK_ENABLED, enabled) }
        MockObdConfig.runtimeOverride = enabled
        _isMockEnabled.value = enabled
        Timber.tag("MockData").i("mock data toggled → $enabled")
    }

    fun setScenario(scenario: MockVehicleScenario) {
        if (!BuildConfig.DEBUG) return
        prefs.edit { putString(KEY_SCENARIO, scenario.name) }
        MockObdFrameSource.scenario = scenario
        MockObdFrameSource.reset()
        _activeScenario.value = scenario
        Timber.tag("MockData").i("mock scenario → ${scenario.name}")
    }

    private fun readPersistedEnabled(): Boolean {
        if (!BuildConfig.DEBUG) return false
        val persisted = prefs.getBoolean(KEY_MOCK_ENABLED, BuildConfig.MOCK_OBD)
        // Build config MOCK_OBD=false is the authoritative "off" signal.
        // A persisted true here means it was left over from a previous build cycle
        // or a session where mock was manually enabled. Clear the stale value so
        // the next cold start also respects the build config.
        if (persisted && !BuildConfig.MOCK_OBD) {
            prefs.edit { remove(KEY_MOCK_ENABLED) }
            return false
        }
        return persisted
    }

    private fun readPersistedScenario(): MockVehicleScenario {
        val name = prefs.getString(KEY_SCENARIO, null) ?: return MockVehicleScenario.HEALTHY_IDLE
        return runCatching { MockVehicleScenario.valueOf(name) }
            .getOrDefault(MockVehicleScenario.HEALTHY_IDLE)
    }

    companion object {
        private const val PREFS_NAME      = "ftd_mock_data_prefs"
        private const val KEY_MOCK_ENABLED = "mock_enabled"
        private const val KEY_SCENARIO     = "mock_scenario"
    }
}
