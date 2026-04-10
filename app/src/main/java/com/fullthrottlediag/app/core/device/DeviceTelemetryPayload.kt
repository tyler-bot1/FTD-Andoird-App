package com.fullthrottlediag.app.core.device

import kotlinx.serialization.Serializable

/** Body for POST /api/telemetry/device — maps to existing DB columns (browser fields nullable on native). */
@Serializable
data class DeviceTelemetryPayload(
    val userAgent: String? = null,
    val platform: String? = null,
    val screenWidth: Int? = null,
    val screenHeight: Int? = null,
    val devicePixelRatio: Float? = null,
    val touchPoints: Int? = null,
    val deviceMemoryGb: Float? = null,
    val cpuCores: Int? = null,
    val batteryLevel: Float? = null,
    val batteryCharging: Boolean? = null,
    val jsHeapUsedMb: Float? = null,
    val jsHeapTotalMb: Float? = null,
    val connectionType: String? = null,
    val connectionDownlinkMbps: Float? = null,
)
