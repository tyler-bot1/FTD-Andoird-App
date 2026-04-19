package com.fullthrottlediag.app.core.bt

import com.fullthrottlediag.app.core.model.ProcedureMockResponse
import com.fullthrottlediag.app.core.uds.UdsRequest
import com.fullthrottlediag.app.core.uds.UdsResponse
import kotlinx.coroutines.delay
import timber.log.Timber

/**
 * Mock UDS responder used when [MockObdConfig.enabled] is true.
 *
 * The procedure engine calls [arm] before each run with the procedure's
 * `mockResponses` list. Each entry maps a request hex prefix to a canned
 * response hex. If no entry matches, [respond] returns a "positive empty"
 * response so the engine can move past steps that don't have explicit mocks.
 *
 * Thread-safety: the engine runs one procedure at a time, so a process-wide
 * `armed` map is fine. Each [arm] call replaces the previous arming.
 */
object MockUdsResponder {
    private const val TAG = "ObdBt.MockUds"

    @Volatile
    private var armed: List<ProcedureMockResponse> = emptyList()

    /**
     * Set the active mock-response table for the next procedure run.
     * Call once at the start of [Stn1170Adapter] usage; clear with [disarm].
     */
    fun arm(responses: List<ProcedureMockResponse>) {
        armed = responses
        Timber.tag(TAG).i("Mock UDS responder armed with ${responses.size} entries")
    }

    fun disarm() {
        armed = emptyList()
    }

    suspend fun respond(req: UdsRequest): UdsResponse {
        val wireHex = req.toWireHex()
        val match = armed.firstOrNull { wireHex.startsWith(it.matchRequestHex.uppercase()) }
        if (match == null) {
            Timber.tag(TAG).w("Mock UDS: no mock for $wireHex — returning synthetic positive")
            // Synthetic positive: 0x40 + serviceId echo. Lets unscripted steps pass.
            val payload = byteArrayOf((req.serviceId + 0x40).toByte())
            return UdsResponse.Positive(req.serviceId + 0x40, ByteArray(0), "%02X".format(payload[0].toInt() and 0xFF))
        }
        match.delayMs?.let { delay(it.coerceIn(0L, 5000L)) }
        Timber.tag(TAG).i("Mock UDS: $wireHex → ${match.responseHex}")
        return UdsResponse.parse(match.responseHex, req.serviceId)
    }
}
