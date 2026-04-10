package com.fullthrottlediag.app.core.bt.discovery

/**
 * Discovered or bonded OBD adapter candidate.
 * [transportKind] is the preferred path; [supportsBle] / [supportsClassic] reflect scan hints.
 */
data class DiscoveredObdDevice(
    val address: String,
    val name: String?,
    val rssi: Int?,
    val transportKind: TransportKind,
    val supportsClassic: Boolean,
    val supportsBle: Boolean,
    val bonded: Boolean,
)

enum class TransportKind {
    /** Prefer Classic RFCOMM (SPP) first. */
    CLASSIC,

    /** BLE GATT (e.g. Nordic UART / ELM327-over-BLE). */
    BLE,

    /** Try Classic, then BLE UART. */
    AUTO,
}
