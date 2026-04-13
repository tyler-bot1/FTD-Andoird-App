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
 * TO DISABLE: set MOCK_OBD=false in app/build.gradle.kts
 *             (debug buildConfigField) or flip the constant below.
 *
 * Never ships to release — BuildConfig.DEBUG guard prevents it.
 */
object MockObdConfig {
    val enabled: Boolean = BuildConfig.DEBUG && BuildConfig.MOCK_OBD
}
