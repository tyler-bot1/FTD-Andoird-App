package com.fullthrottlediag.app.core.bt

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.CoroutineScope
import timber.log.Timber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages the Bluetooth SPP connection to an ELM327 OBD-II adapter.
 * Emits [ObdFrame] objects via [frameFlow] as PIDs are polled.
 */
@Singleton
class ObdBluetoothService @Inject constructor() {

    companion object {
        private const val TAG        = "ObdBt"
        private val SPP_UUID         = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val POLL_DELAY = 250L   // ms between poll cycles
        private const val CMD_TIMEOUT = 2000L // ms — Mode 01 PIDs
        private const val DTC_TIMEOUT_MS = 6000L
        /** Match web: frequent DTC reads early, then every 8th cycle to limit bus load */
        private const val DTC_POLL_INITIAL_CYCLES = 3
        private const val DTC_POLL_INTERVAL = 8
    }

    enum class BtState { Disconnected, Connecting, Connected, Error }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(BtState.Disconnected)
    val state: StateFlow<BtState> = _state.asStateFlow()

    private val _frameFlow = MutableSharedFlow<ObdFrame>(replay = 1, extraBufferCapacity = 10)
    val frameFlow: SharedFlow<ObdFrame> = _frameFlow.asSharedFlow()

    private var socket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var pollJob: Job? = null

    private var pollCycleCount = 0
    private var lastStoredDtcs = emptyList<String>()
    private var lastPendingDtcs = emptyList<String>()
    private var lastPermanentDtcs = emptyList<String>()

    suspend fun connect(deviceAddress: String) = withContext(Dispatchers.IO) {
        if (_state.value == BtState.Connected || _state.value == BtState.Connecting) return@withContext
        _state.value = BtState.Connecting
        try {
            val adapter = BluetoothAdapter.getDefaultAdapter()
                ?: run { _state.value = BtState.Error; return@withContext }

            // Use the provided address or the first bonded OBD device
            val address = deviceAddress.ifBlank {
                adapter.bondedDevices.firstOrNull {
                    it.name.contains("OBD", ignoreCase = true) ||
                    it.name.contains("ELM", ignoreCase = true) ||
                    it.name.contains("OBDII", ignoreCase = true)
                }?.address
            } ?: run { _state.value = BtState.Error; return@withContext }

            val device = adapter.getRemoteDevice(address)
            val s = device.createRfcommSocketToServiceRecord(SPP_UUID)
            adapter.cancelDiscovery()
            s.connect()
            socket       = s
            inputStream  = s.inputStream
            outputStream = s.outputStream
            _state.value = BtState.Connected
            Timber.tag(TAG).i("BT connected to $address")

            pollCycleCount = 0
            lastStoredDtcs = emptyList()
            lastPendingDtcs = emptyList()
            lastPermanentDtcs = emptyList()

            initElm327()
            startPolling()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "BT connection failed to $deviceAddress")
            _state.value = BtState.Error
            closeStreams()
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        pollJob?.cancel()
        closeStreams()
        _state.value = BtState.Disconnected
    }

    private fun initElm327() {
        ObdProtocol.INIT_COMMANDS.forEach { cmd ->
            try {
                sendCommand(cmd)
                Thread.sleep(200)
            } catch (_: Exception) {}
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (_state.value == BtState.Connected) {
                val frame = pollFrame()
                if (frame != null) _frameFlow.emit(frame)
                delay(POLL_DELAY)
            }
        }
    }

    private fun pollFrame(): ObdFrame? {
        return try {
            val rpm          = sendCommand("010C")?.let { ObdProtocol.parseRpm(it) }
            val speed        = sendCommand("010D")?.let { ObdProtocol.parseSpeed(it) }
            val coolantTemp  = sendCommand("0105")?.let { ObdProtocol.parseCoolantTemp(it) }
            val intakeTemp   = sendCommand("010F")?.let { ObdProtocol.parseIntakeTemp(it) }
            val throttlePos  = sendCommand("0111")?.let { ObdProtocol.parseThrottlePos(it) }
            val mafRate      = sendCommand("0110")?.let { ObdProtocol.parseMafRate(it) }
            val o2Voltage    = sendCommand("0114")?.let { ObdProtocol.parseO2Voltage(it) }
            val fuelTrim     = sendCommand("0106")?.let { ObdProtocol.parseFuelTrim(it) }
            val engineLoad   = sendCommand("0104")?.let { ObdProtocol.parseEngineLoad(it) }
            val fuelPressure = sendCommand("010B")?.let { ObdProtocol.parseFuelPressure(it) }
            val voltage      = sendCommand("0142")?.let { ObdProtocol.parseVoltage(it) }

            pollCycleCount++
            val readDtcs = pollCycleCount <= DTC_POLL_INITIAL_CYCLES || pollCycleCount % DTC_POLL_INTERVAL == 0
            val stored: List<String>
            val pending: List<String>
            val permanent: List<String>
            if (readDtcs) {
                stored = sendCommand(ObdProtocol.DTC_REQUEST, DTC_TIMEOUT_MS)
                    ?.let { ObdProtocol.parseDtcServiceResponse(it, "43") } ?: emptyList()
                pending = sendCommand(ObdProtocol.DTC_PENDING_REQUEST, DTC_TIMEOUT_MS)
                    ?.let { ObdProtocol.parseDtcServiceResponse(it, "47") } ?: emptyList()
                permanent = sendCommand(ObdProtocol.DTC_PERMANENT_REQUEST, DTC_TIMEOUT_MS)
                    ?.let { ObdProtocol.parseDtcServiceResponse(it, "4A") } ?: emptyList()
                lastStoredDtcs = stored
                lastPendingDtcs = pending
                lastPermanentDtcs = permanent
            } else {
                stored = lastStoredDtcs
                pending = lastPendingDtcs
                permanent = lastPermanentDtcs
            }

            ObdFrame(
                rpm = rpm, speed = speed, coolantTemp = coolantTemp, intakeTemp = intakeTemp,
                throttlePos = throttlePos, mafRate = mafRate, o2Voltage = o2Voltage,
                fuelTrim = fuelTrim, engineLoad = engineLoad, fuelPressure = fuelPressure,
                voltage = voltage,
                dtcCodes = stored,
                pendingDtcCodes = pending,
                permanentDtcCodes = permanent,
            )
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "OBD poll failed")
            if (e is IOException) {
                _state.value = BtState.Error
                closeStreams()
            }
            null
        }
    }

    private fun sendCommand(command: String, timeoutMs: Long = CMD_TIMEOUT): String? {
        return try {
            val out = outputStream ?: return null
            val inp = inputStream  ?: return null
            out.write("$command\r".toByteArray())
            out.flush()

            val buf = StringBuilder()
            val start = System.currentTimeMillis()
            while (System.currentTimeMillis() - start < timeoutMs) {
                if (inp.available() > 0) {
                    val b = inp.read()
                    if (b == '>'.code) break
                    buf.append(b.toChar())
                } else {
                    Thread.sleep(10)
                }
            }
            buf.toString().trim()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "sendCommand($command) failed")
            null
        }
    }

    private fun closeStreams() {
        try { inputStream?.close() }  catch (_: Exception) {}
        try { outputStream?.close() } catch (_: Exception) {}
        try { socket?.close() }       catch (_: Exception) {}
        inputStream  = null
        outputStream = null
        socket       = null
    }
}
