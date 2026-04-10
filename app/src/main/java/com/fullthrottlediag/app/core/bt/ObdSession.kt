package com.fullthrottlediag.app.core.bt

import android.util.Log
import com.fullthrottlediag.app.core.bt.transport.ObdTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * ELM327 session: init sequence, PID rotation (one PID per tick), DTC on a slow cadence.
 */
class ObdSession(
    private val transport: ObdTransport,
    private val scope: CoroutineScope,
    /** Shared with [com.fullthrottlediag.app.core.bt.ObdConnectionManager] for raw ELM/UDS lines. */
    private val transportIoMutex: Mutex,
    private val onFrame: suspend (ObdFrame) -> Unit,
    private val onIoFailure: () -> Unit,
) {

    companion object {
        private const val TAG = "FtdObdSession"
        private const val TICK_MS = 200L
        private const val DTC_INTERVAL_MS = 8000L
        private const val CMD_TIMEOUT_MS = 2000L
    }

    private var pollJob: Job? = null
    private var pidIndex = 0
    private var lastDtcMs = 0L

    private data class Accum(
        var rpm: Double? = null,
        var speed: Double? = null,
        var coolantTemp: Double? = null,
        var intakeTemp: Double? = null,
        var throttlePos: Double? = null,
        var mafRate: Double? = null,
        var o2Voltage: Double? = null,
        var fuelTrim: Double? = null,
        var engineLoad: Double? = null,
        var fuelPressure: Double? = null,
        var voltage: Double? = null,
        var dtcCodes: List<String> = emptyList(),
    )

    fun start() {
        pollJob?.cancel()
        pollJob = scope.launch(Dispatchers.IO) {
            if (!initElm()) {
                onIoFailure()
                return@launch
            }
            val acc = Accum()
            lastDtcMs = System.currentTimeMillis()
            while (isActive && transport.isActive) {
                val now = System.currentTimeMillis()
                val pids = ObdProtocol.POLL_PIDS
                val pid = pids[pidIndex % pids.size]
                pidIndex++

                val raw = transportIoMutex.withLock {
                    try {
                        transport.sendLine(pid, CMD_TIMEOUT_MS)
                    } catch (e: Exception) {
                        Log.e(TAG, "sendLine $pid: ${e.message}")
                        null
                    }
                }
                if (raw == null && !transport.isActive) {
                    onIoFailure()
                    break
                }
                mergePid(pid, raw, acc)

                if (now - lastDtcMs >= DTC_INTERVAL_MS) {
                    lastDtcMs = now
                    val dtcRaw = transportIoMutex.withLock {
                        try {
                            transport.sendLine(ObdProtocol.DTC_REQUEST, CMD_TIMEOUT_MS)
                        } catch (e: Exception) {
                            null
                        }
                    }
                    acc.dtcCodes = dtcRaw?.let { ObdProtocol.parseDtcs(it) } ?: acc.dtcCodes
                }

                onFrame(
                    ObdFrame(
                        rpm = acc.rpm,
                        speed = acc.speed,
                        coolantTemp = acc.coolantTemp,
                        intakeTemp = acc.intakeTemp,
                        throttlePos = acc.throttlePos,
                        mafRate = acc.mafRate,
                        o2Voltage = acc.o2Voltage,
                        fuelTrim = acc.fuelTrim,
                        engineLoad = acc.engineLoad,
                        fuelPressure = acc.fuelPressure,
                        voltage = acc.voltage,
                        dtcCodes = acc.dtcCodes,
                    ),
                )
                delay(TICK_MS)
            }
        }
    }

    private suspend fun initElm(): Boolean {
        for (cmd in ObdProtocol.INIT_COMMANDS) {
            val r = transportIoMutex.withLock {
                try {
                    transport.sendLine(cmd, CMD_TIMEOUT_MS)
                } catch (_: Exception) {
                    null
                }
            }
            if (r == null && !transport.isActive) return false
            delay(120)
        }
        return transport.isActive
    }

    private fun mergePid(pid: String, raw: String?, acc: Accum) {
        if (raw.isNullOrBlank()) return
        when (pid) {
            "010C" -> ObdProtocol.parseRpm(raw)?.let { acc.rpm = it }
            "010D" -> ObdProtocol.parseSpeed(raw)?.let { acc.speed = it }
            "0105" -> ObdProtocol.parseCoolantTemp(raw)?.let { acc.coolantTemp = it }
            "010F" -> ObdProtocol.parseIntakeTemp(raw)?.let { acc.intakeTemp = it }
            "0111" -> ObdProtocol.parseThrottlePos(raw)?.let { acc.throttlePos = it }
            "0110" -> ObdProtocol.parseMafRate(raw)?.let { acc.mafRate = it }
            "0114" -> ObdProtocol.parseO2Voltage(raw)?.let { acc.o2Voltage = it }
            "0106" -> ObdProtocol.parseFuelTrim(raw)?.let { acc.fuelTrim = it }
            "0104" -> ObdProtocol.parseEngineLoad(raw)?.let { acc.engineLoad = it }
            "010B" -> ObdProtocol.parseFuelPressure(raw)?.let { acc.fuelPressure = it }
            "0142" -> ObdProtocol.parseVoltage(raw)?.let { acc.voltage = it }
        }
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
    }
}
