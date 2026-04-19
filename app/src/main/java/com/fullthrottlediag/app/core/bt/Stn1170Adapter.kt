package com.fullthrottlediag.app.core.bt

import com.fullthrottlediag.app.core.uds.UdsRequest
import com.fullthrottlediag.app.core.uds.UdsResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thin UDS-aware wrapper around [ObdBluetoothService]. Speaks ScanTool ST
 * commands when the connected adapter is an STN-series chip (OBDLink LX/MX+/CX),
 * and degrades gracefully on a generic ELM327 by returning
 * [UdsResponse.NotSupportedByAdapter] for anything beyond standard CAN.
 *
 * The adapter is stateless — every [sendUds] call fully programs the headers
 * and protocol it needs, then resets back to defaults so the polling loop
 * picks up where it left off.
 *
 * In mock mode ([MockObdConfig.enabled]) all UDS requests are routed through
 * [MockUdsResponder] instead of the real serial link.
 */
@Singleton
class Stn1170Adapter @Inject constructor(
    private val bt: ObdBluetoothService,
) {

    enum class Bus { CanHs, CanMs, CanSw, J1850Pwm, J1850Vpw, Iso9141, Kwp2000 }

    /**
     * Send a UDS request and parse the response. Holds [ObdBluetoothService]'s
     * adapter lock for the entire (header-program + send + reset) round trip.
     */
    suspend fun sendUds(req: UdsRequest, bus: Bus = Bus.CanHs): UdsResponse = withContext(Dispatchers.IO) {
        // Mock-first path: do not touch the BT socket at all.
        if (MockObdConfig.enabled) {
            return@withContext MockUdsResponder.respond(req)
        }

        val model = bt.adapterModel.value
        if (model == ObdBluetoothService.AdapterModel.Generic && bus != Bus.CanHs) {
            return@withContext UdsResponse.NotSupportedByAdapter(
                "Selected bus ($bus) requires an STN-series adapter (OBDLink MX+ or LX). " +
                    "Connect an MX+ to use this procedure.",
            )
        }

        bt.withAdapterLock {
            try {
                if (model != ObdBluetoothService.AdapterModel.Generic) selectBus(bus)
                programHeader(req.targetEcuHex)
                val wireHex = req.toWireHex()
                Timber.tag(TAG).i("UDS → ECU=${req.targetEcuHex} bus=$bus hex=$wireHex (sid=0x${"%02X".format(req.serviceId)})")
                val raw = bt.sendCommand(wireHex, timeoutMs = req.timeoutMs, abortLinkOnIo = false)
                val response = UdsResponse.parse(raw.orEmpty(), req.serviceId)
                Timber.tag(TAG).i("UDS ← ${response::class.simpleName} raw='${raw?.take(120)}'")
                response
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "UDS send failed for ${req.toWireHex()}")
                UdsResponse.LinkError(e.message ?: "Adapter IO error")
            } finally {
                runCatching { bt.sendCommand("ATSP0", timeoutMs = 1500) } // restore auto-protocol
                runCatching { bt.sendCommand("ATSH7DF", timeoutMs = 1500) } // restore broadcast header
            }
        }
    }

    /**
     * Switch the STN adapter onto a specific physical bus before sending the
     * next command. Generic ELM327 clones don't support multi-bus and silently
     * stay on auto-CAN.
     */
    private fun programHeader(ecuHex: String) {
        bt.sendCommand("ATSH$ecuHex", timeoutMs = 1500)
        bt.sendCommand("ATCRA$ecuHex", timeoutMs = 1500)
    }

    private fun selectBus(bus: Bus) {
        val cmd = when (bus) {
            Bus.CanHs    -> "STP33"  // ISO 15765-4 CAN 11/500 (the standard)
            Bus.CanMs    -> "STP53"  // ISO 15765-4 CAN 11/125 (Ford MS-CAN)
            Bus.CanSw    -> "STP63"  // GM SW-CAN
            Bus.J1850Pwm -> "STP21"  // Ford J1850 PWM
            Bus.J1850Vpw -> "STP11"  // GM J1850 VPW
            Bus.Iso9141  -> "STP31"  // ISO 9141-2
            Bus.Kwp2000  -> "STP32"  // KWP2000
        }
        bt.sendCommand(cmd, timeoutMs = 1500)
    }

    companion object {
        private const val TAG = "ObdBt.Stn1170"
    }
}
