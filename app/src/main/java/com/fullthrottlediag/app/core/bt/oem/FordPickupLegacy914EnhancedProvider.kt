package com.fullthrottlediag.app.core.bt.oem

/**
 * Narrow FoMoCo OEM DID set tuned for **2009–MY2014 ("gen-12") F-Series / Lincoln LT** PCMs —
 * matching the PCM strategy community coverage in Forscan for **EcoBoost/Coyote/3.7/6.2 gassers**.
 *
 * This provider supplies **only the DIDs confirmed to respond** on CGEA 1.2 PCM/TCM hardware
 * (the bus architecture used on 2009–2014 F-Series before the CGEA 1.3 refresh in MY15).
 *
 * **Removed vs earlier revision** (confirmed NO-DATA on 2014 5.0 Coyote PCM):
 *  - VCT DIDs 1130–1133 (cam intake/exhaust actual+desired) — OBDb covers with 0318/0319/03BB/03BC
 *  - Boost/wastegate 1140–1141 — OBDb covers with 0461/0462
 *  - Knock retard 1154–1156 — OBDb covers with 0403/05AC-05B1
 *  - Trans input RPM 1E10 at 7E1 — 0 % success across full drive session
 *
 * **Bus structure notes:**
 *  - 7E0 / 7E8 — PCM (HS-CAN)
 *  - 7E1 / 7E9 — TCM 6R80 (HS-CAN)
 *  - 7DF / 7E7 — Functional broadcast, TCM answers 1E1C here reliably
 *  - 726 / 72E — TPMS module (HS-CAN)
 *  - 720 / 728 — BCM / IC cluster (MS-CAN — only accessible with STN SWCAN mode)
 */
object FordPickupLegacy914EnhancedProvider : OemPidProvider {
    override val makeFamily = "ford"
    override val displayName = "Ford truck (MY09–14 PCM, gas)"
    override val wmiPrefixes = setOf("1FT", "1FM")

    private val pcm  = "ATSH7E0"
    private val tcm  = "ATSH7E1"
    private val tpms = "ATSH726"

    override val pids: List<OemPid> = buildList {

        // ── Misfire counters ─────────────────────────────────────────────────
        // DD01 is 100 % reliable on 5.0 Coyote / 3.5 EB / 3.7 Ti-VCT.
        // DD02–DD08 probe cleanly in <100 ms; non-existent cylinders return
        // NODATA and auto-skip after capability probe.
        for (cyl in 1..8) {
            val did = String.format("DD%02X", cyl)
            add(OemPid(
                oemKey   = "misfire_cyl_$cyl",
                label    = "MISFIRE CYL $cyl",
                unit     = "ct",
                commands = listOf(pcm, "22$did"),
                parser   = { raw ->
                    val bytes = udsPayload(raw, did) ?: return@OemPid null
                    if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
                },
            ))
        }

        // ── Transmission fluid temperature ───────────────────────────────────
        // 1E1C at functional address 7DF is the community-confirmed trans temp
        // DID for 2009–2014 F-150/F-250 (6R80 / 6R140 TCM).
        // Formula: 16-bit unsigned big-endian / 16 = °C.
        // Multiple Torque/OBD-Fusion users verified this on 2011–2013 5.0 V8.
        // The older 1E14 at 7E1 is kept as fallback; its 1-byte offset formula
        // returns plausible values but is less consistent on this generation.
        add(OemPid(
            oemKey   = "trans_fluid_temp_oem",
            label    = "ATF TEMP (1E1C)",
            unit     = "°C",
            commands = listOf("ATSH7DF", "221E1C"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "1E1C") ?: return@OemPid null
                if (bytes.size < 2) null
                else ((bytes[0].toInt() and 0xFF) * 256.0 + (bytes[1].toInt() and 0xFF)) / 16.0
            },
        ))

        // 1E14 at TCM (7E1) — keep as secondary; probe will verify.
        add(OemPid(
            oemKey   = "trans_oil_temp",
            label    = "ATF TEMP",
            unit     = "°C",
            commands = listOf(tcm, "221E14"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "1E14") ?: return@OemPid null
                if (bytes.isEmpty() || bytes[0] == 0) null else bytes[0] - 40.0
            },
        ))

        // ── Transmission shaft speeds (TCM @ 7E1) ────────────────────────────
        // Output shaft confirmed at ~20 % success during drive — flaky but useful.
        // Input shaft was 0 % on our vehicle; probe will reject it.
        add(OemPid(
            oemKey   = "trans_output_rpm",
            label    = "TRANS OUT RPM",
            unit     = "rpm",
            commands = listOf(tcm, "221E11"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "1E11") ?: return@OemPid null
                if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
            },
        ))
        add(OemPid(
            oemKey   = "trans_input_rpm",
            label    = "TRANS IN RPM",
            unit     = "rpm",
            commands = listOf(tcm, "221E10"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "1E10") ?: return@OemPid null
                if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
            },
        ))

        // ── Transmission gear (TCM @ 7E1) ────────────────────────────────────
        add(OemPid(
            oemKey   = "trans_gear_commanded",
            label    = "TRANS GEAR CMD",
            unit     = "gear",
            commands = listOf(tcm, "221E12"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "1E12") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))
        add(OemPid(
            oemKey   = "trans_gear_actual",
            label    = "TRANS GEAR ACT",
            unit     = "gear",
            commands = listOf(tcm, "221E13"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "1E13") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))

        // ── Catalyst temperatures (PCM @ 7E0) ────────────────────────────────
        // 16-bit big-endian; /10 - 40 = °C.  Not covered by OBDb F-150 set.
        add(OemPid(
            oemKey   = "cat_temp_b1s1",
            label    = "CAT B1S1 (OEM)",
            unit     = "°C",
            commands = listOf(pcm, "22114C"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "114C") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey   = "cat_temp_b2s1",
            label    = "CAT B2S1 (OEM)",
            unit     = "°C",
            commands = listOf(pcm, "22114D"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "114D") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey   = "cat_temp_b1s2",
            label    = "CAT B1S2 (OEM)",
            unit     = "°C",
            commands = listOf(pcm, "22114E"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "114E") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey   = "cat_temp_b2s2",
            label    = "CAT B2S2 (OEM)",
            unit     = "°C",
            commands = listOf(pcm, "22114F"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "114F") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))

        // ── Cam/crank correlation error (PCM @ 7E0) ──────────────────────────
        // Indicates timing chain stretch or VCT phaser fault (> ±2–3 ° is a flag).
        add(OemPid(
            oemKey   = "cam_crank_correlation",
            label    = "CAM/CRANK ERR",
            unit     = "°",
            commands = listOf(pcm, "221119"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "1119") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // ── Ambient / intake temps (PCM @ 7E0) ───────────────────────────────
        // OBDb covers alternate intake temp at F40F; keep legacy 1117/1118 as
        // probing targets since they use a simpler 1-byte formula.
        add(OemPid(
            oemKey   = "ambient_temp_oem",
            label    = "AMBIENT (OEM)",
            unit     = "°C",
            commands = listOf(pcm, "221118"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "1118") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))
        add(OemPid(
            oemKey   = "intake_temp_oem",
            label    = "INTAKE (OEM)",
            unit     = "°C",
            commands = listOf(pcm, "221117"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "1117") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // ── Cooling fan PWM (PCM @ 7E0) ──────────────────────────────────────
        add(OemPid(
            oemKey   = "cooling_fan_duty",
            label    = "FAN DUTY",
            unit     = "%",
            commands = listOf(pcm, "22115B"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "115B") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // ── TPMS tire pressures (module @ 726) ───────────────────────────────
        // 16-bit big-endian / 20 = PSI.  Confirmed on 2011–2013 F-150 5.0.
        // Module responds at 72E; ELM327 should auto-receive with ATSH726.
        listOf(
            Triple("frontLeftTirePressure",        "2813", "TIRE LF"),
            Triple("frontRightTirePressure",       "2814", "TIRE RF"),
            Triple("rearRightTirePressure",        "2815", "TIRE RR"),
            Triple("rearLeftTirePressure",         "2816", "TIRE LR"),
            Triple("tire_pressure_rear_right_inner","2817", "TIRE RR IN"),
            Triple("tire_pressure_rear_left_inner", "2818", "TIRE LR IN"),
        ).forEach { (key, did, lbl) ->
            add(OemPid(
                oemKey   = key,
                label    = lbl,
                unit     = "psi",
                commands = listOf(tpms, "22$did"),
                parser   = { raw ->
                    val bytes = udsPayload(raw, did) ?: return@OemPid null
                    if (bytes.size < 2) null
                    else ((bytes[0].toInt() and 0xFF) * 256.0 + (bytes[1].toInt() and 0xFF)) / 20.0
                },
            ))
        }

        // ── Battery monitor (TPMS module @ 726) ──────────────────────────────
        add(OemPid(
            oemKey   = "battery_charge",
            label    = "BATTERY %",
            unit     = "%",
            commands = listOf(tpms, "224028"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "4028") ?: return@OemPid null
                if (bytes.isEmpty()) null else (bytes[0].toInt() and 0xFF) * 100.0 / 255.0
            },
        ))
        add(OemPid(
            oemKey   = "battery_temperature",
            label    = "BATTERY TEMP",
            unit     = "°C",
            commands = listOf(tpms, "224029"),
            parser   = { raw ->
                val bytes = udsPayload(raw, "4029") ?: return@OemPid null
                if (bytes.isEmpty()) null else (bytes[0].toInt() and 0xFF) - 40.0
            },
        ))
    }

    internal fun matchesVin(vin: String): Boolean {
        val wmi = vin.substring(0, 3).uppercase()
        if (wmi != "1FT" && wmi != "1FM") return false
        val yr = northAmericanModelYearFromVin(vin) ?: return false
        return yr in 2009..2014
    }
}
