package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

/** Optional live OBD snapshot sent with streaming analyze; server still loads full session + readings. */
@Serializable
data class StreamAnalysisRequest(
    val currentRpm: Double? = null,
    val currentSpeed: Double? = null,
    val currentCoolantTemp: Double? = null,
    val currentVoltage: Double? = null,
    val currentDtcCodes: List<String> = emptyList(),
)

@Serializable
data class StreamToken(val token: String)
