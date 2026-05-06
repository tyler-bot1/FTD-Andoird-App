package com.fullthrottlediag.app.core.bt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.bt.oem.DynamicOemPidProvider
import com.fullthrottlediag.app.core.bt.oem.OemPid
import com.fullthrottlediag.app.core.bt.oem.OemPidProvider
import com.fullthrottlediag.app.core.bt.oem.OemPollLogger
import com.fullthrottlediag.app.core.bt.oem.OemProviderRegistry
import com.fullthrottlediag.app.core.bt.oem.udsFailureReason
import com.fullthrottlediag.app.core.usb.UsbSerialInputStream
import com.fullthrottlediag.app.core.usb.UsbSerialOutputStream
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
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
import java.util.Locale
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
    private val oemPidSupportDao: com.fullthrottlediag.app.core.db.dao.OemPidSupportDao,
) {

    companion object {
        private const val TAG        = "ObdBt"
        private val SPP_UUID         = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        // Two-tier polling: every sweep polls FAST_PIDS (RPM/throttle/MAF/AFR/etc.)
        // and emits a frame; SLOW PIDs (cat temps / EVAP / odometer / ambient / etc.)
        // are polled once every [SLOW_TIER_EVERY] sweeps and cached between hits.
        // With ~25ms inter-PID + ~50–80ms ECU response on the typical fast set
        // (~25 PIDs), this lands at ~3–5Hz instead of the previous ~0.2Hz that
        // technicians were complaining about while revving the engine.
        private const val POLL_DELAY       = 25L   // ms between sweeps (loop tick)
        private const val INTER_PID_MS     = 20L   // pause between PID cmds — most ELM327 clones tolerate ≥15ms
        private const val SLOW_TIER_EVERY  = 4     // slow-tier PIDs polled every Nth sweep (cached otherwise)
        private const val CMD_TIMEOUT      = 3500L // ms per OBD/AT command read
        private const val CMD_TIMEOUT_ATZ  = 6000L // ATZ resets chip; first bytes can be slow
        private const val CONNECT_TIMEOUT_MS  = 6_000L
        private const val OPEN_SOCKET_TIMEOUT_MS = 25_000L
        private const val NO_DATA_SKIP_THRESHOLD = 5   // consecutive "NO DATA" before auto-skip
        private const val OEM_NO_DATA_SKIP_THRESHOLD = 10 // OEM Mode 22 PIDs need more attempts
        // Was 3 — that landed the first OEM read on sweep 4, which is always a FULL
        // (~15s) tier, so Enhanced tiles stayed numeric-empty for tens of seconds.
        private const val OEM_WARMUP_SWEEPS = 1           // skip OEM on sweep 1 only; sweep 2+ is FAST
        // Maximum number of *user-selected* OEM DIDs polled every fast sweep on top
        // of the round-robin. Sized to ~480ms extra budget (6 DIDs * ~80ms) so the
        // graphed PIDs refresh at ~2 Hz even with a full provider list of 100+ DIDs.
        private const val OEM_PRIORITY_PER_SWEEP = 6
        private const val RECHECK_INTERVAL       = 10  // re-probe skipped PIDs every N sweeps
        private const val OEM_RECHECK_INTERVAL   = 10  // re-probe OEM PIDs more aggressively
        // DTCs polled every ~24s assuming ~250ms sweep time on the fast tier.
        // Adjusted from 60 (which was tuned to the old 400ms loop) to keep the
        // wall-clock cadence the same after the latency overhaul.
        private const val DTC_RESCAN_INTERVAL    = 90
        private val GRAPH_PID_KEY_TO_MODE01_HEX = mapOf(
            "load" to "04", "coolant" to "05", "fuelTrim" to "06", "ltftBank1" to "07",
            "stftBank2" to "08", "ltftBank2" to "09", "fuelGauge" to "0A", "map" to "0B",
            "rpm" to "0C", "speed" to "0D", "timing" to "0E", "intake" to "0F",
            "maf" to "10", "throttle" to "11", "o2" to "14", "o2DownB1S2" to "15",
            "o2UpB2S1" to "18", "o2DownB2S2" to "19", "runTime" to "1F",
            "fuelRailVac" to "22", "fuelRailGauge" to "23", "commandedEgr" to "2C",
            "egrError" to "2D", "commandedPurge" to "2E", "fuelLevel" to "2F",
            "evapVaporPressure" to "32", "barometric" to "33", "voltage" to "42",
            "absoluteLoad" to "43", "commandedAfr" to "44", "relativeThrottle" to "45",
            "ambientTemp" to "46", "absoluteThrottleB" to "47", "absoluteThrottleC" to "48",
            "accelPedal" to "49", "accelPedalD" to "4A", "accelPedalF" to "4B",
            "commandedThrottleActuator" to "4C", "ethanol" to "52",
            "absoluteEvapVaporPressure" to "53", "shortTrimSecondaryB1B3" to "55",
            "longTrimSecondaryB1B3" to "56", "shortTrimSecondaryB2B4" to "57",
            "longTrimSecondaryB2B4" to "58", "fuelRailAbs" to "59",
            "relativeAccelPedal" to "5A", "hybridBatteryLife" to "5B", "oilTemp" to "5C",
            "fuelTiming" to "5D", "fuelRate" to "5E", "driverDemandTorque" to "61",
            "actualEngineTorque" to "62", "boostPressureCommanded" to "70",
            "boostPressureActual" to "70", "wastegateControl" to "72",
            "exhaustPressure" to "73", "turboRpm" to "74", "chargeAirCoolerTemp" to "77",
            "dpfTemp" to "7C", "throttlePosG" to "8D", "hybridBatteryVoltage" to "9A",
            "dieselExhaustFluid" to "9B", "cylinderFuelRate" to "A2",
            "transmissionGear" to "A4", "odometer" to "A6",
        )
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

    private val _usbAttachTick = MutableStateFlow(0)
    val usbAttachTick: StateFlow<Int> = _usbAttachTick.asStateFlow()
    fun notifyUsbAttached() { _usbAttachTick.value++ }

    private val _frameFlow = MutableSharedFlow<ObdFrame>(replay = 1, extraBufferCapacity = 10)
    val frameFlow: SharedFlow<ObdFrame> = _frameFlow.asSharedFlow()

    private val _dtcResult = MutableStateFlow(DtcReadResult())
    val dtcResult: StateFlow<DtcReadResult> = _dtcResult.asStateFlow()

    /**
     * Static vehicle info collected once during handshake: VIN, CalID/CVN/ECU name,
     * fuel type, OBD standard, and — critically — the discovered [supportedMode01Pids]
     * bitmap that gates [pollFrame] so we never issue a request for a PID the ECU
     * doesn't support. Re-populated on each connect.
     */
    private val _vehicleInfo = MutableStateFlow(VehicleInfo())
    val vehicleInfo: StateFlow<VehicleInfo> = _vehicleInfo.asStateFlow()

    /** Cache of the supported Mode 01 PID set (absolute numbers 0x01..0xE0).
     *  Empty before discovery runs; [pollFrame] falls back to polling everything
     *  in that case so behaviour on old probes stays unchanged. */
    private val supportedPids: Set<Int> get() = _vehicleInfo.value.supportedMode01Pids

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
    private var activeUsbPort: UsbSerialPort? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var pollJob: Job? = null
    @Volatile private var userRequestedDisconnect = false
    @Volatile private var graphPidKeys: Set<String> = emptySet()

    /** Tracks consecutive "NO DATA" responses per PID for auto-skip logic. */
    private val noDataCounts = mutableMapOf<String, Int>()
    private var sweepCount = 0
    /** Set to true when any PID response contains "SEARCHING" mid-sweep, indicating the adapter lost protocol lock. */
    private var searchingDetectedThisSweep = false

    /**
     * Slow-tier value cache. PIDs that don't change rapidly (catalyst temps,
     * ambient, EVAP, odometer, secondary trims, hybrid-only signals, MIL
     * counters, …) are only physically polled once every [SLOW_TIER_EVERY]
     * sweeps; the cached value is reused on the in-between sweeps so the fast
     * tier gets to keep emitting frames at full cadence. Cleared on disconnect.
     */
    private val slowPidCache = mutableMapOf<String, Double>()
    private val slowPidRawCache = mutableMapOf<String, String>()

    /**
     * Fast-tier value cache. Graph PIDs are polled every sweep, but if a PID
     * triggers auto-skip (2+ consecutive NO DATA), the last-known value is
     * returned from this cache instead of a hard null that breaks the chart line.
     */
    private val fastPidCache = mutableMapOf<String, Double>()
    private val fastPidRawCache = mutableMapOf<String, String>()

    /** Phase 4 — OEM provider chosen from VIN, plus the running cache of OEM PID
     *  values. We poll one OEM PID per sweep (round-robin via [oemPidCursor]) so the
     *  added latency is bounded — a 30-PID dictionary touches every value once every
     *  ~12s at the 400ms poll cadence. The cache is what gets serialized into
     *  [ObdFrame.oemValues] for downstream UI / persistence. */
    private var oemProvider: OemPidProvider? = null
    private var oemPidCursor = 0
    private val oemValueCache = mutableMapOf<String, Double>()
    /** Last VIN passed to [installOemProviderForVin]; avoids wiping [oemValueCache]
     *  when handshake + workflow both call install with the same VIN.*/
    private var lastOemInstallVin: String? = null
    private var lastOemHeader: String? = null  // current ATSH header set on the adapter
    private var consecutiveOemNoData = 0       // tracks NO DATA cascade for protocol recovery
    /** OEM keys permanently rejected by capability probe or NRC. Skipped in pollNextOemPid. */
    private val oemRejectedKeys = mutableSetOf<String>()
    private var probeJob: Job? = null
    private val oemPollLogger = OemPollLogger(appContext.filesDir)

    data class OemStatus(
        val providerName: String?,
        /** oemKey strings the active provider supports — used to filter the UI tile list. */
        val activeOemKeys: Set<String>,
        val totalDids: Int,
        val skippedDids: Int,
        val cachedValues: Int,
        /** True while the capability probe is running. UI can show "checking..." placeholder. */
        val probing: Boolean = false,
        /** oemKeys that have been permanently rejected (NRC / repeated NODATA). UI hides these. */
        val rejectedOemKeys: Set<String> = emptySet(),
        /** Full OemPid list from the active provider — used by the ViewModel to synthesize
         *  dynamic PidDescriptors for OBDb keys that don't exist in ALL_PIDS. */
        val activePids: List<OemPid> = emptyList(),
    )

    private val _oemStatus = MutableStateFlow(OemStatus(null, emptySet(), 0, 0, 0))
    val oemStatus: StateFlow<OemStatus> = _oemStatus.asStateFlow()

    private fun refreshOemStatus(probing: Boolean = _oemStatus.value.probing) {
        val provider = oemProvider
        val skipped = noDataCounts.count { (k, v) ->
            k.startsWith("OEM:") && v >= OEM_NO_DATA_SKIP_THRESHOLD
        }
        _oemStatus.value = OemStatus(
            providerName = provider?.displayName,
            activeOemKeys = provider?.pids?.map { it.oemKey }?.toSet() ?: emptySet(),
            totalDids = provider?.pids?.size ?: 0,
            skippedDids = skipped,
            cachedValues = oemValueCache.size,
            probing = probing,
            rejectedOemKeys = oemRejectedKeys.toSet(),
            activePids = provider?.pids ?: emptyList(),
        )
    }

    /** Serializes all ELM327 command sequences so concurrent callers (poll loop,
     *  VIN read, readiness read) never interleave on the serial stream. */
    private val adapterLock = ReentrantLock()

    private val transportFailLock = Any()

    private fun handleTransportFailure(e: Exception, where: String) {
        synchronized(transportFailLock) {
            if (_state.value != BtState.Connected) return
            Timber.tag(TAG).e(e, "OBD transport failed at $where")
            pollJob?.cancel()
            val wasUsb = activeUsbPort != null
            closeStreams()
            _state.value = BtState.Error
            userVisibleError(
                if (wasUsb) {
                    "The USB adapter dropped the link. Unplug and replug it, then tap Connect again."
                } else {
                    "The adapter closed the Bluetooth link (common if PID requests are too fast). " +
                        "Tap Disconnect, wait a few seconds, then Connect again with the engine running."
                },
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
        userRequestedDisconnect = false
        _state.value = BtState.Connecting
        _lastError.value = null
        connectStartMs = System.currentTimeMillis()
        Timber.tag(TAG).i("connect() — MockObdConfig.enabled=${MockObdConfig.enabled}")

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
            val scenarioDtcs = MockObdFrameSource.scenario.dtcCodes
            _dtcResult.value = DtcReadResult(stored = scenarioDtcs)
            _vehicleInfo.value = VehicleInfo(
                vin = "2HGFC2F69MH522345",
                calibrationIds = listOf("CIDAAX00"),
                calibrationVerificationNumbers = listOf("ABCD1234"),
                ecuName = "Engine Control",
                obdStandard = "OBD-II (CARB)",
                fuelType = "Gasoline",
                // Mark a broad set supported so mock mode exercises the full UI surface.
                supportedMode01Pids = (0x01..0x7F).toSet() + setOf(0x83, 0x86, 0x9A, 0x9B, 0xA2, 0xA4, 0xA6),
                supportedMode09Pids = setOf(0x02, 0x04, 0x06, 0x0A),
            )
            _frameFlow.emit(ObdFrame(dtcCodes = scenarioDtcs))
            _state.value = BtState.Connected
            startMockPolling()
            return@withContext
        }
        // ─────────────────────────────────────────────────────────────────────

        // Wipe OEM state unconditionally before any real connection attempt so
        // stale values from a crashed/dropped prior session never appear in
        // early live frames (applies to all 9 OEM providers).
        oemValueCache.clear()
        oemPidCursor = 0
        lastOemHeader = null
        consecutiveOemNoData = 0
        oemProvider = null
        lastOemInstallVin = null
        oemRejectedKeys.clear()
        probeJob?.cancel()
        refreshOemStatus()
        Timber.tag(TAG).i("connect() — OEM state reset before handshake")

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
            val lockedProtocol = sendCommand("ATDP", timeoutMs = 2000, abortLinkOnIo = false)
            Timber.tag(TAG).i("ATDP (protocol lock) → '${lockedProtocol?.trim() ?: "null"}'")
            probeAdapterCapability()
            val initDone = System.currentTimeMillis()
            discoverSupportedPids()
            readVehicleInfo()
            val infoDone = System.currentTimeMillis()
            fetchDtcs()
            val dtcDone = System.currentTimeMillis()
            Timber.tag(TAG).i("handshake phases — init=${initDone - handshakeStart}ms vehicleInfo=${infoDone - initDone}ms dtc=${dtcDone - infoDone}ms")

            // Emit the initial frame BEFORE setting Connected so the replay cache
            // is populated by the time Compose observes btState == Connected.
            _frameFlow.emit(ObdFrame(dtcCodes = _dtcResult.value.all))
            _state.value = BtState.Connected
            Timber.tag(TAG).i("handshake done total=${dtcDone - handshakeStart}ms supportedPids=${supportedPids.size}, starting poll")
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
     * Connect to a USB OTG OBD-II adapter (CH340, CP210x, FTDI, PL2303, CDC ACM).
     *
     * The caller must have already obtained [UsbManager] permission for [device]
     * before calling this method. Once the USB serial port is open, the same
     * ELM327 handshake and polling loop used by the Bluetooth path runs unchanged —
     * only the IO layer differs (USB serial vs Bluetooth RFCOMM socket).
     *
     * @param device The [UsbDevice] returned by [UsbManager.getDeviceList] or the
     *               [USB_DEVICE_ATTACHED] intent extra.
     */
    suspend fun connectUsb(device: UsbDevice) = withContext(Dispatchers.IO) {
        if (_state.value == BtState.Connected ||
            _state.value == BtState.Connecting ||
            _state.value == BtState.Handshaking
        ) return@withContext

        userRequestedDisconnect = false
        _state.value = BtState.Connecting
        _lastError.value = null
        connectStartMs = System.currentTimeMillis()

        val usbManager = appContext.getSystemService(Context.USB_SERVICE) as UsbManager
        try {
            val availableDrivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
            val driverEntry = availableDrivers.firstOrNull { it.device.deviceId == device.deviceId }
            if (driverEntry == null) {
                userVisibleError(
                    "No USB serial driver found for this device. " +
                        "Only CH340, CP210x, FTDI, and PL2303 adapters are supported."
                )
                _state.value = BtState.Error
                return@withContext
            }

            val connection = usbManager.openDevice(driverEntry.device)
            if (connection == null) {
                userVisibleError(
                    "Could not open USB device — permission may have been denied. " +
                        "Tap the USB connect button again to re-request access."
                )
                _state.value = BtState.Error
                return@withContext
            }

            val port = driverEntry.ports.first()
            port.open(connection)
            port.setParameters(38400, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)

            activeUsbPort = port
            inputStream  = UsbSerialInputStream(port)
            outputStream = UsbSerialOutputStream(port)

            val label = device.productName?.takeIf { it.isNotBlank() }
                ?: "USB OBD Adapter"
            _connectedAdapterName.value    = label
            _connectedAdapterAddress.value = "USB:${device.deviceId}"
            Timber.tag(TAG).i("USB serial link up — $label (vid=0x%04X pid=0x%04X)",
                device.vendorId, device.productId)

            _state.value = BtState.Handshaking
            val handshakeStart = System.currentTimeMillis()
            initElm327()
            val lockedProtocol = sendCommand("ATDP", timeoutMs = 2000, abortLinkOnIo = false)
            Timber.tag(TAG).i("ATDP (protocol lock) → '${lockedProtocol?.trim() ?: "null"}'")
            probeAdapterCapability()
            val initDone = System.currentTimeMillis()
            discoverSupportedPids()
            readVehicleInfo()
            val infoDone = System.currentTimeMillis()
            fetchDtcs()
            val dtcDone = System.currentTimeMillis()
            Timber.tag(TAG).i(
                "USB handshake phases — init=${initDone - handshakeStart}ms " +
                    "vehicleInfo=${infoDone - initDone}ms dtc=${dtcDone - infoDone}ms"
            )

            _frameFlow.emit(ObdFrame(dtcCodes = _dtcResult.value.all))
            _state.value = BtState.Connected
            startPolling()
        } catch (e: Exception) {
            val msg = e.message?.takeIf { it.isNotBlank() }
                ?: "USB connection failed. Unplug and replug the adapter, then try again."
            userVisibleError(msg, e)
            _state.value = BtState.Error
            closeStreams()
        }
    }

    /**
     * Read VIN from the vehicle ECU via Mode 09 PID 02.
     * Must be called after ELM init (state >= Handshaking). Returns null if unsupported.
     */
    fun readVin(): String? {
        if (MockObdConfig.enabled) {
            val vin = "2HGFC2F69MH522345"
            installOemProviderForVin(vin)
            return vin
        }
        adapterLock.lock()
        try {
            for (attempt in 0 until 5) {
                try {
                    val raw = sendCommand(ObdProtocol.VIN_REQUEST, timeoutMs = 5000, abortLinkOnIo = false)
                    if (raw == null) {
                        Timber.tag(TAG).i("VIN attempt ${attempt + 1}: no response")
                        Thread.sleep((400 + attempt * 350).toLong())
                        continue
                    }
                    Timber.tag(TAG).d("VIN attempt ${attempt + 1} raw (${raw.length} chars): '${raw.take(200)}'")
                    val compact = raw.replace(Regex("[\\s>\r\n]"), "").uppercase()
                    val noiseOnly = compact == "STOPPED" ||
                        compact.startsWith("SEARCHING") ||
                        compact.isEmpty()
                    val vin = ObdProtocol.parseVin(raw)
                    if (vin != null) {
                        Timber.tag(TAG).i("VIN decoded from OBD (attempt ${attempt + 1}): $vin")
                        installOemProviderForVin(vin)
                        return vin
                    }
                    if (noiseOnly) {
                        Timber.tag(TAG).w(
                            "VIN attempt ${attempt + 1}: ECU not ready (${raw.take(120).trim()}) — retry"
                        )
                        Thread.sleep((500 + attempt * 400).toLong())
                        continue
                    }
                    Timber.tag(TAG).i("VIN attempt ${attempt + 1}: parse returned null")
                    break
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "VIN attempt ${attempt + 1} failed")
                    Thread.sleep((300 + attempt * 200).toLong())
                }
            }
            Timber.tag(TAG).i("VIN read failed after retries — clearing OEM WMI")
            installOemProviderForVin(null)
            return null
        } finally {
            adapterLock.unlock()
        }
    }

    /** Phase 4 — pick an [OemPidProvider] matching the VIN's WMI prefix, gated by
     *  [BuildConfig.OEM_ENHANCED_PIDS]. Resets the OEM polling cursor + cache so
     *  values from a previously-connected vehicle don't stick around.
     *
     *  @param make      NHTSA-decoded make (e.g. "Ford"). Enables OBDb DB lookup.
     *  @param model     NHTSA-decoded model (e.g. "F-150"). Enables OBDb DB lookup.
     *  @param modelYear NHTSA-decoded year. Enables per-year command filtering. */
    private fun installOemProviderForVin(
        vin: String?,
        make: String? = null,
        model: String? = null,
        modelYear: Int? = null,
    ) {
        val normalized = vin?.trim()?.uppercase(Locale.US)
        if (normalized != null && normalized == lastOemInstallVin && oemProvider != null) {
            Timber.tag(TAG).i(
                "installOemProvider skipped — VIN unchanged (${normalized.take(8)}…); " +
                    "preserving OEM cache (${oemValueCache.size} keys)"
            )
            return
        }
        lastOemInstallVin = normalized
        oemValueCache.clear()
        oemPidCursor = 0
        lastOemHeader = null
        consecutiveOemNoData = 0
        if (!BuildConfig.OEM_ENHANCED_PIDS) {
            oemProvider = null
            Timber.tag(TAG).i("OEM enhanced PIDs disabled by build flag")
            return
        }
        val wmi = vin?.take(3)?.uppercase() ?: "(null)"
        Timber.tag(TAG).i(
            "installOemProvider VIN=${vin?.take(8) ?: "null"} WMI=$wmi " +
            "make=$make model=$model year=$modelYear adapter=${_adapterModel.value}"
        )
        oemProvider = OemProviderRegistry.forVin(vin, make, model, modelYear)
        val provider = oemProvider
        if (provider != null) {
            Timber.tag(TAG).i(
                "OEM provider installed: ${provider.displayName} (${provider.pids.size} DIDs) " +
                "adapter=${_adapterModel.value}"
            )
            val didSummary = provider.pids.joinToString(separator = " ") {
                "${it.oemKey}:${it.commands.last()}" +
                if (it.requiresMsCan) "[MS-CAN]" else ""
            }
            Timber.tag(TAG).i("OEM DID list: $didSummary")
        } else {
            Timber.tag(TAG).w("No OEM provider for WMI=$wmi — only standard Mode 01 available")
        }
        refreshOemStatus()
    }

    /**
     * Upgrade the OEM provider with NHTSA-decoded vehicle details. Called by the
     * workflow manager after VIN decode succeeds (which happens after the initial
     * VIN read). If the new data resolves to a better provider (e.g. OBDb DB
     * match), the provider is replaced and OEM state is reset; otherwise the
     * existing provider is preserved.
     */
    fun upgradeOemProvider(vin: String, make: String, model: String, year: Int) {
        if (!BuildConfig.OEM_ENHANCED_PIDS) return
        val candidate = OemProviderRegistry.forVin(vin, make, model, year)
        if (candidate == null) return
        if (candidate is DynamicOemPidProvider || oemProvider !is DynamicOemPidProvider) {
            Timber.tag(TAG).i(
                "OEM provider upgrade: ${oemProvider?.displayName} → ${candidate.displayName} " +
                "(make=$make model=$model year=$year)"
            )
            oemValueCache.clear()
            oemPidCursor = 0
            lastOemHeader = null
            consecutiveOemNoData = 0
            oemRejectedKeys.clear()
            oemProvider = candidate
            lastOemInstallVin = vin.trim().uppercase(Locale.US)
            oemPollLogger.startSession(vin, candidate.displayName)
            refreshOemStatus()
            launchCapabilityProbe(vin, make, model, year)
        }
    }

    /**
     * Launch the bounded capability probe on a background thread. The probe
     * acquires [adapterLock] for each DID send, so it serialises correctly
     * with the poll loop (which also holds the lock during each sweep).
     */
    private fun launchCapabilityProbe(vin: String, make: String, model: String, year: Int) {
        probeJob?.cancel()
        val provider = oemProvider ?: return
        refreshOemStatus(probing = true)
        probeJob = scope.launch {
            val priorRejects: Set<String> = try {
                oemPidSupportDao.getRejectedKeys(vin).toSet()
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed to load prior probe rejects from Room")
                emptySet()
            }

            val result = com.fullthrottlediag.app.core.bt.oem.CapabilityProbe.run(
                provider = provider,
                vin = vin,
                dao = oemPidSupportDao,
                sendSequence = { commands ->
                    adapterLock.lock()
                    try {
                        var lastResponse: String? = null
                        for (cmd in commands) {
                            lastResponse = sendCommand(cmd, abortLinkOnIo = false)
                        }
                        lastResponse
                    } finally {
                        adapterLock.unlock()
                    }
                },
                priorRejects = priorRejects,
            )

            oemRejectedKeys.clear()
            oemRejectedKeys.addAll(result.rejected)

            // Pre-mark rejected keys in noDataCounts so pollNextOemPid skips them
            for (key in result.rejected) {
                noDataCounts["OEM:$key"] = OEM_NO_DATA_SKIP_THRESHOLD + 1
            }

            refreshOemStatus(probing = false)
            Timber.tag(TAG).i(
                "Capability probe done: ${result.verified.size} ok, " +
                "${result.rejected.size} rejected, ${result.unknown.size} unknown " +
                "in ${result.durationMs}ms"
            )

            // Emit telemetry for probe results
            val wmi = vin.take(3)
            for (key in result.verified) {
                com.fullthrottlediag.app.core.telemetry.FtdTelemetry.logOemPollOutcome(
                    vinWmi = wmi, make = make, model = model, year = year,
                    did = key, header = "", resultClass = "probe_verified",
                )
            }
            for (key in result.rejected) {
                com.fullthrottlediag.app.core.telemetry.FtdTelemetry.logOemPollOutcome(
                    vinWmi = wmi, make = make, model = model, year = year,
                    did = key, header = "", resultClass = "probe_rejected",
                )
            }
        }
    }

    /** Phase 4 — round-robin one OEM PID per sweep. Honors [oemPidCursor], skips
     *  PIDs that have repeatedly returned NO DATA, and only re-issues the `ATSH`
     *  header line when it actually changes (saves ~80ms per frame on most
     *  multi-header dictionaries like the wheel-speed reads).
     *
     *  Caller already holds [adapterLock] (this is invoked from inside [pollFrame]). */
    private fun pollNextOemPid() {
        val provider = oemProvider ?: return
        if (provider.pids.isEmpty()) return
        if (_oemStatus.value.probing) return
        if (sweepCount <= OEM_WARMUP_SWEEPS) {
            Timber.tag(TAG).d("OEM polling deferred — warm-up sweep $sweepCount/$OEM_WARMUP_SWEEPS")
            return
        }
        // Try up to provider.pids.size cursor advances to land on a poll-eligible
        // PID (skips rejected / blacklisted entries without spending a sweep slot).
        var attempts = 0
        while (attempts < provider.pids.size) {
            val idx = oemPidCursor % provider.pids.size
            oemPidCursor = (oemPidCursor + 1) % provider.pids.size
            val pid = provider.pids[idx]
            attempts++
            if (pid.oemKey in oemRejectedKeys) continue
            if (shouldSkip("OEM:${pid.oemKey}")) {
                val count = noDataCounts["OEM:${pid.oemKey}"] ?: 0
                if (count == OEM_NO_DATA_SKIP_THRESHOLD) {
                    Timber.tag(TAG).w("OEM PID ${pid.oemKey} skipped permanently (NODATA x$count)")
                    noDataCounts["OEM:${pid.oemKey}"] = count + 1
                }
                continue
            }
            pollOemPid(pid)
            return
        }
    }

    /** Poll every OEM DID the user has selected for the live graph that is supported
     *  on this vehicle (verified during the capability probe or already cached). This
     *  runs in addition to the round-robin so user-graphed PIDs refresh every sweep
     *  instead of waiting `provider.pids.size` cycles for their cursor turn.
     *
     *  Caller already holds [adapterLock]. */
    private fun pollPriorityOemPids() {
        val provider = oemProvider ?: return
        if (provider.pids.isEmpty()) return
        if (_oemStatus.value.probing) return
        if (sweepCount <= OEM_WARMUP_SWEEPS) return
        val selected = graphPidKeys
        if (selected.isEmpty()) return
        // Pull selected DIDs that haven't been permanently rejected. Sort so DIDs
        // sharing the current header come first (avoids ATSH ping-pong).
        val matched = provider.pids.filter { it.oemKey in selected && it.oemKey !in oemRejectedKeys }
        if (matched.isEmpty()) return
        val ordered = matched.sortedBy {
            val hdr = it.commands.firstOrNull { c -> c.startsWith("ATSH", ignoreCase = true) }
            if (hdr == lastOemHeader) 0 else 1
        }
        // Cap per sweep so we don't starve the Mode 01 cycle. 6 DIDs * ~80ms = ~480ms
        // budget on top of the standard frame.
        val cap = OEM_PRIORITY_PER_SWEEP
        for (pid in ordered.take(cap)) {
            if (shouldSkip("OEM:${pid.oemKey}")) continue
            pollOemPid(pid)
        }
    }

    /**
     * Derive the ATCRA (CAN Receive Address) filter from an ATSH header.
     * UDS response IDs are request + 8 on 11-bit CAN (e.g. 7E0 → 7E8).
     * For the functional broadcast 7DF, return null so the caller sends ATAR.
     */
    private fun craForHeader(atsh: String): String? {
        val hex = atsh.removePrefix("ATSH").removePrefix("atsh").trim()
        if (hex.equals("7DF", ignoreCase = true)) return null
        val addr = hex.toIntOrNull(16) ?: return null
        return "ATCRA${"%03X".format(addr + 8)}"
    }

    /** Send the AT/UDS commands for [pid] and stash the parsed value in [oemValueCache].
     *  Extracted from [pollNextOemPid] so [pollPriorityOemPids] can reuse the same
     *  header-tracking and error-handling logic. */
    private fun pollOemPid(pid: OemPid) {
        val skipKey = "OEM:${pid.oemKey}"
        val needsMsCan = pid.requiresMsCan
        val canSwitchBus = _adapterModel.value != AdapterModel.Generic
        if (needsMsCan && !canSwitchBus) {
            Timber.tag(TAG).v("OEM ${pid.oemKey}: requires MS-CAN but adapter is Generic — skipping")
            return
        }
        try {
            if (needsMsCan) {
                Timber.tag(TAG).d("OEM bus → MS-CAN (STP53) for ${pid.oemKey}")
                sendCommand("STP53", abortLinkOnIo = true)
                pauseBetweenPids()
            }
            val header = pid.commands.firstOrNull { it.startsWith("ATSH", ignoreCase = true) }
            if (header != null && header != lastOemHeader) {
                sendCommand(header, abortLinkOnIo = true)
                val cra = craForHeader(header)
                if (cra != null) {
                    sendCommand(cra, abortLinkOnIo = true)
                } else {
                    sendCommand("ATAR", abortLinkOnIo = true)
                }
                lastOemHeader = header
                pauseBetweenPids()
            }
            val request = pid.commands.last()
            val did = if (request.length >= 6) request.drop(2) else request
            val t0 = System.nanoTime()
            val raw = sendCommand(request, abortLinkOnIo = true)
            val responseMs = (System.nanoTime() - t0) / 1_000_000
            if (raw == null) {
                Timber.tag(TAG).w(
                    "OEM ${pid.oemKey} req=$request hdr=$header → null (transport failure) ${responseMs}ms"
                )
                oemPollLogger.log(sweepCount, pid.oemKey, did, header, responseMs, false, null)
                return
            }
            recordNoData(skipKey, raw)
            val value = pid.parser(raw)
            oemPollLogger.log(sweepCount, pid.oemKey, did, header, responseMs, value != null, value)
            if (value != null) {
                consecutiveOemNoData = 0
                val isFirstValue = !oemValueCache.containsKey(pid.oemKey)
                oemValueCache[pid.oemKey] = value
                if (isFirstValue) {
                    Timber.tag(TAG).i(
                        "OEM FIRST VALUE ${pid.oemKey} req=$request hdr=$header → $value ${pid.unit} ${responseMs}ms"
                    )
                } else {
                    Timber.tag(TAG).d(
                        "OEM ${pid.oemKey} req=$request → $value ${pid.unit} ${responseMs}ms"
                    )
                }
            } else {
                consecutiveOemNoData++
                val reason = udsFailureReason(raw, did)
                val noDataCount = noDataCounts[skipKey] ?: 0
                Timber.tag(TAG).d(
                    "OEM ${pid.oemKey} req=$request hdr=$header → $reason " +
                    "(noData=$noDataCount/${OEM_NO_DATA_SKIP_THRESHOLD} cascade=$consecutiveOemNoData) ${responseMs}ms"
                )
                if (consecutiveOemNoData >= 3) {
                    Timber.tag(TAG).w(
                        "OEM protocol recovery: $consecutiveOemNoData consecutive NO DATA — resetting adapter state"
                    )
                    sendCommand("ATSP0", timeoutMs = 2500, abortLinkOnIo = false)
                    sendCommand("ATSH7DF", abortLinkOnIo = false)
                    sendCommand("ATAR", abortLinkOnIo = false)
                    lastOemHeader = null
                    consecutiveOemNoData = 0
                }
            }
            pauseBetweenPids()
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "OEM PID ${pid.oemKey} poll failed")
        } finally {
            if (needsMsCan) {
                Timber.tag(TAG).d("OEM bus → HS-CAN (STP33) after ${pid.oemKey}")
                sendCommand("STP33", abortLinkOnIo = false)
                lastOemHeader = null
            }
        }
    }

    /**
     * Log a full OEM PID session summary at INFO level — intended to be called just
     * before clearing state on disconnect. Gives a single-glance view of which keys
     * produced values, which were NODATA-blacklisted, and which were never reached,
     * so one test session is enough to know what any vehicle actually supports.
     */
    private fun logOemSessionSummary() {
        val provider = oemProvider ?: return
        val allKeys = provider.pids.map { it.oemKey }.toSet()
        val got = oemValueCache.keys.toSet()
        val blacklisted = noDataCounts.entries
            .filter { (k, v) -> k.startsWith("OEM:") && v >= OEM_NO_DATA_SKIP_THRESHOLD }
            .map { it.key.removePrefix("OEM:") to it.value }
            .sortedBy { it.first }
        val partialNoData = noDataCounts.entries
            .filter { (k, v) -> k.startsWith("OEM:") && v in 1 until OEM_NO_DATA_SKIP_THRESHOLD }
            .map { it.key.removePrefix("OEM:") to it.value }
            .sortedBy { it.first }
        val neverPolled = allKeys - got - blacklisted.map { it.first }.toSet() -
            partialNoData.map { it.first }.toSet()
        val gotSummary = got.sorted().joinToString { k ->
            "$k=${oemValueCache[k]}"
        }
        val blackSummary = blacklisted.joinToString { "${it.first}(${it.second}x)" }
        val partialSummary = partialNoData.joinToString { "${it.first}(${it.second}x)" }
        val neverSummary = neverPolled.sorted().joinToString()
        Timber.tag(TAG).i(
            "OEM session summary provider=${provider.displayName} " +
            "sweeps=$sweepCount totalDids=${allKeys.size}\n" +
            "  GOT(${got.size}): $gotSummary\n" +
            "  BLACKLISTED(${blacklisted.size}): $blackSummary\n" +
            "  PARTIAL_NODATA(${partialNoData.size}): $partialSummary\n" +
            "  NEVER_POLLED(${neverPolled.size}): $neverSummary"
        )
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

    /**
     * Walk every Mode 06 MID the ECU advertises and return the per-test pass /
     * fail results. Mode 06 is the OBD-II window into the on-board monitors —
     * it tells the technician *why* a readiness monitor is incomplete, the
     * actual measured catalyst efficiency, the misfire counts per cylinder,
     * EGR flow tests, EVAP small-leak tests, etc. It's the diagnostic data the
     * ECU runs against itself and is invaluable for emissions failure root-cause.
     *
     * Implementation notes:
     *   1. Probe MIDs 0x00, 0x20, 0x40, 0x60, 0x80, 0xA0 to discover supported MIDs.
     *      Each probe returns a 32-bit bitmap; bit 0 of byte D of one probe indicates
     *      whether the next sector is itself supported, identical to the Mode 01
     *      capability scheme.
     *   2. For each supported MID, request `06 MID` and parse the 9-byte test slots.
     *   3. Total round-trip is bounded — most vehicles expose 5–15 MIDs, and we
     *      pause [pauseBetweenPids] between requests so the bus isn't flooded.
     *
     * On Mock mode, return a representative slate so the UI surfaces every kind
     * of pass/fail card without requiring a real ECU.
     */
    fun readMode06Monitors(): List<ObdProtocol.Mode06TestResult> {
        if (MockObdConfig.enabled) return mockMode06Results()
        if (_state.value != BtState.Connected) return emptyList()
        adapterLock.lock()
        try {
            val supportedMids = mutableSetOf<Int>()
            var probeNext = true
            for (probe in MODE06_SUPPORT_PROBES) {
                if (!probeNext) break
                val baseMidHex = probe.takeLast(2)
                val baseMid = baseMidHex.toIntOrNull(16) ?: break
                val raw = sendCommand(probe, timeoutMs = 2000, abortLinkOnIo = false) ?: break
                val found = ObdProtocol.parseSupportedMode06Mids(raw, probe)
                if (found.isEmpty() && supportedMids.isEmpty()) {
                    Timber.tag(TAG).w("Mode 06 discovery: $probe returned no data, aborting")
                    return emptyList()
                }
                supportedMids.addAll(found)
                probeNext = (baseMid + 0x20) in found
                pauseBetweenPids()
            }

            val results = mutableListOf<ObdProtocol.Mode06TestResult>()
            for (mid in supportedMids.sorted()) {
                if (mid in MODE06_SUPPORT_PROBE_MIDS) continue // skip the bitmap probes themselves
                val midHex = "%02X".format(mid)
                try {
                    val raw = sendCommand("06$midHex", timeoutMs = 2500, abortLinkOnIo = false) ?: continue
                    if (raw.contains("NO DATA", ignoreCase = true)) continue
                    results.addAll(ObdProtocol.parseMode06Result(raw, midHex))
                } catch (_: Exception) {
                    // Specific MID failed — keep walking the rest.
                }
                pauseBetweenPids()
            }
            Timber.tag(TAG).i(
                "Mode 06 read: ${supportedMids.size} MIDs supported, ${results.size} test results"
            )
            return results
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Mode 06 read failed")
            return emptyList()
        } finally {
            adapterLock.unlock()
        }
    }

    /** Mode 06 capability probes — same bitmap walk pattern as the Mode 01 probes. */
    private val MODE06_SUPPORT_PROBES = listOf(
        ObdProtocol.MODE06_SUPPORT_PROBE, "0620", "0640", "0660", "0680", "06A0",
    )
    /** MIDs reserved for the support bitmap probes themselves — never request as data. */
    private val MODE06_SUPPORT_PROBE_MIDS = setOf(0x00, 0x20, 0x40, 0x60, 0x80, 0xA0)

    /**
     * Sweep the 11-bit CAN address range looking for live ECUs and pull stored
     * DTCs from each one that answers. This is the "Vehicle Network" scan a
     * tech expects when a customer says "the truck has multiple lights on" —
     * standard OBD-II Mode 03 only reports codes from emissions-related ECUs,
     * but the BCM, ABS, SRS, HVAC, TPMS and ADAS modules all carry their own
     * fault tables that can drive customer complaints.
     *
     * Implementation:
     *   1. For each request CAN ID in 0x700..0x7FF (step 8 — UDS request IDs
     *      are 8 apart on most platforms) we set the header (`ATSH`) and send
     *      `3E 00` (TesterPresent). Any positive `7E` reply, or even just a
     *      mode-22 NRC, proves the module is on the bus.
     *   2. For each responsive module we then send Mode 03 and parse stored
     *      DTCs. Modules that don't speak emissions diagnostics simply return
     *      NO DATA — that's expected and not an error.
     *   3. The scan takes 5–10 seconds. The polling loop is paused via the
     *      shared [adapterLock] for the duration so live PIDs don't fight the
     *      sweep on the wire.
     *
     * The result list is also persisted onto [vehicleInfo] so the UI and
     * Leroy can read it without re-running the scan.
     */
    suspend fun scanNetworkModules(): List<EcuModule> = withContext(Dispatchers.IO) {
        if (MockObdConfig.enabled) {
            val mock = mockDiscoveredModules()
            _vehicleInfo.value = _vehicleInfo.value.copy(discoveredModules = mock)
            return@withContext mock
        }
        if (_state.value != BtState.Connected) return@withContext emptyList()

        val results = mutableListOf<EcuModule>()
        adapterLock.lock()
        try {
            // Reset to defaults at the end so the polling loop's saved header
            // expectations aren't disturbed by a half-completed sweep.
            sendCommand("ATSP0", timeoutMs = 1500, abortLinkOnIo = false)

            // Sweep 8-step CAN IDs in 0x700–0x7E7 (non-standard/body modules)
            // plus individual standard OBD-II request slots 0x7E0–0x7E7.
            // We intentionally skip 0x7E8–0x7FF — those are response addresses.
            // Probing them generates phantom duplicates because the module whose
            // request address is N responds to both N and N+8.
            val candidates = (0x700..0x7DF step 8).toList() +
                (0x7E0..0x7E7).toList()
            Timber.tag(TAG).i("scanNetworkModules — probing ${candidates.size} CAN IDs")

            for (addr in candidates) {
                val addrHex = "%03X".format(addr)
                // ATSH sets the request header; ATCRA filters which response
                // ID we listen for. UDS responses come back at request + 8 on
                // 11-bit (e.g. 7E0 → 7E8).
                sendCommand("ATSH$addrHex", timeoutMs = 800, abortLinkOnIo = false)
                sendCommand("ATCRA${"%03X".format(addr + 8)}", timeoutMs = 800, abortLinkOnIo = false)
                // 3E 00 — TesterPresent, sub-function "no positive response
                // suppressed". Modules that exist will reply 7E 00 (positive)
                // or with a mode-22 NRC. Either way they're alive.
                val raw = sendCommand("3E00", timeoutMs = 1200, abortLinkOnIo = false) ?: ""
                val cleaned = raw.replace(Regex("[\\s>\r\n\u0000]"), "").uppercase()
                val responded = cleaned.isNotEmpty() &&
                    !cleaned.contains("NODATA") &&
                    !cleaned.contains("CANERROR") &&
                    !cleaned.contains("BUSINIT")
                if (!responded) {
                    pauseBetweenPids()
                    continue
                }

                // Module exists — pull Mode 03 DTCs. Many non-engine modules
                // don't implement Mode 03; that returns NO DATA and we keep
                // dtcCodes empty for that module.
                val dtcRaw = sendCommand(ObdProtocol.DTC_REQUEST, timeoutMs = 2500, abortLinkOnIo = false) ?: ""
                val codes = if (dtcRaw.isNotBlank()) ObdProtocol.parseDtcs(dtcRaw) else emptyList()

                results += EcuModule(
                    address = addr,
                    displayName = ecuFriendlyName(addr),
                    responded = true,
                    dtcCodes = codes,
                )
                Timber.tag(TAG).i(
                    "scanNetworkModules — module 0x$addrHex (${ecuFriendlyName(addr)}) responded, ${codes.size} DTCs"
                )
                pauseBetweenPids()
            }

            // Restore the default header / receive-address so subsequent
            // polling sweeps target the engine ECU again.
            sendCommand("ATSH7DF", timeoutMs = 800, abortLinkOnIo = false)
            sendCommand("ATAR", timeoutMs = 800, abortLinkOnIo = false)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "scanNetworkModules failed")
        } finally {
            noDataCounts.clear()
            adapterLock.unlock()
        }

        val deduped = results
            .groupBy { it.displayName }
            .values
            .map { group -> group.maxByOrNull { it.dtcCodes.size } ?: group.first() }
            .sortedBy { it.address }

        _vehicleInfo.value = _vehicleInfo.value.copy(discoveredModules = deduped)
        Timber.tag(TAG).i("scanNetworkModules complete — ${results.size} raw, ${deduped.size} deduped modules")
        deduped
    }

    /**
     * Friendly label for a CAN request ID based on industry-standard ECU
     * address allocations. These hold for the vast majority of ISO 15765-4
     * vehicles; OEM-specific outliers (e.g. some VAG modules) will simply
     * show as "Module 0xNNN" until the operator updates the mapping.
     */
    private fun ecuFriendlyName(addr: Int): String = when (addr) {
        0x7E0 -> "Engine ECU"
        0x7E1 -> "Transmission"
        0x7E2 -> "Hybrid / EV Inverter"
        0x7E3 -> "Battery / Hybrid Battery"
        0x7E4 -> "ABS / Stability"
        0x7E5 -> "Steering / EPS"
        0x7E6 -> "Airbag / SRS"
        0x7E7 -> "Body / BCM"
        in 0x720..0x72F -> "TCM (extended)"
        in 0x740..0x74F -> "Body Control"
        in 0x750..0x75F -> "Climate / HVAC"
        in 0x760..0x76F -> "ABS / EBCM"
        in 0x770..0x77F -> "Airbag / SRS"
        in 0x780..0x78F -> "TPMS"
        in 0x790..0x79F -> "Instrument Cluster"
        in 0x7A0..0x7AF -> "Steering Angle"
        in 0x7B0..0x7BF -> "Power Steering"
        in 0x7C0..0x7CF -> "ADAS / Camera"
        else -> "Module ${"0x%03X".format(addr)}"
    }

    /** Mock module list so the Vehicle Network tab is testable without an ECU. */
    private fun mockDiscoveredModules(): List<EcuModule> = listOf(
        EcuModule(0x7E0, ecuFriendlyName(0x7E0), responded = true, dtcCodes = listOf("P0420", "P0171")),
        EcuModule(0x7E1, ecuFriendlyName(0x7E1), responded = true, dtcCodes = listOf("P0700", "P0741")),
        EcuModule(0x7E4, ecuFriendlyName(0x7E4), responded = true, dtcCodes = listOf("C0035")),
        EcuModule(0x740, ecuFriendlyName(0x740), responded = true, dtcCodes = emptyList()),
        EcuModule(0x750, ecuFriendlyName(0x750), responded = true, dtcCodes = listOf("B1450")),
        EcuModule(0x770, ecuFriendlyName(0x770), responded = true, dtcCodes = emptyList()),
        EcuModule(0x780, ecuFriendlyName(0x780), responded = true, dtcCodes = listOf("C0750")),
    )

    /**
     * Read Mode 05 O2 sensor monitoring test results.
     *
     * Mode 05 is the legacy pre-CAN O2 sensor test service. Each combination
     * of test ID (TID) and sensor number yields a single result (e.g. the
     * rich-to-lean switch time for B1S1). Many newer CAN-only vehicles fold
     * this data into Mode 06 instead, so an empty return is normal for
     * post-2008 vehicles.
     *
     * Steps:
     *   1. Probe TID 00 (`0500`) for the support bitmap.
     *   2. For each supported TID, iterate sensors 0x01..0x08 and request
     *      `05 TID SENSOR`. NO DATA means the combination is unsupported.
     *   3. Return a list of every successfully parsed result.
     */
    fun readMode05Results(): List<ObdProtocol.Mode05TestResult> {
        if (MockObdConfig.enabled) return mockMode05Results()
        if (_state.value != BtState.Connected) return emptyList()
        adapterLock.lock()
        try {
            val supportedTids = mutableSetOf<Int>()
            val raw = sendCommand(ObdProtocol.MODE05_SUPPORT_PROBE, timeoutMs = 2000, abortLinkOnIo = false) ?: ""
            supportedTids.addAll(ObdProtocol.parseSupportedMode05Tids(raw))
            if (supportedTids.isEmpty()) {
                Timber.tag(TAG).d("Mode 05: TID 00 returned no supported TIDs (expected on CAN-only vehicles)")
                return emptyList()
            }
            pauseBetweenPids()

            val results = mutableListOf<ObdProtocol.Mode05TestResult>()
            for (tid in supportedTids.sorted()) {
                if (tid == 0) continue
                for (sensor in ObdProtocol.MODE05_SENSOR_IDS) {
                    val tidHex = "%02X".format(tid)
                    val sensorHex = "%02X".format(sensor)
                    try {
                        val resp = sendCommand("05${tidHex}${sensorHex}", timeoutMs = 2000, abortLinkOnIo = false) ?: continue
                        if (resp.contains("NO DATA", ignoreCase = true)) continue
                        ObdProtocol.parseMode05Result(resp, tid, sensor)?.let { results.add(it) }
                    } catch (_: Exception) { }
                    pauseBetweenPids()
                }
            }
            Timber.tag(TAG).i("Mode 05 read: ${supportedTids.size} TIDs, ${results.size} results")
            return results
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Mode 05 read failed")
            return emptyList()
        } finally {
            adapterLock.unlock()
        }
    }

    /** Mock data for Mode 05 — covers a typical O2 sensor test set. */
    private fun mockMode05Results(): List<ObdProtocol.Mode05TestResult> = listOf(
        ObdProtocol.Mode05TestResult(0x01, 0x01, 0.120, "Rich-to-Lean Switch Time", "B1S1", "s"),
        ObdProtocol.Mode05TestResult(0x02, 0x01, 0.096, "Lean-to-Rich Switch Time", "B1S1", "s"),
        ObdProtocol.Mode05TestResult(0x01, 0x05, 0.132, "Rich-to-Lean Switch Time", "B2S1", "s"),
        ObdProtocol.Mode05TestResult(0x02, 0x05, 0.104, "Lean-to-Rich Switch Time", "B2S1", "s"),
        ObdProtocol.Mode05TestResult(0x03, 0x01, 0.200, "Low Voltage for Switch Time", "B1S1", "V"),
        ObdProtocol.Mode05TestResult(0x04, 0x01, 0.650, "High Voltage for Switch Time", "B1S1", "V"),
        ObdProtocol.Mode05TestResult(0x05, 0x01, 0.450, "Rich-to-Lean Switch Threshold", "B1S1", "V"),
    )

    // ── Mode 08 — Bi-directional controls ─────────────────────────────────

    /**
     * Discover which Mode 08 TIDs (test/control IDs) this ECU supports.
     * Returns the set of supported TID numbers, or empty if Mode 08 is
     * unsupported (common on many vehicles — only some domestics and
     * European platforms expose generic bi-directional controls).
     */
    fun getSupportedMode08Tids(): Set<Int> {
        if (MockObdConfig.enabled) return setOf(0x01, 0x03, 0x05)
        if (_state.value != BtState.Connected) return emptySet()
        adapterLock.lock()
        try {
            val raw = sendCommand(ObdProtocol.MODE08_SUPPORT_PROBE, timeoutMs = 2000, abortLinkOnIo = false) ?: ""
            return ObdProtocol.parseSupportedMode08Tids(raw)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Mode 08 support probe failed")
            return emptySet()
        } finally {
            adapterLock.unlock()
        }
    }

    /**
     * Send a Mode 08 bi-directional control command.
     *
     * Mode 08 actuates a single output component (EVAP purge, cooling fan,
     * A/C clutch, etc.) for a limited time. The ECU automatically de-energizes
     * the output after its internal safety timer expires (typically 5–30
     * seconds depending on OEM calibration).
     *
     * Gated by [BuildConfig.BIDIR_CONTROLS_ENABLED] to prevent accidental
     * release-build actuation before per-vehicle safety validation.
     *
     * @param tid  The test ID from [ObdProtocol.KNOWN_MODE08_TIDS].
     * @param data Optional 2-byte data payload for TIDs that require it
     *             (defaults to "0000" = standard activate).
     */
    fun sendMode08Command(tid: Int, data: String = "0000"): ObdProtocol.Mode08Result {
        if (!com.fullthrottlediag.app.BuildConfig.BIDIR_CONTROLS_ENABLED) {
            return ObdProtocol.Mode08Result.Error(tid, "Bi-directional controls are disabled in this build.")
        }
        if (MockObdConfig.enabled) {
            Timber.tag(TAG).i("Mode 08 mock — TID 0x${"%02X".format(tid)} accepted (simulated)")
            return ObdProtocol.Mode08Result.Accepted(tid, "48${"%02X".format(tid)}${data}")
        }
        if (_state.value != BtState.Connected) {
            return ObdProtocol.Mode08Result.Error(tid, "Not connected to the adapter.")
        }
        adapterLock.lock()
        try {
            val cmd = "08${"%02X".format(tid)}${data}"
            Timber.tag(TAG).i("Mode 08 command: $cmd")
            val raw = sendCommand(cmd, timeoutMs = 3000, abortLinkOnIo = false)
                ?: return ObdProtocol.Mode08Result.Error(tid, "No response from ECU.")
            val result = ObdProtocol.parseMode08Response(raw, tid)
            Timber.tag(TAG).i("Mode 08 result for TID 0x${"%02X".format(tid)}: $result")
            return result
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Mode 08 TID 0x${"%02X".format(tid)} failed")
            return ObdProtocol.Mode08Result.Error(tid, e.message ?: "Command failed")
        } finally {
            adapterLock.unlock()
        }
    }

    /** Mock Mode 06 result slate. Mirrors the kind of mix a real OBD scan returns
     *  so techs can validate the readiness screen UI — pass/fail badges, units,
     *  per-bank labels — before pairing with a vehicle. */
    private fun mockMode06Results(): List<ObdProtocol.Mode06TestResult> = listOf(
        ObdProtocol.Mode06TestResult(
            mid = 0x01, tid = 0x01, unitAndScalingId = 0x0A,
            value = 720.0, minLimit = 200.0, maxLimit = 900.0, pass = true,
            unitLabel = "mV", midLabel = "O2 Sensor Monitor B1S1", tidLabel = "Rich-to-Lean Switch Time",
        ),
        ObdProtocol.Mode06TestResult(
            mid = 0x02, tid = 0x07, unitAndScalingId = 0x10,
            value = 105.0, minLimit = 0.0, maxLimit = 200.0, pass = true,
            unitLabel = "ms", midLabel = "O2 Sensor Monitor B1S2", tidLabel = "Switch Time",
        ),
        ObdProtocol.Mode06TestResult(
            mid = 0x21, tid = 0x80, unitAndScalingId = 0x26,
            value = 0.71, minLimit = 0.10, maxLimit = 1.00, pass = true,
            unitLabel = "%", midLabel = "Catalyst Monitor Bank 1", tidLabel = "Catalyst Efficiency Index",
        ),
        ObdProtocol.Mode06TestResult(
            mid = 0x22, tid = 0x80, unitAndScalingId = 0x26,
            value = 0.06, minLimit = 0.10, maxLimit = 1.00, pass = false,
            unitLabel = "%", midLabel = "Catalyst Monitor Bank 2", tidLabel = "Catalyst Efficiency Index",
        ),
        ObdProtocol.Mode06TestResult(
            mid = 0x31, tid = 0x80, unitAndScalingId = 0x01,
            value = 4.0, minLimit = 0.0, maxLimit = 10.0, pass = true,
            unitLabel = "raw", midLabel = "EGR / VVT Monitor Bank 1", tidLabel = "Flow Test",
        ),
        ObdProtocol.Mode06TestResult(
            mid = 0x39, tid = 0x80, unitAndScalingId = 0x17,
            value = 0.40, minLimit = 0.00, maxLimit = 0.40, pass = true,
            unitLabel = "kPa", midLabel = "EVAP Monitor", tidLabel = "0.040\" Leak Pressure Decay",
        ),
        ObdProtocol.Mode06TestResult(
            mid = 0x43, tid = 0x80, unitAndScalingId = 0x24,
            value = 12.0, minLimit = 0.0, maxLimit = 200.0, pass = true,
            unitLabel = "mg/stroke", midLabel = "Misfire Monitor", tidLabel = "Misfire Count Sample",
        ),
        ObdProtocol.Mode06TestResult(
            mid = 0xA1, tid = 0x0B, unitAndScalingId = 0x01,
            value = 2.0, minLimit = 0.0, maxLimit = 5.0, pass = true,
            unitLabel = "count", midLabel = "Misfire Monitor — Cylinder 1 Data", tidLabel = "Last 200-Rev Misfires",
        ),
        ObdProtocol.Mode06TestResult(
            mid = 0xA3, tid = 0x0B, unitAndScalingId = 0x01,
            value = 14.0, minLimit = 0.0, maxLimit = 5.0, pass = false,
            unitLabel = "count", midLabel = "Misfire Monitor — Cylinder 3 Data", tidLabel = "Last 200-Rev Misfires",
        ),
    )

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        Timber.tag(TAG).i("disconnect requested (was ${_state.value})")
        logOemSessionSummary()
        oemPollLogger.endSession()
        userRequestedDisconnect = true
        pollJob?.cancel()
        closeStreams()
        _state.value = BtState.Disconnected
        _lastError.value = null
        _dtcResult.value = DtcReadResult()
        _vehicleInfo.value = VehicleInfo()
        _connectedAdapterAddress.value = null
        _connectedAdapterName.value = null
        _adapterModel.value = AdapterModel.Generic
        noDataCounts.clear()
        sweepCount = 0
        slowPidCache.clear()
        slowPidRawCache.clear()
        fastPidCache.clear()
        fastPidRawCache.clear()
        oemProvider = null
        oemValueCache.clear()
        oemPidCursor = 0
        lastOemHeader = null
        consecutiveOemNoData = 0
        lastOemInstallVin = null
        oemRejectedKeys.clear()
        probeJob?.cancel()
        graphPidKeys = emptySet()
        loggedUnsupportedPids.clear()
        refreshOemStatus()
        if (MockObdConfig.enabled) MockObdFrameSource.reset()
    }

    fun consumeUserRequestedDisconnect(): Boolean {
        val requested = userRequestedDisconnect
        userRequestedDisconnect = false
        return requested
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

    fun setGraphPidKeys(keys: Set<String>) {
        graphPidKeys = keys.toSet()
        Timber.tag(TAG).i("Graph PID priority updated: ${keys.sorted().joinToString(",").ifBlank { "none" }}")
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
     * Called on initial connect and periodically during polling so codes
     * that set/clear at any time are captured. Uses a longer timeout than
     * live PIDs because DTC responses can be multi-frame on older ECUs.
     */
    fun fetchDtcs() {
        adapterLock.lock()
        try {
            fun readMode(mode: String, label: String): List<String> {
                return try {
                    val raw = sendCommand(mode, timeoutMs = 5000, abortLinkOnIo = false) ?: ""
                    Timber.tag(TAG).d("DTC $label raw (${raw.length} chars): '${raw.take(300)}'")
                    val codes = ObdProtocol.parseDtcs(raw)
                    if (codes.isNotEmpty()) Timber.tag(TAG).i("DTC $label codes: $codes")
                    else Timber.tag(TAG).d("DTC $label: no codes parsed from raw")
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
     * Send Mode 04 to the ECU to clear stored DTCs, freeze frame data, and reset
     * readiness monitors. This is what every other shop scanner calls "Erase Codes".
     *
     * Important caveats the technician should already know but the UI surfaces:
     *  - The fault must actually be repaired first; clearing without a fix just
     *    hides the MIL until the monitor re-runs and the code returns.
     *  - Permanent DTCs (Mode 0A) cannot be cleared by Mode 04 — the ECU will
     *    only drop them once its internal monitor confirms the fault is gone.
     *  - Some control modules require key-on / engine-off; this implementation
     *    just sends the command and reports the ECU's positive (44) or negative
     *    (7F 04 xx) acknowledgement back to the caller.
     *
     * Returns [ClearDtcResult] so the UI can show success / failure and re-run
     * [fetchDtcs] to confirm the active list is now empty (or not).
     */
    suspend fun clearDtcs(): ClearDtcResult = withContext(Dispatchers.IO) {
        if (MockObdConfig.enabled) {
            _dtcResult.value = DtcReadResult()
            Timber.tag(TAG).i("Mock clearDtcs — DTC list cleared")
            return@withContext ClearDtcResult.Success
        }
        if (_state.value != BtState.Connected) {
            return@withContext ClearDtcResult.Failure("Adapter not connected")
        }
        adapterLock.lock()
        try {
            val raw = sendCommand(ObdProtocol.DTC_CLEAR, timeoutMs = 5000, abortLinkOnIo = false)
                ?.trim()
            Timber.tag(TAG).i("Mode 04 clear raw response: '${raw?.take(120)}'")
            if (raw.isNullOrBlank()) {
                return@withContext ClearDtcResult.Failure("No response from ECU")
            }
            val compact = raw.replace(Regex("[\\s>\r\n\u0000]"), "").uppercase()
            // Positive ACK: SID + 0x40 = 0x44. Negative: 7F 04 NRC.
            val isPositive = compact.contains("44")
            val isNegative = compact.contains("7F04")
            val isNoData = compact.contains("NODATA") ||
                compact.contains("UNABLE") || compact.contains("ERROR")
            val result = when {
                isPositive && !isNegative -> ClearDtcResult.Success
                isNegative -> ClearDtcResult.Failure(
                    "ECU rejected the clear request (negative response 7F 04). " +
                        "Some modules require key-on / engine-off."
                )
                isNoData -> ClearDtcResult.Failure(
                    "Adapter reported NO DATA — try again with the ignition on."
                )
                else -> ClearDtcResult.Failure("Unexpected ECU reply: ${raw.take(80)}")
            }
            if (result is ClearDtcResult.Success) {
                _dtcResult.value = DtcReadResult()
                noDataCounts.clear()
            }
            result
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "clearDtcs failed")
            ClearDtcResult.Failure(e.message ?: "Unknown error")
        } finally {
            adapterLock.unlock()
        }
    }

    /**
     * Read OBD2 Mode 02 freeze frame data — sensor values captured when the
     * DTC set. Returns a map of PID names to values; best-effort and returns an
     * empty map on failure.
     *
     * The frame is walked dynamically against the discovered Mode 01 supported
     * PID set so we capture every sensor the ECU has a frozen value for —
     * historically this only read 16 hardcoded PIDs which left technicians
     * blind to fuel-rail / wideband / catalyst / torque values that often
     * tell the actual fault story. When discovery hasn't run (e.g. the user
     * cleared the link mid-poll) we fall back to the legacy core block so a
     * partial freeze frame is still better than none.
     */
    fun readFreezeFrame(): Map<String, Double> {
        if (MockObdConfig.enabled) {
            return mapOf(
                "rpm" to 780.0, "coolant_temp" to 195.0, "speed" to 0.0,
                "engine_load" to 32.5, "throttle" to 14.0, "intake_temp" to 88.0,
                "maf" to 4.2, "stft_bank1" to -3.1, "ltft_bank1" to 5.4,
                "voltage" to 14.1, "fuel_rail_abs" to 4500.0, "boost_actual" to 38.0,
                "abs_load" to 41.2, "timing" to 11.5, "o2_b1s1" to 0.78,
            )
        }
        if (_state.value != BtState.Connected) return emptyMap()
        adapterLock.lock()
        try {
            val supported = supportedPids
            val result = mutableMapOf<String, Double>()

            FREEZE_FRAME_TABLE.forEach { entry ->
                if (supported.isNotEmpty() && entry.pidNum !in supported) return@forEach
                try {
                    val raw = sendCommand("02${entry.pidHex}", timeoutMs = 2000, abortLinkOnIo = false)
                        ?: return@forEach
                    if (raw.contains("NO DATA", ignoreCase = true)) return@forEach
                    val mode01Form = ObdProtocol.freezeFrameToMode01(raw, entry.pidHex)
                    entry.parser(mode01Form)?.let { result[entry.name] = it }
                } catch (_: Exception) {
                    // PID didn't respond — that's normal for many ECUs in freeze frame, keep going.
                }
                pauseBetweenPids()
            }

            Timber.tag(TAG).i(
                "Freeze frame read: ${result.size}/${FREEZE_FRAME_TABLE.size} PIDs captured " +
                    "(supported set=${supported.size})"
            )
            return result
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Freeze frame read failed")
            return emptyMap()
        } finally {
            adapterLock.unlock()
        }
    }

    /**
     * Single freeze-frame PID slot. Each entry maps a Mode 01 PID to a stable
     * snake_case key (consumed by [LeroyViewModel] / Leroy chat) plus the
     * parser used after rewriting the Mode 02 response into Mode 01 shape.
     */
    private data class FreezeFrameSlot(
        val pidHex: String,
        val name: String,
        val parser: (String) -> Double?,
    ) {
        val pidNum: Int = pidHex.toInt(16)
    }

    /**
     * Comprehensive freeze frame coverage — every PID we have a Mode 01 parser
     * for that returns a single Double. Multi-value PIDs (boost, wideband O2)
     * are fanned out into their own keys (`_commanded` / `_actual`,
     * `_lambda` / `_voltage`). Order roughly mirrors the live-data poll loop
     * so the captured frame reads top-to-bottom in diagnostic priority.
     */
    private val FREEZE_FRAME_TABLE: List<FreezeFrameSlot> = listOf(
        FreezeFrameSlot("04", "engine_load", ObdProtocol::parseEngineLoad),
        FreezeFrameSlot("05", "coolant_temp", ObdProtocol::parseCoolantTemp),
        FreezeFrameSlot("06", "stft_bank1", ObdProtocol::parseFuelTrim),
        FreezeFrameSlot("07", "ltft_bank1") { ObdProtocol.parseFuelTrimPid(it, "07") },
        FreezeFrameSlot("08", "stft_bank2") { ObdProtocol.parseFuelTrimPid(it, "08") },
        FreezeFrameSlot("09", "ltft_bank2") { ObdProtocol.parseFuelTrimPid(it, "09") },
        FreezeFrameSlot("0A", "fuel_pressure_gauge", ObdProtocol::parseFuelGaugePressure),
        FreezeFrameSlot("0B", "map", ObdProtocol::parseFuelPressure),
        FreezeFrameSlot("0C", "rpm", ObdProtocol::parseRpm),
        FreezeFrameSlot("0D", "speed", ObdProtocol::parseSpeed),
        FreezeFrameSlot("0E", "timing", ObdProtocol::parseTimingAdvance),
        FreezeFrameSlot("0F", "intake_temp", ObdProtocol::parseIntakeTemp),
        FreezeFrameSlot("10", "maf", ObdProtocol::parseMafRate),
        FreezeFrameSlot("11", "throttle", ObdProtocol::parseThrottlePos),
        FreezeFrameSlot("14", "o2_b1s1", ObdProtocol::parseO2Voltage),
        FreezeFrameSlot("15", "o2_b1s2", ObdProtocol::parseO2DownstreamB1S2),
        FreezeFrameSlot("18", "o2_b2s1", ObdProtocol::parseO2UpstreamB2S1),
        FreezeFrameSlot("19", "o2_b2s2", ObdProtocol::parseO2DownstreamB2S2),
        FreezeFrameSlot("1F", "run_time", ObdProtocol::parseRunTime),
        FreezeFrameSlot("21", "distance_with_mil", ObdProtocol::parseDistanceWithMil),
        FreezeFrameSlot("22", "fuel_rail_press_vac", ObdProtocol::parseFuelRailPressureVacuum),
        FreezeFrameSlot("23", "fuel_rail_gauge", ObdProtocol::parseFuelRailGaugePressure),
        FreezeFrameSlot("24", "wb_o2_1_lambda") {
            ObdProtocol.parseWidebandVolt(it, "24")?.lambda
        },
        FreezeFrameSlot("25", "wb_o2_2_lambda") {
            ObdProtocol.parseWidebandVolt(it, "25")?.lambda
        },
        FreezeFrameSlot("2C", "commanded_egr", ObdProtocol::parseCommandedEgr),
        FreezeFrameSlot("2D", "egr_error", ObdProtocol::parseEgrError),
        FreezeFrameSlot("2E", "commanded_purge", ObdProtocol::parseCommandedPurge),
        FreezeFrameSlot("2F", "fuel_level", ObdProtocol::parseFuelLevel),
        FreezeFrameSlot("31", "distance_since_clear", ObdProtocol::parseDistanceSinceCleared),
        FreezeFrameSlot("32", "evap_pressure", ObdProtocol::parseEvapVaporPressure),
        FreezeFrameSlot("33", "barometric", ObdProtocol::parseBarometric),
        FreezeFrameSlot("3C", "cat_temp_b1s1") { ObdProtocol.parseCatalystTemp(it, "3C") },
        FreezeFrameSlot("3D", "cat_temp_b2s1") { ObdProtocol.parseCatalystTemp(it, "3D") },
        FreezeFrameSlot("3E", "cat_temp_b1s2") { ObdProtocol.parseCatalystTemp(it, "3E") },
        FreezeFrameSlot("3F", "cat_temp_b2s2") { ObdProtocol.parseCatalystTemp(it, "3F") },
        FreezeFrameSlot("42", "voltage", ObdProtocol::parseVoltage),
        FreezeFrameSlot("43", "abs_load", ObdProtocol::parseAbsoluteLoad),
        FreezeFrameSlot("44", "commanded_afr") {
            ObdProtocol.parseCommandedEquivRatio(it)?.let { lambda -> lambda * 14.7 }
        },
        FreezeFrameSlot("45", "relative_throttle", ObdProtocol::parseRelativeThrottle),
        FreezeFrameSlot("46", "ambient_temp", ObdProtocol::parseAmbientTemp),
        FreezeFrameSlot("47", "abs_throttle_b", ObdProtocol::parseAbsoluteThrottleB),
        FreezeFrameSlot("48", "abs_throttle_c", ObdProtocol::parseAbsoluteThrottleC),
        FreezeFrameSlot("49", "accel_pedal", ObdProtocol::parseAccelPedal),
        FreezeFrameSlot("4A", "accel_pedal_d", ObdProtocol::parseAccelPedalD),
        FreezeFrameSlot("4B", "accel_pedal_f", ObdProtocol::parseAccelPedalF),
        FreezeFrameSlot("4C", "commanded_throttle", ObdProtocol::parseCommandedThrottleActuator),
        FreezeFrameSlot("4D", "time_run_with_mil", ObdProtocol::parseTimeRunWithMil),
        FreezeFrameSlot("4E", "time_since_codes_cleared", ObdProtocol::parseTimeSinceCodesCleared),
        FreezeFrameSlot("52", "ethanol_pct", ObdProtocol::parseEthanolPct),
        FreezeFrameSlot("55", "stft_secondary_b1") { ObdProtocol.parseFuelTrimPid(it, "55") },
        FreezeFrameSlot("56", "ltft_secondary_b1") { ObdProtocol.parseFuelTrimPid(it, "56") },
        FreezeFrameSlot("57", "stft_secondary_b2") { ObdProtocol.parseFuelTrimPid(it, "57") },
        FreezeFrameSlot("58", "ltft_secondary_b2") { ObdProtocol.parseFuelTrimPid(it, "58") },
        FreezeFrameSlot("59", "fuel_rail_abs", ObdProtocol::parseFuelRailAbsPressure),
        FreezeFrameSlot("5A", "relative_accel_pedal", ObdProtocol::parseAccelPedal),
        FreezeFrameSlot("5B", "hybrid_battery_life", ObdProtocol::parseHybridBatteryLife),
        FreezeFrameSlot("5C", "oil_temp", ObdProtocol::parseOilTemp),
        FreezeFrameSlot("5D", "fuel_injection_timing", ObdProtocol::parseFuelInjectionTiming),
        FreezeFrameSlot("5E", "fuel_rate", ObdProtocol::parseFuelRate),
        FreezeFrameSlot("61", "driver_demand_torque", ObdProtocol::parseDriverDemandTorque),
        FreezeFrameSlot("62", "actual_torque", ObdProtocol::parseActualTorque),
        FreezeFrameSlot("63", "reference_torque", ObdProtocol::parseReferenceTorque),
        FreezeFrameSlot("70", "boost_commanded") {
            ObdProtocol.parseBoostPressure(it)?.first
        },
        FreezeFrameSlot("70", "boost_actual") {
            ObdProtocol.parseBoostPressure(it)?.second
        },
        FreezeFrameSlot("72", "wastegate", ObdProtocol::parseWastegateControl),
        FreezeFrameSlot("73", "exhaust_pressure", ObdProtocol::parseExhaustPressure),
        FreezeFrameSlot("74", "turbo_rpm", ObdProtocol::parseTurboRpm),
        FreezeFrameSlot("77", "cac_temp", ObdProtocol::parseCacTemp),
        FreezeFrameSlot("78", "egt_b1") { ObdProtocol.parseExhaustTemp(it, "78") },
        FreezeFrameSlot("79", "egt_b2") { ObdProtocol.parseExhaustTemp(it, "79") },
        FreezeFrameSlot("7C", "dpf_temp", ObdProtocol::parseDpfTemp),
        FreezeFrameSlot("9A", "hybrid_battery_voltage", ObdProtocol::parseHybridBatteryVoltage),
        FreezeFrameSlot("9B", "diesel_exhaust_fluid", ObdProtocol::parseDef),
        FreezeFrameSlot("A6", "odometer", ObdProtocol::parseOdometer),
    )

    private fun initElm327() {
        ObdProtocol.INIT_COMMANDS.forEach { cmd ->
            try {
                val timeout = if (cmd == "ATZ") CMD_TIMEOUT_ATZ else CMD_TIMEOUT
                sendCommand(cmd, timeoutMs = timeout, abortLinkOnIo = false)
                if (cmd == "ATZ") Thread.sleep(800) else Thread.sleep(60)
            } catch (_: Exception) {}
        }
    }

    /**
     * Discover every Mode 01 PID the ECU supports by walking the standard
     * bitmap probe chain (PID 00 → 20 → 40 → … → C0). Each probe returns a
     * 32-bit mask; bit 7 of byte A of the response to PID 00 indicates whether
     * the next sector probe (PID 20) is itself supported, so we short-circuit
     * when support runs out. Results are cached into [_vehicleInfo].
     *
     * This gate is what lets us request every PID we have a parser for without
     * hammering unsupported ones — on a typical 2012+ vehicle this probe runs
     * in under 600ms and saves ~2s per poll sweep versus probing blindly.
     */
    private fun discoverSupportedPids() {
        adapterLock.lock()
        try {
            val supported = mutableSetOf<Int>()
            var probeNext = true
            for (probe in ObdProtocol.SUPPORT_PROBE_PIDS) {
                if (!probeNext) break
                val basePidHex = probe.takeLast(2)
                val basePid = basePidHex.toIntOrNull(16) ?: break
                val nextSectorPid = basePid + 0x20
                var raw = sendCommandInternal(probe, abortLinkOnIo = false)
                if (raw == null || raw.contains("SEARCHING", ignoreCase = true)) {
                    // ECU hasn't settled yet — wait and retry once before giving up
                    Timber.tag(TAG).w("PID discovery: $probe first attempt returned '${raw?.trim()}' — waiting 600ms and retrying")
                    Thread.sleep(600)
                    raw = sendCommandInternal(probe, abortLinkOnIo = false)
                    Timber.tag(TAG).i("PID discovery: $probe retry → '${raw?.trim() ?: "null"}'")
                }
                if (raw == null) break
                val found = ObdProtocol.parseSupportedPids(raw, probe)
                if (found.isEmpty() && supported.isEmpty()) {
                    // Completely unsupported — bail with an empty set so poll falls back to unconditional polling.
                    Timber.tag(TAG).w("PID discovery: $probe returned no data; falling back to legacy poll list")
                    break
                }
                supported.addAll(found)
                probeNext = nextSectorPid in found
                pauseBetweenPids()
            }

            // Also probe Mode 09 support so VIN / CalID / CVN / ECU-name reads only fire when the bus
            // actually exposes them (some heavy-duty ECUs don't implement Mode 09 at all).
            val mode09Raw = sendCommandInternal(ObdProtocol.MODE09_SUPPORT_PROBE, abortLinkOnIo = false)
            val mode09Set = if (mode09Raw != null) ObdProtocol.parseMode09SupportedPids(mode09Raw) else emptySet()

            _vehicleInfo.value = _vehicleInfo.value.copy(
                supportedMode01Pids = supported,
                supportedMode09Pids = mode09Set,
            )
            Timber.tag(TAG).i("PID discovery complete — ${supported.size} Mode01 PIDs, ${mode09Set.size} Mode09 PIDs")
        } finally {
            adapterLock.unlock()
        }
    }

    /**
     * One-shot read of static vehicle-identifying info after discovery. Calls are
     * individually guarded by Mode 09 support + Mode 01 PID support so vehicles
     * without CalID / CVN / fuel-type reads don't emit protocol noise.
     */
    private fun readVehicleInfo() {
        adapterLock.lock()
        try {
            val mode09 = _vehicleInfo.value.supportedMode09Pids
            val mode01 = _vehicleInfo.value.supportedMode01Pids
            var info = _vehicleInfo.value

            fun readOptional(cmd: String, label: String, block: (String) -> Unit) {
                try {
                    val raw = sendCommandInternal(cmd, timeoutMs = 3500, abortLinkOnIo = false) ?: return
                    if (raw.contains("NO DATA", ignoreCase = true)) return
                    block(raw)
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "vehicleInfo read failed: $label")
                }
            }

            // VIN — retry when ELM returns STOPPED/SEARCHING before Mode 09 is ready (field logcat).
            if (mode09.isEmpty() || 0x02 in mode09) {
                for (attempt in 0 until 5) {
                    try {
                        val raw = sendCommandInternal(ObdProtocol.VIN_REQUEST, timeoutMs = 5000, abortLinkOnIo = false)
                        if (raw == null) {
                            Timber.tag(TAG).w("VIN read attempt ${attempt + 1}: no adapter response")
                            Thread.sleep((400 + attempt * 350).toLong())
                            continue
                        }
                        val compact = raw.replace(Regex("[\\s>\r\n]"), "").uppercase()
                        val noiseOnly = compact == "STOPPED" ||
                            compact.startsWith("SEARCHING") ||
                            compact.isEmpty()
                        val vin = ObdProtocol.parseVin(raw)
                        if (vin != null) {
                            Timber.tag(TAG).i("VIN decoded handshake attempt ${attempt + 1}: $vin")
                            info = info.copy(vin = vin)
                            installOemProviderForVin(vin)
                            break
                        }
                        if (noiseOnly) {
                            Timber.tag(TAG).w(
                                "VIN attempt ${attempt + 1}: ECU not ready (${raw.take(120).trim()}) — retry"
                            )
                            Thread.sleep((500 + attempt * 400).toLong())
                            continue
                        }
                        Timber.tag(TAG).w(
                            "parseVin returned null — raw='${raw.take(220)}'"
                        )
                        break
                    } catch (e: Exception) {
                        Timber.tag(TAG).w(e, "vehicleInfo VIN read attempt ${attempt + 1} failed")
                        Thread.sleep((300 + attempt * 200).toLong())
                    }
                }
                if (info.vin.isNullOrBlank()) {
                    Timber.tag(TAG).w(
                        "VIN not decoded after handshake retries — OEM WMI unknown (installing null provider)"
                    )
                    installOemProviderForVin(null)
                }
            } else {
                Timber.tag(TAG).w(
                    "VIN read skipped — Mode09 support bitmap omits PID 0x02 (mode09=$mode09)"
                )
            }
            if (0x04 in mode09) {
                readOptional(ObdProtocol.CALID_REQUEST, "CalID") { raw ->
                    val ids = ObdProtocol.parseCalibrationIds(raw)
                    if (ids.isNotEmpty()) info = info.copy(calibrationIds = ids)
                }
            }
            if (0x06 in mode09) {
                readOptional(ObdProtocol.CVN_REQUEST, "CVN") { raw ->
                    val cvns = ObdProtocol.parseCalibrationVerificationNumbers(raw)
                    if (cvns.isNotEmpty()) info = info.copy(calibrationVerificationNumbers = cvns)
                }
            }
            if (0x0A in mode09) {
                readOptional(ObdProtocol.ECU_NAME_REQUEST, "ECU Name") { raw ->
                    ObdProtocol.parseEcuName(raw)?.let { info = info.copy(ecuName = it) }
                }
            }

            if (mode01.isEmpty() || 0x1C in mode01) {
                readOptional("011C", "OBD Standard") { raw ->
                    ObdProtocol.parseObdStandard(raw)?.let { info = info.copy(obdStandard = it) }
                }
            }
            if (0x51 in mode01) {
                readOptional("0151", "Fuel Type") { raw ->
                    ObdProtocol.parseFuelType(raw)?.let { info = info.copy(fuelType = it) }
                }
            }
            if (0x5F in mode01) {
                readOptional("015F", "Emission Req") { raw ->
                    ObdProtocol.parseEmissionRequirements(raw)?.let { info = info.copy(emissionRequirements = it) }
                }
            }
            if (0x63 in mode01) {
                readOptional("0163", "Reference Torque") { raw ->
                    ObdProtocol.parseReferenceTorque(raw)?.let { info = info.copy(engineReferenceTorque = it) }
                }
            }
            if (0x4F in mode01) {
                readOptional("014F", "Max Sensor Values") { raw ->
                    ObdProtocol.parseMaxSensorValues(raw)?.let { maxVals ->
                        info = info.copy(
                            maxEquivalenceRatio = maxVals.maxEquivRatio,
                            maxO2Voltage = maxVals.maxO2Voltage,
                            maxO2Current = maxVals.maxO2Current,
                            maxIntakeMapPressure = maxVals.maxMapPressure,
                        )
                    }
                }
            }
            if (0x50 in mode01) {
                readOptional("0150", "Max MAF Rate") { raw ->
                    ObdProtocol.parseMaxMafRate(raw)?.let { info = info.copy(maxMafRate = it) }
                }
            }
            _vehicleInfo.value = info
            Timber.tag(TAG).i(
                "vehicleInfo — vin=${info.vin?.takeLast(6)} fuel=${info.fuelType} obd=${info.obdStandard} " +
                    "calId=${info.calibrationIds.size} cvn=${info.calibrationVerificationNumbers.size}"
            )
        } finally {
            adapterLock.unlock()
        }
    }

    private var connectStartMs: Long = 0L

    private fun startMockPolling() {
        // For mock mode, inject a Ford provider so OEM Enhanced tiles are visible.
        // This gives the full OEM tile set without hitting real UDS commands.
        if (oemProvider == null) {
            oemProvider = com.fullthrottlediag.app.core.bt.oem.FordEnhancedProvider
            refreshOemStatus()
            Timber.tag(TAG).i("MOCK — injected Ford OEM provider for UI preview")
        }
        pollJob?.cancel()
        pollJob = scope.launch {
            var firstFrame = true
            while (_state.value == BtState.Connected && MockObdConfig.enabled) {
                val frame = MockObdFrameSource.nextFrame()
                if (firstFrame) {
                    firstFrame = false
                    Timber.tag(TAG).i("MOCK first frame — rpm=${frame.rpm} coolant=${frame.coolantTemp}")
                }
                _frameFlow.emit(frame)
                delay(800L)
            }
            // Exited because mock was disabled at runtime — reset state so the
            // workflow knows the "connection" is gone and stops accepting frames.
            if (_state.value == BtState.Connected) {
                Timber.tag(TAG).i("Mock mode disabled at runtime — resetting to Disconnected")
                _state.value = BtState.Disconnected
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            var firstFrame = true
            while (_state.value == BtState.Connected) {
                // Yield the adapter to the capability probe — it holds adapterLock
                // per-DID and needs low-contention access to produce accurate results.
                // While probing, skip Mode 01 sweeps entirely so the probe isn't
                // starved waiting 4-5 seconds between each DID request.
                if (_oemStatus.value.probing) {
                    delay(200)
                    continue
                }

                // Periodic DTC re-scan so codes that set after initial connect are picked up
                if (sweepCount > 0 && sweepCount % DTC_RESCAN_INTERVAL == 0) {
                    try { fetchDtcs() } catch (e: Exception) {
                        Timber.tag(TAG).w(e, "periodic DTC rescan failed")
                    }
                }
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
        val isOem = cmd.startsWith("OEM:")
        val threshold = if (isOem) OEM_NO_DATA_SKIP_THRESHOLD else NO_DATA_SKIP_THRESHOLD
        if (count < threshold) return false
        val recheck = if (isOem) OEM_RECHECK_INTERVAL else RECHECK_INTERVAL
        return sweepCount % recheck != 0
    }

    private fun recordNoData(cmd: String, raw: String?) {
        if (raw != null && raw.contains("SEARCHING", ignoreCase = true)) {
            // Adapter lost protocol lock mid-session — don't penalise the PID;
            // flag the sweep so pollFrame can re-send ATSP0 after all PIDs finish.
            searchingDetectedThisSweep = true
            Timber.tag(TAG).w("SEARCHING detected in response for $cmd — protocol lock lost, will recover after sweep")
            return
        }
        val isNoData = raw == null || raw.contains("NO DATA", ignoreCase = true) ||
            raw.contains("UNABLE", ignoreCase = true) || raw.contains("ERROR", ignoreCase = true)
        if (isNoData) {
            noDataCounts[cmd] = (noDataCounts[cmd] ?: 0) + 1
        } else {
            noDataCounts.remove(cmd)
        }
    }

    private fun logPidFailure(pid: String, raw: String?) {
        val reason = when {
            raw == null -> "transport failure (null response)"
            raw.contains("NO DATA", ignoreCase = true) -> "request timeout / ECU NO DATA"
            raw.contains("UNABLE", ignoreCase = true) || raw.contains("ERROR", ignoreCase = true) ->
                "transport/adapter failure"
            else -> "parse failure raw='${raw.replace("\r", " ").replace("\n", " ").trim().take(80)}'"
        }
        Timber.tag(TAG).d("PID 0x$pid: $reason")
    }

    /** Capability check used by [pollFrame]. When the discovered set is empty (discovery
     *  failed or returned nothing) we fall back to allowing every request so the legacy
     *  poll behaviour still works.
     *
     *  Logs the first time each PID is rejected so techs can see in Loki exactly which
     *  PIDs the ECU declined to support — invaluable when "throttle isn't reading"
     *  turns out to be 0x11 missing from the ECU's supported bitmap. */
    private val loggedUnsupportedPids = mutableSetOf<Int>()
    private fun isPidSupported(pidHex: String): Boolean {
        val supported = supportedPids
        if (supported.isEmpty()) return true
        val pid = pidHex.toIntOrNull(16) ?: return true
        val ok = pid in supported
        if (!ok && loggedUnsupportedPids.add(pid)) {
            Timber.tag(TAG).i("PID 0x%02X (%s) NOT in supported bitmap — skipped".format(pid, pidHex))
        }
        return ok
    }

    private fun pollFrame(): ObdFrame? {
        adapterLock.lock()
        try {
        val frameStart = System.currentTimeMillis()
        sweepCount++
        searchingDetectedThisSweep = false
        return try {
            if (_state.value != BtState.Connected) return null
            val graphPidHexes = graphPidKeys.mapNotNull { GRAPH_PID_KEY_TO_MODE01_HEX[it] }.toSet()
            if (sweepCount == 1 && graphPidHexes.isEmpty()) {
                Timber.tag(TAG).w("sweep=1 graphPidKeys is EMPTY — live-data screen has not subscribed any PIDs")
            }
            fun isGraphPid(pid: String): Boolean = pid.uppercase() in graphPidHexes
            val successPids = linkedSetOf<String>()
            val nullPids = linkedSetOf<String>()
            val skippedPids = linkedSetOf<String>()

            fun poll(pid: String, parser: (String) -> Double?): Double? {
                if (!isPidSupported(pid)) {
                    skippedPids.add(pid)
                    return null
                }
                val cmd = "01$pid"
                if (shouldSkip(cmd)) {
                    skippedPids.add(pid)
                    if (isGraphPid(pid)) {
                        Timber.tag(TAG).w("Graph PID 0x$pid auto-skipped — returning cached value")
                    }
                    return fastPidCache[pid]
                }
                val raw = sendCommand(cmd, abortLinkOnIo = true)
                recordNoData(cmd, raw)
                val v = raw?.let(parser)
                if (v != null) {
                    successPids.add(pid)
                    fastPidCache[pid] = v
                } else {
                    nullPids.add(pid)
                    logPidFailure(pid, raw)
                }
                pauseBetweenPids()
                return v ?: fastPidCache[pid]
            }

            fun pollRaw(pid: String): String? {
                if (!isPidSupported(pid)) {
                    skippedPids.add(pid)
                    return null
                }
                val cmd = "01$pid"
                if (shouldSkip(cmd)) {
                    skippedPids.add(pid)
                    if (isGraphPid(pid)) {
                        Timber.tag(TAG).w("Graph PID 0x$pid (raw) auto-skipped — returning cached value")
                    }
                    return fastPidRawCache[pid]
                }
                val raw = sendCommand(cmd, abortLinkOnIo = true)
                recordNoData(cmd, raw)
                if (raw != null) {
                    successPids.add(pid)
                    fastPidRawCache[pid] = raw
                } else {
                    nullPids.add(pid)
                    logPidFailure(pid, raw)
                }
                pauseBetweenPids()
                return raw ?: fastPidRawCache[pid]
            }

            // Are we on a sweep that should physically poll slow-tier PIDs?
            // Always true on the very first sweep so the cache primes immediately
            // (otherwise the UI would show null for slow PIDs for ~3 sweeps after
            // connect).
            val pollSlowTier = sweepCount == 1 || (sweepCount % SLOW_TIER_EVERY == 0)

            fun slowPoll(pid: String, parser: (String) -> Double?): Double? {
                val cmd = "01$pid"
                if (!pollSlowTier) {
                    if (shouldSkip(cmd)) {
                        skippedPids.add(pid)
                        return slowPidCache[pid]
                    }
                    return slowPidCache[pid]
                }
                val v = poll(pid, parser)
                if (v != null) slowPidCache[pid] = v
                return v ?: slowPidCache[pid]
            }

            fun slowPollRaw(pid: String): String? {
                val cmd = "01$pid"
                if (!pollSlowTier) {
                    if (shouldSkip(cmd)) {
                        skippedPids.add(pid)
                        return slowPidRawCache[pid]
                    }
                    return slowPidRawCache[pid]
                }
                val raw = pollRaw(pid)
                if (raw != null) slowPidRawCache[pid] = raw
                return raw ?: slowPidRawCache[pid]
            }

            fun priorityPoll(pid: String, parser: (String) -> Double?): Double? =
                if (isGraphPid(pid)) poll(pid, parser) else slowPoll(pid, parser)

            fun priorityPollRaw(pid: String): String? =
                if (isGraphPid(pid)) pollRaw(pid) else slowPollRaw(pid)

            fun slowPollCatalystTemp(pid: String): Double? {
                val raw = slowPollRaw(pid) ?: return null
                val tempC = ObdProtocol.parseCatalystTemp(raw, pid) ?: return null
                Timber.tag(TAG).d(
                    "CAT temp PID 0x$pid raw=${raw.take(80)} tempC=$tempC tempF=${tempC * 9.0 / 5.0 + 32.0}",
                )
                return tempC
            }

            // ── Core engine block — FAST tier (engine load, RPM, speed,
            //    timing, MAF, throttle) drives the live-data UI cadence.
            val engineLoad  = priorityPoll("04", ObdProtocol::parseEngineLoad)
            val coolantTemp = slowPoll("05", ObdProtocol::parseCoolantTemp)
            val fuelTrim    = slowPoll("06", ObdProtocol::parseFuelTrim)
            val ltftBank1   = slowPoll("07") { ObdProtocol.parseFuelTrimPid(it, "07") }
            val stftBank2   = slowPoll("08") { ObdProtocol.parseFuelTrimPid(it, "08") }
            val ltftBank2   = slowPoll("09") { ObdProtocol.parseFuelTrimPid(it, "09") }
            val fuelGauge   = slowPoll("0A", ObdProtocol::parseFuelGaugePressure)
            val fuelPressure = priorityPoll("0B", ObdProtocol::parseFuelPressure)
            val rpm         = priorityPoll("0C", ObdProtocol::parseRpm)
            val speed       = priorityPoll("0D", ObdProtocol::parseSpeed)
            val timingAdv   = priorityPoll("0E", ObdProtocol::parseTimingAdvance)
            val intakeTemp  = slowPoll("0F", ObdProtocol::parseIntakeTemp)
            val mafRate     = priorityPoll("10", ObdProtocol::parseMafRate)
            val throttlePos = priorityPoll("11", ObdProtocol::parseThrottlePos)

            // ── Fuel system + secondary air bit statuses (slow) ─────────
            val fuelSystem = slowPollRaw("03")?.let { ObdProtocol.parseFuelSystemStatus(it) }
            val secondaryAir = slowPollRaw("12")?.let { raw ->
                val b = bytesMode01PidPublic(raw, "12")
                b?.getOrNull(2)
            }

            // ── O2 sensors narrow band ─────────────────────────────────
            //    Upstream sensor (14) is fast — switches are diagnostic.
            //    Downstream / second-bank sensors are slow-tier.
            val o2Voltage   = priorityPoll("14", ObdProtocol::parseO2Voltage)
            val o2DownB1S2  = slowPoll("15", ObdProtocol::parseO2DownstreamB1S2)
            val o2UpB2S1    = priorityPoll("18", ObdProtocol::parseO2UpstreamB2S1)
            val o2DownB2S2  = slowPoll("19", ObdProtocol::parseO2DownstreamB2S2)

            // ── Runtime + MIL counters (all slow / monotonic) ───────────
            val runTime     = slowPoll("1F", ObdProtocol::parseRunTime)
            val distWithMil = slowPoll("21", ObdProtocol::parseDistanceWithMil)
            val fuelRailVac = priorityPoll("22", ObdProtocol::parseFuelRailPressureVacuum)
            val fuelRailGauge = priorityPoll("23", ObdProtocol::parseFuelRailGaugePressure)

            // ── Wideband O2 (PIDs 24 / 25, voltage variant) — FAST ──────
            val wb1 = priorityPollRaw("24")?.let { ObdProtocol.parseWidebandVolt(it, "24") }
            val wb2 = priorityPollRaw("25")?.let { ObdProtocol.parseWidebandVolt(it, "25") }
            val wb1Current = priorityPollRaw("34")?.let { ObdProtocol.parseWidebandCurrent(it, "34") }
            val wb2Current = priorityPollRaw("35")?.let { ObdProtocol.parseWidebandCurrent(it, "35") }

            // ── EGR / EVAP / purge / fuel level / baro (slow) ───────────
            val commandedEgr = slowPoll("2C", ObdProtocol::parseCommandedEgr)
            val egrError    = slowPoll("2D", ObdProtocol::parseEgrError)
            val cmdPurge    = slowPoll("2E", ObdProtocol::parseCommandedPurge)
            val fuelLevel   = slowPoll("2F", ObdProtocol::parseFuelLevel)
            val warmups     = slowPollRaw("30")?.let { ObdProtocol.parseWarmupsSinceCleared(it) }
            val distCleared = slowPoll("31", ObdProtocol::parseDistanceSinceCleared)
            val evapPress   = slowPoll("32", ObdProtocol::parseEvapVaporPressure)
            val barometric  = slowPoll("33", ObdProtocol::parseBarometric)

            // ── Catalyst temps (slow — large thermal mass) ──────────────
            val catB1S1 = slowPollCatalystTemp("3C")
            val catB2S1 = slowPollCatalystTemp("3D")
            val catB1S2 = slowPollCatalystTemp("3E")
            val catB2S2 = slowPollCatalystTemp("3F")

            // ── Control module voltage + load + AFR + throttle / pedals ─
            //    Voltage / ambient / MIL counters are slow; the rest (load,
            //    commanded AFR, all the throttle/pedal channels) need fast
            //    cadence so the live-data screen tracks throttle stabs.
            val voltage     = slowPoll("42", ObdProtocol::parseVoltage)
            val absLoad     = priorityPoll("43", ObdProtocol::parseAbsoluteLoad)
            val cmdAfr      = priorityPoll("44") {
                ObdProtocol.parseCommandedEquivRatio(it)?.let { lambda -> lambda * 14.7 }
            }
            val relThrottle = priorityPoll("45", ObdProtocol::parseRelativeThrottle)
            val ambientTemp = slowPoll("46", ObdProtocol::parseAmbientTemp)
            val absTpsB     = priorityPoll("47", ObdProtocol::parseAbsoluteThrottleB)
            val absTpsC     = priorityPoll("48", ObdProtocol::parseAbsoluteThrottleC)
            val accelPedal  = priorityPoll("49", ObdProtocol::parseAccelPedal)
            val accelPedalD = priorityPoll("4A", ObdProtocol::parseAccelPedalD)
            val accelPedalF = priorityPoll("4B", ObdProtocol::parseAccelPedalF)
            val cmdTpsAct   = priorityPoll("4C", ObdProtocol::parseCommandedThrottleActuator)
            val timeRunMil  = slowPoll("4D", ObdProtocol::parseTimeRunWithMil)
            val timeSinceClr = slowPoll("4E", ObdProtocol::parseTimeSinceCodesCleared)

            // ── Ethanol / hybrid / fuel rail / timing / secondary trims ──
            //    Fuel rail abs / injection timing / fuel rate stay FAST
            //    (they swing during throttle transients).
            val ethanol     = slowPoll("52", ObdProtocol::parseEthanolPct)
            val evapWide    = slowPoll("54", ObdProtocol::parseEvapVaporPressure)
            val secShortB1 = slowPoll("55") { ObdProtocol.parseFuelTrimPid(it, "55") }
            val secLongB1  = slowPoll("56") { ObdProtocol.parseFuelTrimPid(it, "56") }
            val secShortB2 = slowPoll("57") { ObdProtocol.parseFuelTrimPid(it, "57") }
            val secLongB2  = slowPoll("58") { ObdProtocol.parseFuelTrimPid(it, "58") }
            val fuelRailAbs = priorityPoll("59", ObdProtocol::parseFuelRailAbsPressure)
            val relAccelPedal = priorityPoll("5A", ObdProtocol::parseAccelPedal) // PID 5A = relative accel pedal
            val hybridLife  = slowPoll("5B", ObdProtocol::parseHybridBatteryLife)
            val oilTemp     = slowPoll("5C", ObdProtocol::parseOilTemp)
            val fuelTiming  = priorityPoll("5D", ObdProtocol::parseFuelInjectionTiming)
            val fuelRate    = priorityPoll("5E", ObdProtocol::parseFuelRate)

            // ── Torque suite — FAST (changes with every throttle input) ─
            val driverDemand = priorityPoll("61", ObdProtocol::parseDriverDemandTorque)
            val actualTq    = priorityPoll("62", ObdProtocol::parseActualTorque)

            // ── Turbo / boost / CAC / EGT / DPF ─────────────────────────
            //    Boost / exhaust pressure / turbo rpm are FAST; charge-air
            //    cooler / EGT / DPF are slow-tier (large thermal masses).
            val boost       = priorityPollRaw("70")?.let { ObdProtocol.parseBoostPressure(it) }
            val wastegate   = slowPoll("72", ObdProtocol::parseWastegateControl)
            val exhPress    = priorityPoll("73", ObdProtocol::parseExhaustPressure)
            val turboRpm    = priorityPoll("74", ObdProtocol::parseTurboRpm)
            val cacTemp     = slowPoll("77", ObdProtocol::parseCacTemp)
            val egtB1       = slowPoll("78") { ObdProtocol.parseExhaustTemp(it, "78") }
            val egtB2       = slowPoll("79") { ObdProtocol.parseExhaustTemp(it, "79") }
            val dpfTemp     = slowPoll("7C", ObdProtocol::parseDpfTemp)

            // ── Extended (hybrid / NOx / PM / odometer) — all slow ──────
            val hybridVolt  = slowPoll("9A", ObdProtocol::parseHybridBatteryVoltage)
            val def         = slowPoll("9B", ObdProtocol::parseDef)
            val odometer    = slowPoll("A6", ObdProtocol::parseOdometer)

            // ── Previously-idle PIDs now polled (all slow-tier) ──────
            val o2Present   = slowPollRaw("13")?.let { ObdProtocol.parseO2SensorsPresent(it) }
            val o2Present4  = slowPollRaw("1D")?.let { ObdProtocol.parseO2SensorsPresent4Bank(it) }
            val auxInput    = slowPollRaw("1E")?.let { ObdProtocol.parseAuxInputStatus(it) }
            val absEvapPress = slowPoll("53", ObdProtocol::parseAbsoluteEvapPressure)
            val torquePoints = slowPollRaw("64")?.let { ObdProtocol.parseTorquePoints(it) }
            val throttleG   = slowPoll("8D", ObdProtocol::parseThrottlePosG)
            val cylFuelRate = slowPoll("A2", ObdProtocol::parseCylinderFuelRate)
            val transGear   = slowPoll("A4", ObdProtocol::parseTransmissionGear)

            // ── ATRV — adapter hardware battery voltage (slow) ───────
            val atrvVoltage: Double? = if (pollSlowTier) {
                val raw = sendCommand("ATRV", abortLinkOnIo = false)
                raw?.let { ObdProtocol.parseAtrvVoltage(it) }
            } else slowPidCache["ATRV"]
            if (atrvVoltage != null) slowPidCache["ATRV"] = atrvVoltage

            // Phase 4 — OEM Mode 22 polling.
            //  1) Priority pass: poll every user-selected/graphed OEM DID this sweep
            //     so the cards the tech is staring at refresh at ~2 Hz instead of
            //     once every provider.size cycles (which can be 30+ seconds on F-150).
            //  2) Round-robin pass: 4 DIDs per fast sweep (was 2) so the rest of the
            //     enhanced PIDs fill in within ~30 sweeps even on big providers.
            if (!pollSlowTier) pollPriorityOemPids()
            pollNextOemPid()
            if (!pollSlowTier && sweepCount > OEM_WARMUP_SWEEPS && oemProvider != null) {
                pollNextOemPid()
                pollNextOemPid()
                pollNextOemPid()
            }
            // Restore functional broadcast header + clear CRA filter after OEM
            // phase so Mode 01 queries receive from all ECUs as expected.
            if (lastOemHeader != null) {
                sendCommand("ATSH7DF", abortLinkOnIo = false)
                sendCommand("ATAR", abortLinkOnIo = false)
            }
            val oemValues: Map<String, Double> = oemValueCache.toMap()
            if (sweepCount % 10 == 0) refreshOemStatus()

            // ── Protocol-lost recovery ─────────────────────────────────────────────
            // If any PID this sweep returned "SEARCHING...", the adapter lost its
            // protocol lock.  Re-send ATSP0 immediately and wipe noDataCounts for
            // non-OEM PIDs so those PIDs get a clean slate on the next sweep rather
            // than accumulating counts against a transient adapter problem.
            if (searchingDetectedThisSweep) {
                Timber.tag(TAG).w("sweep=$sweepCount SEARCHING detected — re-sending ATSP0 to recover protocol lock")
                sendCommand("ATSP0", timeoutMs = 2500, abortLinkOnIo = false)
                val recheck = sendCommand("ATDP", timeoutMs = 2000, abortLinkOnIo = false)
                Timber.tag(TAG).w("protocol recovery ATDP → '${recheck?.trim() ?: "null"}'")
                noDataCounts.keys.filter { !it.startsWith("OEM:") }.forEach { noDataCounts.remove(it) }
                Timber.tag(TAG).i("noDataCounts cleared for Mode01 PIDs after protocol recovery")
                searchingDetectedThisSweep = false
            }

            val frameDurationMs = System.currentTimeMillis() - frameStart
            val skipped = noDataCounts.count { (k, v) ->
                val t = if (k.startsWith("OEM:")) OEM_NO_DATA_SKIP_THRESHOLD else NO_DATA_SKIP_THRESHOLD
                v >= t
            }
            val tier = if (pollSlowTier) "FULL" else "FAST"

            Timber.tag(TAG).d(
                "sweep=$sweepCount tier=$tier dur=${frameDurationMs}ms " +
                "ok=${successPids.size} null=${nullPids.size} skip=${skippedPids.size} " +
                "graphPids=${graphPidHexes.joinToString(",")}" +
                " ok=[${successPids.joinToString(",") { "0x$it" }}]" +
                " null=[${nullPids.joinToString(",") { "0x$it" }}]" +
                " skip=[${skippedPids.joinToString(",") { "0x$it" }}]",
            )

            if (sweepCount % 10 == 0) {
                val oemCacheSnapshot = if (oemValueCache.isEmpty()) "(empty)"
                    else oemValueCache.entries.sortedBy { it.key }
                        .joinToString { "${it.key}=${it.value}" }
                val oemBlacklistedCount = noDataCounts.count { (k, v) ->
                    k.startsWith("OEM:") && v >= OEM_NO_DATA_SKIP_THRESHOLD
                }
                Timber.tag(TAG).i(
                    "pollFrame sweep=$sweepCount dur=${frameDurationMs}ms " +
                    "tier=$tier " +
                    "ok=${successPids.size} null=${nullPids.size} skip=${skippedPids.size} " +
                    "autoSkip=$skipped supported=${supportedPids.size} " +
                    "slowCached=${slowPidCache.size + slowPidRawCache.size} " +
                    "oemProvider=${oemProvider?.displayName ?: "none"} " +
                    "oemCached=${oemValueCache.size} oemBlacklisted=$oemBlacklistedCount " +
                    "oemCache=$oemCacheSnapshot " +
                    "noDataMap=${noDataCounts.filter { it.value > 0 }.entries.joinToString(",") { "${it.key}=${it.value}" }}",
                )
            }

            ObdFrame(
                engineLoad = engineLoad, coolantTemp = coolantTemp,
                fuelTrim = fuelTrim, ltftBank1 = ltftBank1,
                stftBank2 = stftBank2, ltftBank2 = ltftBank2,
                fuelPressureGauge = fuelGauge, fuelPressure = fuelPressure,
                rpm = rpm, speed = speed, timingAdvance = timingAdv,
                intakeTemp = intakeTemp, mafRate = mafRate, throttlePos = throttlePos,
                fuelSystemStatus1 = fuelSystem?.first, fuelSystemStatus2 = fuelSystem?.second,
                secondaryAirStatus = secondaryAir,
                o2Voltage = o2Voltage, o2DownstreamB1S2 = o2DownB1S2,
                o2UpstreamB2S1 = o2UpB2S1, o2DownstreamB2S2 = o2DownB2S2,
                runTime = runTime, distanceWithMil = distWithMil,
                timeRunWithMil = timeRunMil, timeSinceCodesCleared = timeSinceClr,
                warmupsSinceCleared = warmups, distanceSinceCleared = distCleared,
                fuelRailPressureVacuum = fuelRailVac, fuelRailGaugePressure = fuelRailGauge,
                commandedEgr = commandedEgr, egrError = egrError,
                commandedPurge = cmdPurge, fuelLevel = fuelLevel,
                evapVaporPressure = evapPress, barometric = barometric,
                fuelRailAbsPressure = fuelRailAbs,
                widebandO2_1_Lambda = wb1?.lambda ?: wb1Current?.lambda,
                widebandO2_1_Voltage = wb1?.voltage,
                widebandO2_1_Current = wb1Current?.currentMa,
                widebandO2_2_Lambda = wb2?.lambda ?: wb2Current?.lambda,
                widebandO2_2_Voltage = wb2?.voltage,
                widebandO2_2_Current = wb2Current?.currentMa,
                catTempB1S1 = catB1S1, catTempB2S1 = catB2S1,
                catTempB1S2 = catB1S2, catTempB2S2 = catB2S2,
                voltage = voltage, absoluteLoad = absLoad,
                commandedAfr = cmdAfr, relativeThrottle = relThrottle,
                ambientTemp = ambientTemp, absoluteThrottleB = absTpsB,
                absoluteThrottleC = absTpsC, accelPedal = accelPedal,
                accelPedalD = accelPedalD, accelPedalF = accelPedalF,
                commandedThrottleActuator = cmdTpsAct,
                ethanolFuelPct = ethanol, evapVaporPressureWide = evapWide,
                shortTrimSecondaryB1B3 = secShortB1, longTrimSecondaryB1B3 = secLongB1,
                shortTrimSecondaryB2B4 = secShortB2, longTrimSecondaryB2B4 = secLongB2,
                relativeAccelPedal = relAccelPedal, hybridBatteryLife = hybridLife,
                oilTemp = oilTemp, fuelInjectionTiming = fuelTiming,
                fuelRate = fuelRate,
                driverDemandTorque = driverDemand, actualEngineTorque = actualTq,
                boostPressureCommanded = boost?.first,
                boostPressureActual = boost?.second,
                wastegateControl = wastegate, exhaustPressure = exhPress,
                turboRpm = turboRpm, chargeAirCoolerTemp = cacTemp,
                exhaustGasTempB1 = egtB1, exhaustGasTempB2 = egtB2,
                dpfTemp = dpfTemp,
                hybridBatteryVoltage = hybridVolt, dieselExhaustFluid = def,
                odometer = odometer,
                o2SensorsPresent = o2Present, o2SensorsPresent4 = o2Present4,
                auxInputStatus = auxInput,
                absoluteEvapVaporPressure = absEvapPress,
                enginePercentTorqueIdle = torquePoints?.idle,
                enginePercentTorquePoint1 = torquePoints?.pt1,
                throttlePosG = throttleG,
                cylinderFuelRate = cylFuelRate,
                transmissionGear = transGear,
                adapterBatteryVoltage = atrvVoltage,
                oemValues = oemValues,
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

    // Helper so poll can decode a raw PID 12 byte without a dedicated parser.
    private fun bytesMode01PidPublic(raw: String, pidHex: String): List<Int>? {
        val compact = raw.replace(Regex("[\\s>\r\n\u0000]"), "").uppercase()
        if (compact.contains("NODATA")) return null
        val m = Regex("41${pidHex.uppercase()}([0-9A-F]{2})").find(compact) ?: return null
        val str = "41${pidHex.uppercase()}${m.groupValues[1]}"
        return (0 until str.length step 2).map { str.substring(it, it + 2).toInt(16) }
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
                        when (b) {
                            0x0D -> buf.append('\n') // preserve CR as LF for multi-frame boundary
                            0x0A -> {}               // drop LF (ATL0 disables them)
                            else -> buf.append(b.toChar())
                        }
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
        try { inputStream?.close() }    catch (_: Exception) {}
        try { outputStream?.close() }   catch (_: Exception) {}
        try { socket?.close() }         catch (_: Exception) {}
        try { activeUsbPort?.close() }  catch (_: Exception) {}
        inputStream   = null
        outputStream  = null
        socket        = null
        activeUsbPort = null
    }
}
