package com.fullthrottlediag.app

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.fullthrottlediag.app.core.bt.oem.db.OemPidDatabase
import com.fullthrottlediag.app.core.telemetry.CrashReporter
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import com.fullthrottlediag.app.core.telemetry.FtdTimberTree
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import timber.log.Timber

@HiltAndroidApp
class FtdApplication : Application() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface CrashReporterEntryPoint {
        fun crashReporter(): CrashReporter
    }

    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
        Timber.plant(FtdTimberTree())

        FtdTelemetry.init(
            context       = this,
            endpointBase  = BuildConfig.OTEL_ENDPOINT,
            appVersion    = BuildConfig.VERSION_NAME,
            deviceLabel   = BuildConfig.DEVICE_LABEL,
            buildNumber   = BuildConfig.BUILD_NUMBER,
            applicationId = BuildConfig.APPLICATION_ID,
        )

        OemPidDatabase.init(this)

        // Install the crash capture + drain pipeline. We pull CrashReporter
        // through a Hilt EntryPoint because Application.onCreate runs before
        // standard @Inject is available on the Application class itself.
        try {
            val reporter = EntryPointAccessors
                .fromApplication(this, CrashReporterEntryPoint::class.java)
                .crashReporter()
            reporter.install()
        } catch (e: Throwable) {
            // Never let crash-reporter setup take down the app.
            Timber.tag("CrashReporter").e(e, "failed to install crash reporter")
        }

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                Timber.tag("App").i("app foreground")
                // Opportunistic drain whenever the app comes to foreground.
                try {
                    EntryPointAccessors
                        .fromApplication(this@FtdApplication, CrashReporterEntryPoint::class.java)
                        .crashReporter()
                        .drainAsync()
                } catch (_: Throwable) { /* ignore */ }
            }
            override fun onStop(owner: LifecycleOwner) {
                Timber.tag("App").i("app background")
            }
        })

        Timber.tag("App").i(
            "FTD started — version=${BuildConfig.VERSION_NAME} build=${BuildConfig.BUILD_NUMBER} device=${BuildConfig.DEVICE_LABEL}"
        )
    }
}
