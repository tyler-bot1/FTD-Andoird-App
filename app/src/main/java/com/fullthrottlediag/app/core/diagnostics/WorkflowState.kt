package com.fullthrottlediag.app.core.diagnostics

/**
 * 12-state workflow that mirrors real technician behavior from adapter connect through session close.
 * [DiagnosticWorkflowManager] drives transitions; the UI observes [WorkflowState] to render
 * the appropriate screen content.
 */
sealed class WorkflowState {
    data object Idle : WorkflowState()

    data class AdapterDetected(
        val adapterName: String,
        val adapterAddress: String,
    ) : WorkflowState()

    data class VehiclePowerDetected(
        val adapterAddress: String,
        val protocol: String?,
        val phase: ConnectingPhase = ConnectingPhase.HANDSHAKING,
    ) : WorkflowState()

    data class VehicleIdentified(
        val vin: String?,
        val make: String,
        val model: String,
        val year: Int,
        val adapterAddress: String,
    ) : WorkflowState()

    data class ManualVehicleSelection(
        val adapterAddress: String,
    ) : WorkflowState()

    data class SessionCreated(
        val sid: Int,
        val vin: String?,
    ) : WorkflowState()

    data class InitialScanRunning(
        val sid: Int,
        val progress: ScanProgress = ScanProgress(),
    ) : WorkflowState()

    data class LiveDataActive(
        val sid: Int,
        val readingCount: Int = 0,
    ) : WorkflowState()

    data class AiAnalysisRunning(
        val sid: Int,
        val readingCount: Int = 0,
    ) : WorkflowState()

    data class LeroyActive(
        val sid: Int,
        val readingCount: Int = 0,
    ) : WorkflowState()

    data class Paused(
        val sid: Int,
        val reason: PauseReason,
        val pausedAtMs: Long = System.currentTimeMillis(),
    ) : WorkflowState()

    data class Reconnecting(
        val sid: Int,
        val attemptCount: Int = 0,
    ) : WorkflowState()

    data class SessionReview(
        val sid: Int,
    ) : WorkflowState()

    data class SessionClosed(
        val sid: Int,
    ) : WorkflowState()

    data class ConnectionError(
        val message: String,
        val recoverable: Boolean = true,
    ) : WorkflowState()
}

val WorkflowState.sessionId: Int?
    get() = when (this) {
        is WorkflowState.SessionCreated -> sid
        is WorkflowState.InitialScanRunning -> sid
        is WorkflowState.LiveDataActive -> sid
        is WorkflowState.AiAnalysisRunning -> sid
        is WorkflowState.LeroyActive -> sid
        is WorkflowState.Paused -> sid
        is WorkflowState.Reconnecting -> sid
        is WorkflowState.SessionReview -> sid
        is WorkflowState.SessionClosed -> sid
        else -> null
    }

enum class PauseReason { BT_LOST, IGNITION_OFF, APP_BACKGROUNDED, ECU_TIMEOUT }

enum class ConnectingPhase {
    HANDSHAKING,
    READING_VIN,
    DECODING_VIN,
}

data class ScanProgress(
    val dtcsRead: Boolean = false,
    val readinessRead: Boolean = false,
    val freezeFrameRead: Boolean = false,
    val baselineVoltageRead: Boolean = false,
    val pidScanRead: Boolean = false,
)

data class BaselineScanSnapshot(
    val dtcStored: List<String> = emptyList(),
    val dtcPending: List<String> = emptyList(),
    val dtcPermanent: List<String> = emptyList(),
    val readinessMonitors: Map<String, Boolean> = emptyMap(),
    val freezeFrame: Map<String, String> = emptyMap(),
    val supportedPids: List<String> = emptyList(),
    val baselineVoltage: Double? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)
