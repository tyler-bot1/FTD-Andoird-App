package com.fullthrottlediag.app.core.sync

import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.api.RegisterDeviceRequest
import com.fullthrottlediag.app.core.device.DeviceInfoProvider
import com.fullthrottlediag.app.core.device.DeviceTelemetryPayload
import android.os.Build
import com.fullthrottlediag.app.core.repository.AuthRepository
import com.fullthrottlediag.app.debug.DebugAgentLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Registers this tablet after auth and sends periodic telemetry so ops can see devices in admin
 * ([`POST /auth/register-device`], [`POST /telemetry/device`]).
 */
@Singleton
class ClientSyncCoordinator @Inject constructor(
    private val api: FtdApiService,
    private val deviceInfo: DeviceInfoProvider,
    private val authRepository: AuthRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var telemetryJob: Job? = null

    fun onAuthenticated() {
        telemetryJob?.cancel()
        scope.launch {
            registerDevice()
            sendTelemetry()
        }
        telemetryJob = scope.launch {
            while (isActive) {
                delay(TELEMETRY_INTERVAL_MS)
                sendTelemetry()
            }
        }
    }

    fun onLoggedOut() {
        telemetryJob?.cancel()
        telemetryJob = null
    }

    private suspend fun registerDevice() {
        try {
            val res = api.registerDevice(
                RegisterDeviceRequest(
                    deviceFingerprint = deviceInfo.deviceFingerprint(),
                    deviceName = deviceInfo.deviceDisplayName(),
                    platform = "android",
                    model = Build.MODEL,
                    appVersion = deviceInfo.appVersion(),
                ),
            )
            // #region agent log
            DebugAgentLog.emit(
                "H1",
                "ClientSyncCoordinator.kt:registerDevice",
                "register_device_response",
                mapOf("code" to res.code(), "ok" to res.isSuccessful),
            )
            // #endregion
            when (res.code()) {
                403 -> authRepository.logout()
                else -> { /* 401 handled globally if needed */ }
            }
        } catch (e: Exception) {
            // #region agent log
            DebugAgentLog.emit(
                "H1",
                "ClientSyncCoordinator.kt:registerDevice",
                "register_device_exception",
                mapOf("type" to e.javaClass.simpleName, "msg" to (e.message?.take(80) ?: "")),
            )
            // #endregion
        }
    }

    private suspend fun sendTelemetry() {
        if (!authRepository.isLoggedIn) return
        try {
            val body: DeviceTelemetryPayload = deviceInfo.collectTelemetryPayload()
            val tr = api.postDeviceTelemetry(body)
            // #region agent log
            DebugAgentLog.emit(
                "H4",
                "ClientSyncCoordinator.kt:sendTelemetry",
                "telemetry_response",
                mapOf("code" to tr.code(), "ok" to tr.isSuccessful),
            )
            // #endregion
        } catch (e: Exception) {
            // #region agent log
            DebugAgentLog.emit(
                "H4",
                "ClientSyncCoordinator.kt:sendTelemetry",
                "telemetry_exception",
                mapOf("type" to e.javaClass.simpleName, "msg" to (e.message?.take(80) ?: "")),
            )
            // #endregion
        }
    }

    companion object {
        private const val TELEMETRY_INTERVAL_MS = 5L * 60L * 1000L
    }
}
