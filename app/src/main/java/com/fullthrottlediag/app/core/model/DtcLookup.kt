package com.fullthrottlediag.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class DtcLookupResult(
    val code: String,
    val description: String? = null,
    val possibleCauses: List<String> = emptyList(),
    val severity: String? = null,    // "low" | "medium" | "high"
    val system: String? = null,       // "powertrain" | "body" | "chassis" | "network"
    val aiAnalysis: String? = null,
    val usage: LlmTokenUsage? = null,
)
