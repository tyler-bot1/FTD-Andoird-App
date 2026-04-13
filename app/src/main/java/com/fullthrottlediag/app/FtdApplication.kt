package com.fullthrottlediag.app

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import com.fullthrottlediag.app.core.telemetry.FtdTimberTree
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber

@HiltAndroidApp
class FtdApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
        Timber.plant(FtdTimberTree())

        FtdTelemetry.init(
            context      = this,
            endpointBase = BuildConfig.OTEL_ENDPOINT,
            appVersion   = BuildConfig.VERSION_NAME,
            deviceLabel  = BuildConfig.DEVICE_LABEL,
        )

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                Timber.tag("App").i("app foreground")
            }
            override fun onStop(owner: LifecycleOwner) {
                Timber.tag("App").i("app background")
            }
        })

        Timber.tag("App").i("FTD started — version=${BuildConfig.VERSION_NAME} device=${BuildConfig.DEVICE_LABEL}")
    }
}
