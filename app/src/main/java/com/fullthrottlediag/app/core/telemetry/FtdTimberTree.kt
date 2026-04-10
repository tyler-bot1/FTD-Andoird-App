package com.fullthrottlediag.app.core.telemetry

import android.util.Log
import timber.log.Timber

/**
 * Timber tree that forwards every log record to [FtdTelemetry] for shipment
 * to Grafana Alloy.  Installed in [com.fullthrottlediag.app.FtdApplication].
 */
class FtdTimberTree : Timber.Tree() {
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        val severity = when (priority) {
            Log.VERBOSE -> FtdTelemetry.SEVERITY_DEBUG
            Log.DEBUG   -> FtdTelemetry.SEVERITY_DEBUG
            Log.INFO    -> FtdTelemetry.SEVERITY_INFO
            Log.WARN    -> FtdTelemetry.SEVERITY_WARN
            Log.ERROR   -> FtdTelemetry.SEVERITY_ERROR
            Log.ASSERT  -> FtdTelemetry.SEVERITY_FATAL
            else        -> FtdTelemetry.SEVERITY_INFO
        }
        FtdTelemetry.log(severity, tag ?: "app", message, t)
    }
}
