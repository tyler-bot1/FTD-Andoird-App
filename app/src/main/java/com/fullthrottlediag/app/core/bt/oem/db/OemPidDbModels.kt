package com.fullthrottlediag.app.core.bt.oem.db

import kotlinx.serialization.Serializable

@Serializable
data class OemPidDb(
    val version: String,
    val source: String,
    val vehicles: List<OemVehicleDef>,
)

@Serializable
data class OemVehicleDef(
    val make: String,
    val model: String,
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val obdbRepo: String? = null,
    val obdbCommit: String? = null,
    val commands: List<OemCommandDef>,
)

@Serializable
data class OemCommandDef(
    val service: String = "22",
    val did: String,
    val header: String = "7E0",
    val responseId: String = "7E8",
    val freqHz: Double = 1.0,
    val flowControl: Boolean = false,
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val signals: List<OemSignalDef>,
)

@Serializable
data class OemSignalDef(
    val oemKey: String,
    val label: String,
    val unit: String = "",
    val path: String = "",
    val suggestedMetric: String = "",
    val bitIndex: Int = 0,
    val bitLength: Int = 8,
    val signed: Boolean = false,
    val littleEndian: Boolean = false,
    val multiplier: Double = 1.0,
    val divisor: Double = 1.0,
    val offset: Double = 0.0,
    val min: Double? = null,
    val max: Double? = null,
)
