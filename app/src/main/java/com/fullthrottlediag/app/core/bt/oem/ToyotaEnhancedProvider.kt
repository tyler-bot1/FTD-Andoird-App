package com.fullthrottlediag.app.core.bt.oem

/**
 * Toyota / Lexus / Scion enhanced PID dictionary.
 *
 * Toyota ECMs respond to UDS mode 22 on header 7E0/7E8 (CAN). DIDs vary by platform
 * — the set here covers 2nd-gen Tundra, 3rd-gen 4Runner, Lexus IS/RX, etc. Techstream
 * is the OEM tool; these IDs match common Tactrix dictionaries.
 */
object ToyotaEnhancedProvider : OemPidProvider {
    override val makeFamily = "toyota"
    override val displayName = "Toyota / Lexus / Scion"
    override val wmiPrefixes = setOf(
        "JT1", "JT2", "JT3", "JT4", "JT5", "JT6", "JT7", "JT8", "JTD", "JTE",
        "JTH", "JTJ", "JTK", "JTL", "JTM", "JTN", "5TB", "5TD", "5TE", "5TF",
        "4T1", "4T3", "4T4", "2T1", "2T2", "2T3", "1NX",
    )

    private val pcm = "ATSH7E0"

    override val pids: List<OemPid> = buildList {
        for (cyl in 1..8) {
            val did = String.format("11A%X", cyl - 1)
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

        // VVT-i intake / exhaust angles bank 1
        add(OemPid(
            oemKey = "cam_intake_b1_actual",
            label = "VVT INT B1",
            unit = "°",
            commands = listOf(pcm, "221220"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1220") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_exhaust_b1_actual",
            label = "VVT EXH B1",
            unit = "°",
            commands = listOf(pcm, "221221"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1221") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Per-bank knock retard for V engines (V6 / V8 Lexus)
        add(OemPid(
            oemKey = "knock_retard",
            label = "KNOCK RETARD",
            unit = "°",
            commands = listOf(pcm, "221340"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1340") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b1",
            label = "KNOCK RETARD B1",
            unit = "°",
            commands = listOf(pcm, "221341"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1341") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b2",
            label = "KNOCK RETARD B2",
            unit = "°",
            commands = listOf(pcm, "221342"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1342") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // VVT-i intake / exhaust phaser DESIRED — pairs with actuals above.
        add(OemPid(
            oemKey = "cam_intake_b1_desired",
            label = "VVT INT B1 DES",
            unit = "°",
            commands = listOf(pcm, "221222"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1222") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_exhaust_b1_desired",
            label = "VVT EXH B1 DES",
            unit = "°",
            commands = listOf(pcm, "221223"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1223") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Idle Air Control (ISC) commanded position — common idle-quality DTC
        // diagnostic on Toyota platforms with electronic idle control.
        add(OemPid(
            oemKey = "idle_air_control_position",
            label = "IDLE AIR CTRL",
            unit = "%",
            commands = listOf(pcm, "221344"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1344") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // Cooling fan duty (electric fan PWM)
        add(OemPid(
            oemKey = "cooling_fan_duty",
            label = "FAN DUTY",
            unit = "%",
            commands = listOf(pcm, "221360"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1360") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // Catalyst temperatures — OEM fallback for Mode 01 PIDs 3C-3F.
        add(OemPid(
            oemKey = "cat_temp_b1s1",
            label = "CAT B1S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221260"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1260") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b2s1",
            label = "CAT B2S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221261"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1261") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))

        // Cam/crank correlation error — timing chain / VVT-i diagnosis.
        add(OemPid(
            oemKey = "cam_crank_correlation",
            label = "CAM/CRANK ERR",
            unit = "°",
            commands = listOf(pcm, "221224"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1224") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Ambient air temp — OEM fallback.
        add(OemPid(
            oemKey = "ambient_temp_oem",
            label = "AMBIENT (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221230"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1230") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Intake air temp — OEM fallback.
        add(OemPid(
            oemKey = "intake_temp_oem",
            label = "INTAKE (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221231"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1231") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Transmission gear (conventional AT, TCM at 7E1).
        add(OemPid(
            oemKey = "trans_gear_actual",
            label = "TRANS GEAR ACT",
            unit = "gear",
            commands = listOf("ATSH7E1", "221300"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1300") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))
        add(OemPid(
            oemKey = "trans_oil_temp",
            label = "ATF TEMP",
            unit = "°C",
            commands = listOf("ATSH7E1", "221301"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1301") ?: return@OemPid null
                if (bytes.isEmpty() || bytes[0] == 0) null else bytes[0] - 40.0
            },
        ))
    }
}
