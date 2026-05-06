package com.fullthrottlediag.app.core.bt.oem

/**
 * Broad Ford / Lincoln Mode 22 enhanced PID dictionary (all WMIs in [wmiPrefixes]).
 *
 * Ford PCMs respond to UDS mode 22 on header 7E0/7E8 (CAN 11-bit). The DIDs here
 * are the common Forscan / IDS set — misfire counters, cam variable timing actual
 * angles, turbo wastegate, ABS wheel speeds.
 *
 * **MY09–MY14 F-Series / Lincoln light trucks** use the tighter
 * [FordPickupLegacy914EnhancedProvider] profile (gas-only, no MS-CAN wheel speeds in the
 * default list) so OEM tiles surface metrics that match that PCM family.
 */
object FordEnhancedProvider : OemPidProvider {
    override val makeFamily = "ford"
    override val displayName = "Ford / Lincoln (FoMoCo)"
    override val wmiPrefixes = setOf(
        "1FA", "1FB", "1FC", "1FD", "1FM", "1FT", "1FU", "1ZV",
        "2FA", "2FB", "2FM", "2FT", "3FA", "3FE", "3FN", "5LM", "5LN",
        "1LJ", "1LN",
    )

    private val pcm = "ATSH7E0"
    private val abs = "ATSH760"

    override val pids: List<OemPid> = buildList {
        for (cyl in 1..8) {
            val did = String.format("DD%02X", 0x00 + cyl)
            add(OemPid(
                oemKey = "misfire_cyl_$cyl",
                label = "MISFIRE CYL $cyl",
                unit = "ct",
                commands = listOf(pcm, "22$did"),
                parser = { raw ->
                    val bytes = udsPayload(raw, did) ?: return@OemPid null
                    if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
                },
            ))
        }

        // Variable cam timing (VCT) — intake bank 1 actual / desired
        add(OemPid(
            oemKey = "cam_intake_b1_actual",
            label = "VCT INT B1 ACT",
            unit = "°",
            commands = listOf(pcm, "221130"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1130") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_intake_b1_desired",
            label = "VCT INT B1 DES",
            unit = "°",
            commands = listOf(pcm, "221131"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1131") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Turbo (EcoBoost) — wastegate command + actual boost
        add(OemPid(
            oemKey = "boost_actual",
            label = "BOOST ACT",
            unit = "psi",
            commands = listOf(pcm, "221140"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1140") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 8.0
            },
        ))
        add(OemPid(
            oemKey = "wastegate_cmd",
            label = "WG CMD",
            unit = "%",
            commands = listOf(pcm, "221141"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1141") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // PCM knock retard — total knock-strategy degrees pulled from base
        // spark, summary value across both banks.
        add(OemPid(
            oemKey = "knock_retard",
            label = "KNOCK RETARD",
            unit = "°",
            commands = listOf(pcm, "221154"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1154") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // Per-bank knock retard for V engines (5.0 Coyote, 3.5 EcoBoost V6, etc.)
        add(OemPid(
            oemKey = "knock_retard_b1",
            label = "KNOCK RETARD B1",
            unit = "°",
            commands = listOf(pcm, "221155"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1155") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b2",
            label = "KNOCK RETARD B2",
            unit = "°",
            commands = listOf(pcm, "221156"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1156") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // Cam exhaust phaser (Ti-VCT) — bank 1
        add(OemPid(
            oemKey = "cam_exhaust_b1_actual",
            label = "VCT EXH B1 ACT",
            unit = "°",
            commands = listOf(pcm, "221132"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1132") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_exhaust_b1_desired",
            label = "VCT EXH B1 DES",
            unit = "°",
            commands = listOf(pcm, "221133"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1133") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Cooling fan command (PWM duty cycle from PCM)
        add(OemPid(
            oemKey = "cooling_fan_duty",
            label = "FAN DUTY",
            unit = "%",
            commands = listOf(pcm, "22115B"),
            parser = { raw ->
                val bytes = udsPayload(raw, "115B") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // Transmission gear (Ford TCM at ATSH7E1 on most modern platforms)
        add(OemPid(
            oemKey = "trans_gear_commanded",
            label = "TRANS GEAR CMD",
            unit = "gear",
            commands = listOf("ATSH7E1", "221E12"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1E12") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))
        add(OemPid(
            oemKey = "trans_gear_actual",
            label = "TRANS GEAR ACT",
            unit = "gear",
            commands = listOf("ATSH7E1", "221E13"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1E13") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))

        // Catalyst temperatures — OEM fallback for Mode 01 PIDs 3C-3F.
        // Ford PCM exposes cat temps at DIDs 114C-114F on most platforms.
        add(OemPid(
            oemKey = "cat_temp_b1s1",
            label = "CAT B1S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "22114C"),
            parser = { raw ->
                val bytes = udsPayload(raw, "114C") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b2s1",
            label = "CAT B2S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "22114D"),
            parser = { raw ->
                val bytes = udsPayload(raw, "114D") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b1s2",
            label = "CAT B1S2 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "22114E"),
            parser = { raw ->
                val bytes = udsPayload(raw, "114E") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b2s2",
            label = "CAT B2S2 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "22114F"),
            parser = { raw ->
                val bytes = udsPayload(raw, "114F") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))

        // Cam/crank correlation error — indicates timing chain wear or
        // VCT phaser fault when the value exceeds ~2-3°.
        add(OemPid(
            oemKey = "cam_crank_correlation",
            label = "CAM/CRANK ERR",
            unit = "°",
            commands = listOf(pcm, "221119"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1119") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Ambient air temp — OEM fallback when Mode 01 PID 0x46 not supported.
        add(OemPid(
            oemKey = "ambient_temp_oem",
            label = "AMBIENT (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221118"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1118") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Intake air temp — OEM fallback when Mode 01 PID 0x0F not supported.
        add(OemPid(
            oemKey = "intake_temp_oem",
            label = "INTAKE (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221117"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1117") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Transmission input/output shaft RPM + fluid temp (TCM at 7E1).
        add(OemPid(
            oemKey = "trans_input_rpm",
            label = "TRANS IN RPM",
            unit = "rpm",
            commands = listOf("ATSH7E1", "221E10"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1E10") ?: return@OemPid null
                if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
            },
        ))
        add(OemPid(
            oemKey = "trans_output_rpm",
            label = "TRANS OUT RPM",
            unit = "rpm",
            commands = listOf("ATSH7E1", "221E11"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1E11") ?: return@OemPid null
                if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
            },
        ))
        add(OemPid(
            oemKey = "trans_oil_temp",
            label = "ATF TEMP",
            unit = "°C",
            commands = listOf("ATSH7E1", "221E14"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1E14") ?: return@OemPid null
                if (bytes.isEmpty() || bytes[0] == 0) null else bytes[0] - 40.0
            },
        ))

        // ABS wheel speeds (header 760). On many platforms this is on MS-CAN
        // (125 kbps, separate bus) — Stn1170Adapter.selectBus(CanMs) is the
        // correct wrapper if the default HS-CAN attempt returns NO DATA.
        listOf("LF" to "11D0", "RF" to "11D1", "LR" to "11D2", "RR" to "11D3").forEach { (loc, did) ->
            add(OemPid(
                oemKey = "wheel_speed_${loc.lowercase()}",
                label = "WHEEL $loc",
                unit = "mph",
                commands = listOf(abs, "22$did"),
                parser = { raw ->
                    val bytes = udsPayload(raw, did) ?: return@OemPid null
                    if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 100.0 * 0.621
                },
                requiresMsCan = true,
            ))
        }
    }
}
