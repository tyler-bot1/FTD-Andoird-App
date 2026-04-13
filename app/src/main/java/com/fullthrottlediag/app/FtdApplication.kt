package com.fullthrottlediag.app

import android.app.Application
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import com.fullthrottlediag.app.core.telemetry.FtdTimberTree
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber

@HiltAndroidApp
class FtdApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // Timber: debug builds also log to Logcat
        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
        Timber.plant(FtdTimberTree())

        // Ship logs to Grafana Alloy → Loki
        FtdTelemetry.init(
            context      = this,
            endpointBase = BuildConfig.OTEL_ENDPOINT,
            appVersion   = BuildConfig.VERSION_NAME,
            deviceLabel  = BuildConfig.DEVICE_LABEL,
        )

        Timber.tag("App").i("FTD started — version=${BuildConfig.VERSION_NAME} device=${BuildConfig.DEVICE_LABEL}")
    }
}
