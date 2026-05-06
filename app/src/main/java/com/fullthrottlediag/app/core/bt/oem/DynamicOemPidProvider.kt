package com.fullthrottlediag.app.core.bt.oem

import com.fullthrottlediag.app.core.bt.oem.db.OemCommandDef
import com.fullthrottlediag.app.core.bt.oem.db.OemVehicleDef

/**
 * Data-driven [OemPidProvider] built from the OBDb-derived PID database.
 *
 * Unlike the static providers (FordEnhancedProvider, GmEnhancedProvider, etc.)
 * that use hand-coded Kotlin lambdas, this provider uses [GenericOemDecoder]
 * to decode UDS responses based on structured signal definitions.
 *
 * Multi-signal commands (one DID → multiple decoded values) are fanned out
 * into separate [OemPid] entries that share the same AT commands. The
 * polling loop in [com.fullthrottlediag.app.core.bt.ObdBluetoothService]
 * sends the command once and the parser for each signal extracts its value
 * from the same response.
 *
 * The [multiSignalCommands] map allows the polling loop to update all
 * signals from a multi-signal DID in one shot.
 */
class DynamicOemPidProvider(
    private val vehicleDef: OemVehicleDef,
) : OemPidProvider {

    override val makeFamily: String = vehicleDef.make.lowercase()
    override val displayName: String = "${vehicleDef.make} ${vehicleDef.model} (OBDb)"
    override val wmiPrefixes: Set<String> = emptySet()

    /**
     * Maps a DID key ("header:did") to the command definition, so
     * [com.fullthrottlediag.app.core.bt.ObdBluetoothService] can decode
     * all signals from one DID response in a single pass.
     */
    val multiSignalCommands: Map<String, OemCommandDef> =
        vehicleDef.commands.associateBy { "${it.header}:${it.did}" }

    override val pids: List<OemPid> = buildPidList()

    private fun buildPidList(): List<OemPid> = buildList {
        for (cmd in vehicleDef.commands) {
            val atshCmd = "ATSH${cmd.header}"
            val udsCmd = "${cmd.service}${cmd.did}"
            val commands = listOf(atshCmd, udsCmd)

            for (sig in cmd.signals) {
                add(OemPid(
                    oemKey = sig.oemKey,
                    label = sig.label,
                    unit = sig.unit,
                    commands = commands,
                    parser = { raw -> GenericOemDecoder.decode(raw, cmd, sig) },
                ))
            }
        }
    }

    /**
     * For multi-signal DIDs: given a raw response and the DID key,
     * decode all signals at once and return the full map.
     */
    fun decodeAllSignals(rawResponse: String, cmd: OemCommandDef): Map<String, Double> =
        GenericOemDecoder.decodeAll(rawResponse, cmd)
}
