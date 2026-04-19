package com.fullthrottlediag.app.core.bt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages the Bluetooth SPP connection to an ELM327 OBD-II adapter.
 * Emits [ObdFrame] objects via [frameFlow] as PIDs are polled.
 */
@Singleton
class ObdBluetoothService @Inject constructor(
    @ApplicationContext private val appContext: Context,
) {

    companion object {
        private const val TAG        = "ObdBt"
        private val SPP_UUID         = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val POLL_DELAY       = 400L  // ms between full PID sweeps
        private const val INTER_PID_MS     = 60L   // pause between PID cmds — real bottleneck is ECU response time
        private const val CMD_TIMEOUT      = 3500L // ms per OBD/AT command read
        private const val CMD_TIMEOUT_ATZ  = 6000L // ATZ resets chip; first bytes can be slow
        private const val CONNECT_TIMEOUT_MS  = 6_000L
        private const val OPEN_SOCKET_TIMEOUT_MS = 25_000L
        private const val NO_DATA_SKIP_THRESHOLD = 2   // consecutive "NO DATA" before auto-skip
        private const val RECHECK_INTERVAL       = 30  // re-probe skipped PIDs every N sweeps
    }

    enum class BtState {
        Disconnected,
        Connecting,    // RFCOMM opening
        Handshaking,   // Socket up: ELM init + DTC read (no live frames yet)
        Connected,
        Error,
    }

    /**
     * Coarse adapter capability tier from the ATI / STI probe.
     *
     * Generic = vanilla ELM327 / unknown clone — standard OBD-II only.
     * Stn1110 = ScanTool STN1110 (OBDLink LX) — multi-bus + ST commands.
     * Stn1170 = ScanTool STN1170 (OBDLink MX+) — full UDS / IO control / MS-CAN / SW-CAN.
     * Stn2120 = ScanTool STN2120 (OBDLink CX/EX) — STN1170 + extras.
     * Mock    = injected by [MockObdConfig] for emulator / demo flows.
     */
    enum class AdapterModel { Generic, Stn1110, Stn1170, Stn2120, Mock }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(BtState.Disconnected)
    val state: StateFlow<BtState> = _state.asStateFlow()

    /** Set on connection failure; cleared on successful connect / disconnect. */
    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _frameFlow = MutableSharedFlow<ObdFrame>(replay = 1, extraBufferCapacity = 10)
    val frameFlow: SharedFlow<ObdFrame> = _frameFlow.asSharedFlow()

    private val _dtcResult = MutableStateFlow(DtcReadResult())
    val dtcResult: StateFlow<DtcReadResult> = _dtcResult.asStateFlow()

    /** Address of the currently connected adapter (set on successful connect). */
    private val _connectedAdapterAddress = MutableStateFlow<String?>(null)
    val connectedAdapterAddress: StateFlow<String?> = _connectedAdapterAddress.asStateFlow()

    /** Name of the currently connected adapter. */
    private val _connectedAdapterName = MutableStateFlow<String?>(null)
    val connectedAdapterName: StateFlow<String?> = _connectedAdapterName.asStateFlow()

    /**
     * Detected adapter model from the ATI / STI capability probe. Set on every
     * successful connect (real or mock). Used by the procedure engine to gate
     * UDS execution against capability tier — only STN1170+ exposes the full
     * raw-frame and multi-bus surface required for OBDLink MX+ procedures.
     */
    private val _adapterModel = MutableStateFlow(AdapterModel.Generic)
    val adapterModel: StateFlow<AdapterModel> = _adapterModel.asStateFlow()

    private var socket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var pollJob: Job? = null

    /** Tracks consecutive "NO DATA" responses per PID for auto-skip logic. */
    private val noDataCounts = mutableMapOf<String, Int>()
    private var sweepCount = 0

    /** Serializes all ELM327 command sequences so concurrent callers (poll loop,
     *  VIN read, readiness read) never interleave on the serial stream. */
    private val adapterLock = ReentrantLock()

    private val transportFailLock = Any()

    private fun handleTransportFailure(e: Exception, where: String) {
        synchronized(transportFailLock) {
            if (_state.value != BtState.Connected) return
            Timber.tag(TAG).e(e, "BT transport failed at $where")
            pollJob?.cancel()
            closeStreams()
            _state.value = BtState.Error
            userVisibleError(
                "The adapter closed the Bluetooth link (common if PID requests are too fast). " +
                    "Tap Disconnect, wait a few seconds, then Connect again with the engine running.",
                e,
            )
        }
    }

    private fun pauseBetweenPids() {
        try {
            Thread.sleep(INTER_PID_MS)
        } catch (_: InterruptedException) {
        }
    }

    /**
     * Sets UI error text and emits the same line to Timber → [com.fullthrottlediag.app.core.telemetry.FtdTimberTree]
     * → Alloy/Loki so support and agents can query Grafana without a device screenshot.
     */
    private fun userVisibleError(message: String, throwable: Throwable? = null) {
        _lastError.value = message
        if (throwable != null) Timber.tag(TAG).e(throwable, message)
        else Timber.tag(TAG).e(message)
    }

    suspend fun connect(deviceAddress: String) = withContext(Dispatchers.IO) {
        if (_state.value == BtState.Connected ||
            _state.value == BtState.Connecting ||
            _state.value == BtState.Handshaking
        ) {
            return@withContext
        }
        _state.value = BtState.Connecting
        _lastError.value = null
        connectStartMs = System.currentTimeMillis()

        // ── MOCK MODE ─────────────────────────────────────────────────────────
        if (MockObdConfig.enabled) {
            Timber.tag(TAG).i("MOCK OBD MODE — skipping Bluetooth, emitting simulated frames")
            MockObdFrameSource.reset()
            delay(600) // brief pause so UI shows "Connecting…" state
            _state.value = BtState.Handshaking
            _connectedAdapterAddress.value = "MOCK"
            _connectedAdapterName.value = "Mock OBD Adapter"
            _adapterModel.value = AdapterModel.Mock
            delay(400)
            _dtcResult.value = DtcReadResult()
            // Emit the initial frame BEFORE setting Connected so the replay cache
            // is populated by the time Compose observes btState == Connected.
            // This prevents a single-frame window where btState=Connected but
            // liveFrame==null, which shows the "Starting live updates…" spinner.
            _frameFlow.emit(ObdFrame(dtcCodes = emptyList()))
            _state.value = BtState.Connected
            startMockPolling()
            return@withContext
        }
        // ─────────────────────────────────────────────────────────────────────

        val addrSuffix = deviceAddress.takeLast(5)
        Timber.tag(TAG).i("connect requested addr=***$addrSuffix")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBluetoothRuntimePermissions()) {
                userVisibleError(
                    "This screen needs both Bluetooth connect and scan. Tap Connect and allow all Nearby devices prompts.",
                )
                _state.value = BtState.Error
                return@withContext
            }

            val adapter = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            if (adapter == null) {
                userVisibleError("Bluetooth is not available on this device.")
                _state.value = BtState.Error
                return@withContext
            }
            if (!adapter.isEnabled) {
                userVisibleError("Bluetooth is off. Turn it on in Settings, then try again.")
                _state.value = BtState.Error
                return@withContext
            }

            val (address, pickMessage) = pickBondedAdapterAddress(adapter, deviceAddress.trim())
            if (address == null) {
                userVisibleError(pickMessage ?: "No suitable paired adapter found.")
                _state.value = BtState.Error
                return@withContext
            }

            val device = try {
                adapter.getRemoteDevice(address)
            } catch (e: Exception) {
                userVisibleError("Invalid Bluetooth address.", e)
                _state.value = BtState.Error
                return@withContext
            }

            val s = openConnectedSocket(adapter, device)
            if (s == null) {
                userVisibleError(
                    "Could not open a serial link to the adapter. On Samsung phones, try unpair/repair the dongle or use an ELM327 SPP adapter.",
                )
                _state.value = BtState.Error
                closeStreams()
                return@withContext
            }

            socket       = s
            inputStream  = s.inputStream
            outputStream = s.outputStream
            _state.value = BtState.Handshaking
            _connectedAdapterAddress.value = address
            _connectedAdapterName.value = device.name
            Timber.tag(TAG).i("BT link up, handshaking ELM — $address (${device.name ?: "unknown name"})")

            val handshakeStart = System.currentTimeMillis()
            initElm327()
            probeAdapterCapability()
            val initDone = System.currentTimeMillis()
            fetchDtcs()
            val dtcDone = System.currentTimeMillis()

            // Emit the initial frame BEFORE setting Connected so the replay cache
            // is populated by the time Compose observes btState == Connected.
            _frameFlow.emit(ObdFrame(dtcCodes = _dtcResult.value.all))
            _state.value = BtState.Connected
            Timber.tag(TAG).i("handshake done — init=${initDone - handshakeStart}ms dtc=${dtcDone - initDone}ms total=${dtcDone - handshakeStart}ms, starting poll")
            startPolling()
        } catch (e: SecurityException) {
            val sys = e.message?.trim().orEmpty()
            val full = buildString {
                if (sys.isNotEmpty()) append(sys)
                else append("Bluetooth access was blocked by the system.")
                append(" Open Settings → Apps → Full Throttle")
                append(" — if you installed the debug APK, open the app whose name ends with (debug) and allow Nearby devices there.")
            }
            userVisibleError(full, e)
            _state.value = BtState.Error
            closeStreams()
        } catch (e: Exception) {
            val userMsg = e.message?.takeIf { it.isNotBlank() }
                ?: "Connection failed. Check pairing and that the adapter is in range."
            userVisibleError(userMsg, e)
            _state.value = BtState.Error
            closeStreams()
        }
    }

    /**
     * Read VIN from the vehicle ECU via Mode 09 PID 02.
     * Must be called after ELM init (state >= Handshaking). Returns null if unsupported.
     */
    fun readVin(): String? {
        if (MockObdConfig.enabled) return "1HGBH41JXMN109186" // realistic mock VIN
        adapterLock.lock()
        try {
            return try {
                val raw = sendCommand(ObdProtocol.VIN_REQUEST, timeoutMs = 5000, abortLinkOnIo = false) ?: return null
                Timber.tag(TAG).d("VIN raw: '$raw'")
                val vin = ObdProtocol.parseVin(raw)
                if (vin != null) Timber.tag(TAG).i("VIN decoded from OBD: $vin")
                else Timber.tag(TAG).i("VIN read returned no valid 17-char VIN")
                vin
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "VIN read failed")
                null
            }
        } finally {
            adapterLock.unlock()
        }
    }

    /**
     * Read readiness monitors from Mode 01 PID 01.
     * Returns a map of monitor name -> complete/incomplete.
     */
    fun readReadiness(): Map<String, Boolean> {
        if (MockObdConfig.enabled) return mapOf(
            "Misfire" to true, "Fuel System" to true, "Components" to true,
            "Catalyst" to true, "Evap System" to false, "Oxygen Sensor" to true,
            "O2 Sensor Heater" to true, "EGR System" to false,
        )
        adapterLock.lock()
        try {
            return try {
                val raw = sendCommand(ObdProtocol.READINESS_REQUEST, abortLinkOnIo = false) ?: return emptyMap()
                Timber.tag(TAG).d("Readiness raw: '$raw'")
                ObdProtocol.parseReadiness(raw)
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Readiness read failed")
                emptyMap()
            }
        } finally {
            adapterLock.unlock()
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        Timber.tag(TAG).i("disconnect requested (was ${_state.value})")
        pollJob?.cancel()
        closeStreams()
        _state.value = BtState.Disconnected
        _lastError.value = null
        _dtcResult.value = DtcReadResult()
        _connectedAdapterAddress.value = null
        _connectedAdapterName.value = null
        _adapterModel.value = AdapterModel.Generic
        noDataCounts.clear()
        sweepCount = 0
        if (MockObdConfig.enabled) MockObdFrameSource.reset()
    }

    private fun hasBluetoothRuntimePermissions(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val connect = ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        val scan = ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED
        return connect && scan
    }

    /**
     * Explicit [preferredAddress] from UI wins. Otherwise prefer bonded devices whose name
     * looks like an OBD dongle. If exactly one device is paired, use it (typical shop setup).
     * If several are paired and none match, ask the user to reduce pairings or rename the dongle.
     */
    @SuppressLint("MissingPermission")
    private fun pickBondedAdapterAddress(adapter: BluetoothAdapter, preferredAddress: String): Pair<String?, String?> {
        if (preferredAddress.isNotBlank()) return preferredAddress to null

        val bonded = adapter.bondedDevices
        // Always log the bonded set (with masked addresses) so support can see what
        // the user has paired without needing a screenshot.
        val pairedSummary = bonded.joinToString(", ") { d ->
            "'${d.name.orEmpty()}'/***${d.address.takeLast(5)}"
        }.ifEmpty { "<none>" }
        Timber.tag(TAG).i("pickBondedAdapter — paired devices: $pairedSummary")

        if (bonded.isEmpty()) {
            return null to "No paired Bluetooth devices. Open Android Settings \u2192 Connections \u2192 Bluetooth, " +
                "scan, tap your OBD adapter (e.g. \"OBDLink MX+\"), and pair (PIN is usually 1234 or 0000). " +
                "Make sure the adapter is plugged in and the vehicle key is in the ON position."
        }

        // Explicit covers OBDLink MX+/MX2/LX, STN-based clones, and the usual ELM327/Vgate family.
        val nameHints = listOf(
            "OBDLINK", "OBD LINK", "MX+", "MX2", "MXP", "LX", "STN", "STN1", "STN2",
            "OBD", "ELM", "VGATE", "VLINK", "ICAR", "OBDII", "OBD2", "VEEPEAK", "CARISTA",
            "SCAN", "327", "BAFX", "AUTOPHIX", "KONNWEI", "FOXWELL", "ANCEL",
            "LINK", "CH340", "HC-05", "HC-06",
        )
        val byName = bonded.firstOrNull { d ->
            val n = d.name.orEmpty()
            nameHints.any { hint -> n.contains(hint, ignoreCase = true) }
        }
        if (byName != null) {
            Timber.tag(TAG).i("pickBondedAdapter — matched '${byName.name}' by name hint")
            return byName.address to null
        }

        return when (bonded.size) {
            1 -> {
                Timber.tag(TAG).i("pickBondedAdapter — only one paired device, using '${bonded.first().name}' by elimination")
                bonded.first().address to null
            }
            else -> null to
                "Found ${bonded.size} paired Bluetooth devices but none look like an OBD adapter. " +
                "Unpair anything that isn't your OBD-II dongle, or in Bluetooth settings rename your " +
                "dongle so its name contains \"OBD\" (e.g. \"OBDLink MX+\"). Currently paired: $pairedSummary"
        }
    }

    /**
     * Try every socket strategy in priority order, then retry once after a 1 s pause.
     * Priority: secure SPP → insecure SPP → reflected channel 1 → reflected channels 2–4.
     * Many cheap ELM327 clones bind on channel 2 or 3 and reject the standard SPP UUID entirely.
     * cancelDiscovery() is done once up-front; calling it inside the connect loop can
     * interfere with the RFCOMM channel negotiation on some Samsung BT stacks.
     *
     * Each candidate gets at most [CONNECT_TIMEOUT_MS] before its socket is closed and the
     * next candidate is tried. An overall [OPEN_SOCKET_TIMEOUT_MS] deadline caps the total
     * time so a stuck RFCOMM never causes an infinite "Opening Bluetooth link…" spin.
     */
    @SuppressLint("MissingPermission")
    private fun openConnectedSocket(adapter: BluetoothAdapter, device: BluetoothDevice): BluetoothSocket? {
        adapter.cancelDiscovery()
        val deadline = System.currentTimeMillis() + OPEN_SOCKET_TIMEOUT_MS
        repeat(2) { attempt ->
            if (attempt == 1) {
                if (System.currentTimeMillis() >= deadline) return null
                Timber.tag(TAG).i("first pass failed, retrying after 1 s pause (addr=***${device.address.takeLast(5)})")
                Thread.sleep(1000)
            }
            val candidates = buildSocketCandidates(device)
            for (s in candidates) {
                if (System.currentTimeMillis() >= deadline) {
                    Timber.tag(TAG).w("openConnectedSocket: overall deadline reached, aborting")
                    try { s.close() } catch (_: Exception) {}
                    return null
                }
                val remainingMs = (deadline - System.currentTimeMillis()).coerceAtLeast(1_000L)
                val perSocketMs = minOf(CONNECT_TIMEOUT_MS, remainingMs)
                var connected = false
                val connectThread = Thread {
                    try { s.connect(); connected = true } catch (_: IOException) {}
                }
                connectThread.start()
                connectThread.join(perSocketMs)
                if (connected) {
                    Timber.tag(TAG).i("socket connected via ${s.javaClass.simpleName} on attempt ${attempt + 1}")
                    return s
                }
                Timber.tag(TAG).w("socket attempt ${attempt + 1} timed-out/failed (${s.javaClass.simpleName})")
                try { s.close() } catch (_: Exception) {}
            }
        }
        return null
    }

    private fun buildSocketCandidates(device: BluetoothDevice): List<BluetoothSocket> = buildList {
        runCatching { device.createRfcommSocketToServiceRecord(SPP_UUID) }
            .onSuccess { add(it) }
            .onFailure { Timber.tag(TAG).d(it, "createRfcommSocketToServiceRecord") }
        runCatching { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) }
            .onSuccess { add(it) }
            .onFailure { Timber.tag(TAG).d(it, "createInsecureRfcommSocketToServiceRecord") }
        // Reflected channel sweep: channels 1–4 cover the full range of common ELM327 clones
        // (channel 1 is standard; some Vgate/iCar/cheap clones bind on 2, 3, or 4)
        for (ch in 1..4) {
            createReflectRfcommChannel(device, ch)?.let { add(it) }
        }
    }

    @Suppress("DiscouragedPrivateApi")
    private fun createReflectRfcommChannel(device: BluetoothDevice, channel: Int): BluetoothSocket? =
        try {
            val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            m.invoke(device, channel) as BluetoothSocket
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "reflect createRfcommSocket($channel)")
            null
        }

    /**
     * Read DTCs from all three OBD2 modes (stored, pending, permanent).
     * Called once after init — before polling starts — so there is no
     * concurrent adapter access. Raw responses are logged for diagnostics.
     */
    private fun fetchDtcs() {
        adapterLock.lock()
        try {
            fun readMode(mode: String, label: String): List<String> {
                return try {
                    val raw = sendCommand(mode, abortLinkOnIo = false) ?: ""
                    Timber.tag(TAG).d("DTC $label raw: '$raw'")
                    val codes = ObdProtocol.parseDtcs(raw)
                    if (codes.isNotEmpty()) Timber.tag(TAG).i("DTC $label codes: $codes")
                    codes
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "DTC $label read failed")
                    emptyList()
                }
            }

            val stored    = readMode(ObdProtocol.DTC_REQUEST,   "stored(03)")
            val pending   = readMode(ObdProtocol.DTC_PENDING,   "pending(07)")
            val permanent = readMode(ObdProtocol.DTC_PERMANENT, "permanent(0A)")

            _dtcResult.value = DtcReadResult(stored, pending, permanent)
            Timber.tag(TAG).i(
                "DTC scan complete — stored=${stored.size} pending=${pending.size} permanent=${permanent.size} all=${_dtcResult.value.all}"
            )
        } finally {
            adapterLock.unlock()
        }
    }

    /**
     * Read OBD2 Mode 02 freeze frame data — sensor values captured when the DTC set.
     * Returns a map of PID names to values. Best-effort: returns empty map on failure.
     */
    fun readFreezeFrame(): Map<String, Double> {
        if (MockObdConfig.enabled) {
            return mapOf("rpm" to 780.0, "coolant_temp" to 195.0, "speed" to 0.0, "engine_load" to 32.5)
        }
        if (_state.value != BtState.Connected) return emptyMap()
        adapterLock.lock()
        try {
            val result = mutableMapOf<String, Double>()
            fun readFfPid(pid: String, name: String, parser: (String) -> Double?) {
                try {
                    val raw = sendCommand("02$pid", timeoutMs = 2000, abortLinkOnIo = false) ?: return
                    if (raw.contains("NO DATA", ignoreCase = true)) return
                    parser(raw)?.let { result[name] = it }
                } catch (_: Exception) {}
            }
            readFfPid("0C", "rpm") { ObdProtocol.parseRpm(it) }
            readFfPid("0D", "speed") { ObdProtocol.parseSpeed(it) }
            readFfPid("05", "coolant_temp") { ObdProtocol.parseCoolantTemp(it) }
            readFfPid("04", "engine_load") { ObdProtocol.parseEngineLoad(it) }
            readFfPid("06", "stft_bank1") { ObdProtocol.parseFuelTrim(it) }
            readFfPid("07", "ltft_bank1") { ObdProtocol.parseFuelTrimPid(it, "07") }
            readFfPid("0B", "fuel_pressure") { ObdProtocol.parseFuelPressure(it) }
            Timber.tag(TAG).i("Freeze frame read: ${result.size} PIDs captured")
            return result
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Freeze frame read failed")
            return emptyMap()
        } finally {
            adapterLock.unlock()
        }
    }

    private fun initElm327() {
        ObdProtocol.INIT_COMMANDS.forEach { cmd ->
            try {
                val timeout = if (cmd == "ATZ") CMD_TIMEOUT_ATZ else CMD_TIMEOUT
                sendCommand(cmd, timeoutMs = timeout, abortLinkOnIo = false)
                if (cmd == "ATZ") Thread.sleep(800) else Thread.sleep(60)
            } catch (_: Exception) {}
        }
    }

    private var connectStartMs: Long = 0L

    private fun startMockPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            var firstFrame = true
            while (_state.value == BtState.Connected) {
                val frame = MockObdFrameSource.nextFrame()
                if (firstFrame) {
                    firstFrame = false
                    Timber.tag(TAG).i("MOCK first frame — rpm=${frame.rpm} coolant=${frame.coolantTemp}")
                }
                _frameFlow.emit(frame)
                delay(800L)
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            var firstFrame = true
            while (_state.value == BtState.Connected) {
                val frame = pollFrame()
                if (frame != null) {
                    if (firstFrame) {
                        firstFrame = false
                        val sinceConnect = if (connectStartMs > 0) System.currentTimeMillis() - connectStartMs else -1
                        Timber.tag(TAG).i("first frame — rpm=${frame.rpm} speed=${frame.speed} dtcs=${frame.dtcCodes.size} sinceConnect=${sinceConnect}ms")
                    }
                    _frameFlow.emit(frame)
                }
                delay(POLL_DELAY)
            }
        }
    }

    private fun shouldSkip(cmd: String): Boolean {
        val count = noDataCounts[cmd] ?: return false
        if (count < NO_DATA_SKIP_THRESHOLD) return false
        return sweepCount % RECHECK_INTERVAL != 0
    }

    private fun recordNoData(cmd: String, raw: String?) {
        val isNoData = raw == null || raw.contains("NO DATA", ignoreCase = true) ||
            raw.contains("UNABLE", ignoreCase = true) || raw.contains("ERROR", ignoreCase = true)
        if (isNoData) {
            noDataCounts[cmd] = (noDataCounts[cmd] ?: 0) + 1
        } else {
            noDataCounts.remove(cmd)
        }
    }

    private fun pollFrame(): ObdFrame? {
        adapterLock.lock()
        try {
        val frameStart = System.currentTimeMillis()
        sweepCount++
        return try {
            if (_state.value != BtState.Connected) return null

            fun pollPid(cmd: String, parse: (String) -> Double?): Double? {
                if (shouldSkip(cmd)) return null
                val raw = sendCommand(cmd, abortLinkOnIo = true)
                recordNoData(cmd, raw)
                val v = raw?.let(parse)
                pauseBetweenPids()
                return v
            }

            val raw010c = if (shouldSkip("010C")) null else sendCommand("010C", abortLinkOnIo = true)
            recordNoData("010C", raw010c)
            val rpm = raw010c?.let { ObdProtocol.parseRpm(it) }
            pauseBetweenPids()
            val speed       = pollPid("010D") { ObdProtocol.parseSpeed(it) }
            val coolantTemp = pollPid("0105") { ObdProtocol.parseCoolantTemp(it) }
            val intakeTemp  = pollPid("010F") { ObdProtocol.parseIntakeTemp(it) }
            val throttlePos = pollPid("0111") { ObdProtocol.parseThrottlePos(it) }
            val mafRate     = pollPid("0110") { ObdProtocol.parseMafRate(it) }
            val o2Voltage   = pollPid("0114") { ObdProtocol.parseO2Voltage(it) }
            val fuelTrim    = pollPid("0106") { ObdProtocol.parseFuelTrim(it) }
            val engineLoad  = pollPid("0104") { ObdProtocol.parseEngineLoad(it) }
            val fuelPressure = pollPid("010B") { ObdProtocol.parseFuelPressure(it) }
            val voltage     = if (shouldSkip("0142")) null
                else sendCommand("0142", abortLinkOnIo = true)?.also { recordNoData("0142", it) }
                    ?.let { ObdProtocol.parseVoltage(it) }
            val ltftBank1   = pollPid("0107") { ObdProtocol.parseFuelTrimPid(it, "07") }
            val stftBank2   = pollPid("0108") { ObdProtocol.parseFuelTrimPid(it, "08") }
            val ltftBank2   = pollPid("0109") { ObdProtocol.parseFuelTrimPid(it, "09") }
            val timingAdv   = pollPid("010E") { ObdProtocol.parseTimingAdvance(it) }

            val frameDurationMs = System.currentTimeMillis() - frameStart
            val skipped = noDataCounts.count { it.value >= NO_DATA_SKIP_THRESHOLD }
            if (sweepCount % 10 == 0) {
                Timber.tag(TAG).i("pollFrame sweep=$sweepCount dur=${frameDurationMs}ms skipped=$skipped")
            }

            val anyDecoded = listOf(
                rpm, speed, coolantTemp, intakeTemp, throttlePos, mafRate,
                o2Voltage, fuelTrim, engineLoad, fuelPressure, voltage,
            ).any { it != null }
            if (!anyDecoded && _state.value == BtState.Connected) {
                val sample = raw010c?.replace("\r", " ")?.take(200).orEmpty()
                Timber.tag(TAG).i("live PID decode miss; 010C raw='$sample' (LogQL: ObdBt + body=~\"decode miss\")")
            }

            ObdFrame(
                rpm = rpm, speed = speed, coolantTemp = coolantTemp, intakeTemp = intakeTemp,
                throttlePos = throttlePos, mafRate = mafRate, o2Voltage = o2Voltage,
                fuelTrim = fuelTrim, engineLoad = engineLoad, fuelPressure = fuelPressure,
                voltage = voltage, ltftBank1 = ltftBank1, stftBank2 = stftBank2,
                ltftBank2 = ltftBank2, timingAdvance = timingAdv,
                dtcCodes = _dtcResult.value.all,
            )
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "OBD poll failed")
            if (e is IOException) {
                _state.value = BtState.Error
                closeStreams()
            }
            null
        }
        } finally {
            adapterLock.unlock()
        }
    }

    /**
     * Internal serial-link primitive — package-internal so [Stn1170Adapter]
     * and other UDS layers can issue raw AT / ST / OBD lines while sharing the
     * same [adapterLock] that protects the polling loop.
     *
     * Callers MUST hold [adapterLock] (use [withAdapterLock]). Returns null on
     * IO failure or if the link is not yet open.
     */
    internal fun sendCommand(
        command: String,
        timeoutMs: Long = CMD_TIMEOUT,
        abortLinkOnIo: Boolean = false,
    ): String? = sendCommandInternal(command, timeoutMs, abortLinkOnIo)

    private fun sendCommandInternal(
        command: String,
        timeoutMs: Long = CMD_TIMEOUT,
        abortLinkOnIo: Boolean = false,
    ): String? {
        return try {
            val out = outputStream ?: return null
            val inp = inputStream  ?: return null
            out.write("$command\r".toByteArray())
            out.flush()

            val buf = StringBuilder()
            val start = System.currentTimeMillis()
            while (System.currentTimeMillis() - start < timeoutMs) {
                val ready = inp.available()
                if (ready > 0) {
                    repeat(ready) {
                        val b = inp.read()
                        if (b < 0) return@repeat
                        if (b == '>'.code) return buf.toString().trim()
                        if (b != 0x0D && b != 0x0A) buf.append(b.toChar())
                    }
                } else {
                    Thread.sleep(10)
                }
            }
            buf.toString().trim()
        } catch (e: IOException) {
            Timber.tag(TAG).e(e, "sendCommand($command) IO failed")
            if (abortLinkOnIo) handleTransportFailure(e, command)
            null
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "sendCommand($command) failed")
            null
        }
    }

    /**
     * Run [block] under [adapterLock]. Public for [Stn1170Adapter] and other
     * UDS-layer callers that need to issue multiple raw commands as an atomic
     * sequence (e.g. ATSH header + 31 routine + read response) without the
     * polling loop interleaving its own PID requests.
     */
    fun <T> withAdapterLock(block: () -> T): T {
        adapterLock.lock()
        try { return block() } finally { adapterLock.unlock() }
    }

    /** True only when [adapterLock] is currently held. Exposed for assertions. */
    fun adapterLockHeldByCurrentThread(): Boolean = adapterLock.isHeldByCurrentThread

    /**
     * Probe the connected adapter for its model. Sends `ATI` (universal — every
     * ELM327-clone responds with a banner string) and `STI` (ScanTool extension
     * supported by every STN-series chip). Combines the two answers to derive
     * the [AdapterModel] tier and writes it to [_adapterModel].
     *
     * Always called under handshaking, so [adapterLock] is not yet contended;
     * we still grab it explicitly to keep the contract honest.
     */
    private fun probeAdapterCapability() {
        adapterLock.lock()
        try {
            val ati = sendCommandInternal("ATI", timeoutMs = 1500, abortLinkOnIo = false)?.trim().orEmpty()
            val sti = sendCommandInternal("STI", timeoutMs = 1500, abortLinkOnIo = false)?.trim().orEmpty()
            val combined = "$ati|$sti".uppercase()
            _adapterModel.value = when {
                combined.contains("STN2120") -> AdapterModel.Stn2120
                combined.contains("STN1170") || combined.contains("OBDLINK MX+") || combined.contains("MX+") -> AdapterModel.Stn1170
                combined.contains("STN1110") || combined.contains("OBDLINK LX") -> AdapterModel.Stn1110
                combined.contains("STN") -> AdapterModel.Stn1170 // unknown STN — assume mid-tier
                else -> AdapterModel.Generic
            }
            Timber.tag(TAG).i("adapter capability probe — ati='$ati' sti='$sti' model=${_adapterModel.value}")
        } finally {
            adapterLock.unlock()
        }
    }

    // ── Focused sensor capture (for Leroy tool calls) ─────────────────────────

    data class CaptureResult(
        val frames: List<ObdFrame>,
        val durationMs: Long,
        val signals: List<String>,
    )

    // Serializes focused captures so two Leroy tool calls can't interleave
    // their reads against the same ELM327 / mock tick stream, which would
    // scramble timing-sensitive analysis (e.g. freeze-frame + live follow-up).
    private val captureMutex = Mutex()

    suspend fun captureSensorSequence(
        signals: List<String> = emptyList(),
        durationMs: Long = 10_000L,
    ): CaptureResult = captureMutex.withLock {
        val captured = mutableListOf<ObdFrame>()
        val startMs = System.currentTimeMillis()
        val endMs = startMs + durationMs

        if (MockObdConfig.enabled) {
            while (System.currentTimeMillis() < endMs) {
                captured.add(MockObdFrameSource.nextFrame())
                delay(400L)
            }
        } else if (_state.value == BtState.Connected) {
            while (System.currentTimeMillis() < endMs && _state.value == BtState.Connected) {
                val frame = withContext(Dispatchers.IO) { pollFrame() }
                if (frame != null) captured.add(frame)
                delay(POLL_DELAY)
            }
        }

        val actualDuration = System.currentTimeMillis() - startMs
        Timber.tag(TAG).i("captureSensorSequence completed: ${captured.size} frames in ${actualDuration}ms signals=$signals")
        CaptureResult(captured, actualDuration, signals)
    }

    // Guided diagnostic tests live in [ObdGuidedTestRunner]. [runGuidedTest] is a thin
    // entry point so existing call sites (LeroyViewModel) don't need to change.

    private val guidedTestRunner = ObdGuidedTestRunner { signals, durationMs ->
        captureSensorSequence(signals, durationMs)
    }

    suspend fun runGuidedTest(
        testName: String,
        parameters: Map<String, String> = emptyMap(),
    ): ObdGuidedTestRunner.GuidedTestResult = guidedTestRunner.run(testName, parameters)

    private fun closeStreams() {
        try { inputStream?.close() }  catch (_: Exception) {}
        try { outputStream?.close() } catch (_: Exception) {}
        try { socket?.close() }       catch (_: Exception) {}
        inputStream  = null
        outputStream = null
        socket       = null
    }
}
