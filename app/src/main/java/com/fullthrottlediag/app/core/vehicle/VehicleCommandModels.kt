package com.fullthrottlediag.app.core.vehicle

/**
 * Result of a queued raw transport command (ELM lines, future ISO-TP / UDS sequences).
 * No OEM-specific payloads — callers supply [VehicleRawCommand.lines] and validation.
 */
data class VehicleCommandResult(
    val success: Boolean,
    val responses: List<String>,
    val error: String?,
    val durationMs: Long,
)

/**
 * One logical command: ordered ELM/ASCII lines, per-line timeout, and aggregate validation.
 */
data class VehicleRawCommand(
    val id: String = java.util.UUID.randomUUID().toString(),
    val lines: List<String>,
    val timeoutMsPerLine: Long = 2000L,
    val validate: (List<String>) -> Boolean = { true },
)
