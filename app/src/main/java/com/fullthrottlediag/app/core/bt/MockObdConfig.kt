package com.fullthrottlediag.app.core.bt

import com.fullthrottlediag.app.BuildConfig

/**
 * ─────────────────────────────────────────────
 *  MOCK OBD DATA — EMULATOR / SIMULATOR MODE
 * ─────────────────────────────────────────────
 *
 * When [enabled] is true the app skips Bluetooth entirely and emits
 * realistic simulated OBD frames so you can develop on an Android
 * emulator without a physical adapter.
 *
 * Build-time default: set MOCK_OBD in app/build.gradle.kts.
 * Runtime override:   [MockDataManager] writes [runtimeOverride] so
 *                     the admin toggle takes effect immediately across
 *                     the entire app without a rebuild.
 *
 * Never active in release — BuildConfig.DEBUG guard prevents it.
 */
object MockObdConfig {
    /**
     * Set by [MockDataManager] on startup and whenever the admin toggles
     * mock mode. Null means "use the build-time default".
     */
    @Volatile
    internal var runtimeOverride: Boolean? = null

    val enabled: Boolean
        get() = runtimeOverride ?: (BuildConfig.DEBUG && BuildConfig.MOCK_OBD)
}
