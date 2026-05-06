package com.fullthrottlediag.app.core.bt.oem

/**
 * GM (Chevrolet, GMC, Cadillac, Buick) Global B / Global A enhanced PID dictionary.
 *
 * GM ECMs respond to UDS mode 22 (ReadDataByIdentifier) on header 7E0/7E8. Most of
 * the values here come from the GMLAN Diagnostic CTS document and have been used in
 * field tools (Tech 2, MDI, AutoEnginuity, HP Tuners) for years.
 *
 * Scaling notes are best-effort; per-platform tuning may be needed once we have real
 * vehicles to validate against. A wrong scaling factor still graphs — just at the
 * wrong magnitude — and will be obvious to a tech.
 */
object GmEnhancedProvider : OemPidProvider {
    override val makeFamily = "gm"
    override val displayName = "GM (GMLAN)"
    override val wmiPrefixes = setOf(
        // Common GM WMIs — Chevy, GMC, Cadillac, Buick across NA / world
        "1G1", "1G2", "1G3", "1G4", "1G6", "1GC", "1GD", "1GK", "1GN", "1GT",
        "1GY", "2G1", "2G2", "2G4", "2GC", "2GK", "2GT", "3G1", "3G7", "3GN",
        "3GY", "5GA", "5GR", "KL1", "KL5", "KL7", "KL8",
    )

    private val header = "ATSH7E0"

    override val pids: List<OemPid> = buildList {
        // Misfire counters — cylinders 1-8. GM exposes these as 16-bit running totals.
        // DIDs 1100-1107 are commonly the per-cylinder misfire counters on Gen V LT.
        for (cyl in 1..8) {
            val did = String.format("11%02X", cyl - 1).padStart(4, '0')
            add(OemPid(
                oemKey = "misfire_cyl_$cyl",
                label = "MISFIRE CYL $cyl",
                unit = "ct",
                commands = listOf(header, "22$did"),
                parser = { raw ->
                    val bytes = udsPayload(raw, did) ?: return@OemPid null
                    if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
                },
            ))
        }

        // Cam phaser desired vs actual (intake bank 1) — common on AFM / DOD engines.
        add(OemPid(
            oemKey = "cam_intake_b1_desired",
            label = "CAM INT B1 DES",
            unit = "°",
            commands = listOf(header, "22119A"),
            parser = { raw ->
                val bytes = udsPayload(raw, "119A") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_intake_b1_actual",
            label = "CAM INT B1 ACT",
            unit = "°",
            commands = listOf(header, "22119B"),
            parser = { raw ->
                val bytes = udsPayload(raw, "119B") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Boost desired vs actual (turbocharged GM — 2.0T LTG, etc.)
        add(OemPid(
            oemKey = "boost_desired",
            label = "BOOST DES",
            unit = "kPa",
            commands = listOf(header, "221940"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1940") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 100.0
            },
        ))
        add(OemPid(
            oemKey = "boost_actual",
            label = "BOOST ACT",
            unit = "kPa",
            commands = listOf(header, "221941"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1941") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 100.0
            },
        ))

        // Knock retard summary (timing pulled from base spark for knock control)
        add(OemPid(
            oemKey = "knock_retard",
            label = "KNOCK RETARD",
            unit = "°",
            commands = listOf(header, "221944"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1944") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // Per-bank knock retard — Bank 1 / Bank 2. 0x1942 / 0x1943 on most
        // GMLAN PCMs. Distinct from the summary value above so a tech can
        // see asymmetry between banks.
        add(OemPid(
            oemKey = "knock_retard_b1",
            label = "KNOCK RETARD B1",
            unit = "°",
            commands = listOf(header, "221942"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1942") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b2",
            label = "KNOCK RETARD B2",
            unit = "°",
            commands = listOf(header, "221943"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1943") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // Cam exhaust phaser — Bank 1. Pairs with the intake values above to
        // diagnose VVT cross-fault patterns (P0014/P0024).
        add(OemPid(
            oemKey = "cam_exhaust_b1_actual",
            label = "CAM EXH B1 ACT",
            unit = "°",
            commands = listOf(header, "22119D"),
            parser = { raw ->
                val bytes = udsPayload(raw, "119D") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_exhaust_b1_desired",
            label = "CAM EXH B1 DES",
            unit = "°",
            commands = listOf(header, "22119C"),
            parser = { raw ->
                val bytes = udsPayload(raw, "119C") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Transmission gear — TCM lives at 7E1/7E9 on most GM platforms.
        add(OemPid(
            oemKey = "trans_gear_commanded",
            label = "TRANS GEAR CMD",
            unit = "gear",
            commands = listOf("ATSH7E1", "221940"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1940") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))
        add(OemPid(
            oemKey = "trans_gear_actual",
            label = "TRANS GEAR ACT",
            unit = "gear",
            commands = listOf("ATSH7E1", "221941"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1941") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))

        // Cooling fan duty (Engine Control Module commands the e-fan PWM).
        add(OemPid(
            oemKey = "cooling_fan_duty",
            label = "FAN DUTY",
            unit = "%",
            commands = listOf(header, "221E1B"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1E1B") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // Catalyst temperatures — OEM fallback for Mode 01 PIDs 3C-3F.
        add(OemPid(
            oemKey = "cat_temp_b1s1",
            label = "CAT B1S1 (OEM)",
            unit = "°C",
            commands = listOf(header, "221170"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1170") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b2s1",
            label = "CAT B2S1 (OEM)",
            unit = "°C",
            commands = listOf(header, "221171"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1171") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))

        // Cam/crank correlation variance — timing chain wear indicator.
        add(OemPid(
            oemKey = "cam_crank_correlation",
            label = "CAM/CRANK ERR",
            unit = "°",
            commands = listOf(header, "22119E"),
            parser = { raw ->
                val bytes = udsPayload(raw, "119E") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Ambient air temp — OEM fallback when Mode 01 PID 0x46 not supported.
        add(OemPid(
            oemKey = "ambient_temp_oem",
            label = "AMBIENT (OEM)",
            unit = "°C",
            commands = listOf(header, "221172"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1172") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Intake air temp — OEM fallback.
        add(OemPid(
            oemKey = "intake_temp_oem",
            label = "INTAKE (OEM)",
            unit = "°C",
            commands = listOf(header, "221173"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1173") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Transmission fluid temp + input/output RPM (TCM at 7E1).
        add(OemPid(
            oemKey = "trans_oil_temp",
            label = "ATF TEMP",
            unit = "°C",
            commands = listOf("ATSH7E1", "221944"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1944") ?: return@OemPid null
                if (bytes.isEmpty() || bytes[0] == 0) null else bytes[0] - 40.0
            },
        ))
        add(OemPid(
            oemKey = "trans_input_rpm",
            label = "TRANS IN RPM",
            unit = "rpm",
            commands = listOf("ATSH7E1", "221945"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1945") ?: return@OemPid null
                if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
            },
        ))
        add(OemPid(
            oemKey = "trans_output_rpm",
            label = "TRANS OUT RPM",
            unit = "rpm",
            commands = listOf("ATSH7E1", "221946"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1946") ?: return@OemPid null
                if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
            },
        ))

        // Wheel speeds from EBCM (header 0x244 / 7E4 on Global B)
        add(OemPid(
            oemKey = "wheel_speed_lf",
            label = "WHEEL LF",
            unit = "mph",
            commands = listOf("ATSH7E4", "224089"),
            parser = { raw ->
                val bytes = udsPayload(raw, "4089") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 64.0 * 0.621
            },
        ))
        add(OemPid(
            oemKey = "wheel_speed_rf",
            label = "WHEEL RF",
            unit = "mph",
            commands = listOf("ATSH7E4", "22408A"),
            parser = { raw ->
                val bytes = udsPayload(raw, "408A") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 64.0 * 0.621
            },
        ))
        add(OemPid(
            oemKey = "wheel_speed_lr",
            label = "WHEEL LR",
            unit = "mph",
            commands = listOf("ATSH7E4", "22408B"),
            parser = { raw ->
                val bytes = udsPayload(raw, "408B") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 64.0 * 0.621
            },
        ))
        add(OemPid(
            oemKey = "wheel_speed_rr",
            label = "WHEEL RR",
            unit = "mph",
            commands = listOf("ATSH7E4", "22408C"),
            parser = { raw ->
                val bytes = udsPayload(raw, "408C") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 64.0 * 0.621
            },
        ))
    }
}
