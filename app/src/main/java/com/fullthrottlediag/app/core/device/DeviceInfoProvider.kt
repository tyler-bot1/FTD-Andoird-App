package com.fullthrottlediag.app.core.device

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import com.fullthrottlediag.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class DeviceInfoProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Stable per-install id for register-device upsert (matches server unique constraint). */
    fun deviceFingerprint(): String {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?: "unknown"
        return "ftd-android-${BuildConfig.APPLICATION_ID}-$androidId"
    }

    fun deviceDisplayName(): String = listOf(Build.MANUFACTURER, Build.MODEL)
        .filter { it.isNotBlank() }
        .joinToString(" ")

    fun appVersion(): String = BuildConfig.VERSION_NAME

    fun collectTelemetryPayload(): DeviceTelemetryPayload {
        val dm = context.resources.displayMetrics
        val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batLevel = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.let { it / 100f }
        val charging = battery?.isCharging

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val active = cm?.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        val connType = when {
            caps == null -> null
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }

        val actMgr = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val memMb = actMgr?.let {
            val i = android.app.ActivityManager.MemoryInfo()
            it.getMemoryInfo(i)
            i.totalMem / 1048576.0
        }

        val ua = "FTD-Android/${BuildConfig.VERSION_NAME} (${Build.MANUFACTURER} ${Build.MODEL}; SDK ${Build.VERSION.SDK_INT})"

        return DeviceTelemetryPayload(
            userAgent = ua,
            platform = "Android ${Build.VERSION.RELEASE}",
            screenWidth = pxToDp(dm.widthPixels, dm.density),
            screenHeight = pxToDp(dm.heightPixels, dm.density),
            devicePixelRatio = dm.density,
            touchPoints = 5,
            deviceMemoryGb = memMb?.let { (it / 1024.0).toFloat() },
            cpuCores = Runtime.getRuntime().availableProcessors(),
            batteryLevel = batLevel,
            batteryCharging = charging,
            jsHeapUsedMb = null,
            jsHeapTotalMb = null,
            connectionType = connType,
            connectionDownlinkMbps = null,
        )
    }

    private fun pxToDp(px: Int, density: Float): Int =
        (px / density).roundToInt()
}
