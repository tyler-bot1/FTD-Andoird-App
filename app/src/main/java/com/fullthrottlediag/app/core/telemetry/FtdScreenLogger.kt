package com.fullthrottlediag.app.core.telemetry

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import timber.log.Timber

/**
 * Drop into any screen composable to log enter/leave transitions to Loki.
 *
 * Usage:
 * ```
 * @Composable
 * fun FooScreen(...) {
 *     TrackScreen("foo")
 *     // ...
 * }
 * ```
 */
@Composable
fun TrackScreen(name: String) {
    DisposableEffect(name) {
        Timber.tag("Screen").i("enter screen=$name")
        onDispose {
            Timber.tag("Screen").i("leave screen=$name")
        }
    }
}
