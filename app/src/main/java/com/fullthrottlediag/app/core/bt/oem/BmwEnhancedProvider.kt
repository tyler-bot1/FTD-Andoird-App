package com.fullthrottlediag.app.core.bt.oem

/**
 * BMW (and BMW-built MINI) enhanced PID dictionary.
 *
 * BMW DME modules respond to UDS mode 22 on header 7E0/7E8 on F-series and
 * later G-series platforms (E-series uses an older D-CAN protocol with mostly
 * compatible mode 22 IDs but a different routing — supported via the same
 * header here, which works on most E9x / E6x DMEs the MX+ encounters).
 *
 * The PID set here mirrors the common ISTA / Bimmercode dictionary covering
 * Vanos (cam phaser) actual/desired, charge air pressure, knock retard, and
 * the high-pressure fuel pump (HPFP) parameters that drive most BMW DI
 * driveability complaints.
 */
object BmwEnhancedProvider : OemPidProvider {
    override val makeFamily = "bmw"
    override val displayName = "BMW / MINI"
    override val wmiPrefixes = setOf(
        // BMW
        "WBA", "WBS", "WBX", "WBY", "WBV", "5UX", "5YM", "4US", "5UM",
        // MINI (BMW-built)
        "WMW", "WMZ",
    )

    private val dme = "ATSH7E0"

    override val pids: List<OemPid> = buildList {
        // Misfire counters — cylinders 1-8 (covers I4, I6, V8, S/M motors).
        // BMW exposes cylinder-based misfire counts at DID 0xC100 + cyl - 1.
        for (cyl in 1..8) {
            val did = String.format("C1%02X", cyl - 1)
            add(OemPid(
                oemKey = "misfire_cyl_$cyl",
                label = "MISFIRE CYL $cyl",
                unit = "ct",
                commands = listOf(dme, "22$did"),
                parser = { raw ->
                    val bytes = udsPayload(raw, did) ?: return@OemPid null
                    if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
                },
            ))
        }

        // Vanos — intake / exhaust phaser actual + desired bank 1
        add(OemPid(
            oemKey = "cam_intake_b1_actual",
            label = "VANOS INT B1 ACT",
            unit = "°",
            commands = listOf(dme, "22D070"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D070") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_intake_b1_desired",
            label = "VANOS INT B1 DES",
            unit = "°",
            commands = listOf(dme, "22D071"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D071") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_exhaust_b1_actual",
            label = "VANOS EXH B1 ACT",
            unit = "°",
            commands = listOf(dme, "22D072"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D072") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_exhaust_b1_desired",
            label = "VANOS EXH B1 DES",
            unit = "°",
            commands = listOf(dme, "22D073"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D073") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Charge air pressure (boost) — N20 / N54 / N55 / B58 / S55 / S58
        add(OemPid(
            oemKey = "boost_actual",
            label = "BOOST ACT",
            unit = "kPa",
            commands = listOf(dme, "22D080"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D080") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))
        add(OemPid(
            oemKey = "boost_desired",
            label = "BOOST DES",
            unit = "kPa",
            commands = listOf(dme, "22D081"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D081") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))

        // Wastegate position (electric WG on B58 / S58, vacuum WG on N54)
        add(OemPid(
            oemKey = "wastegate_position",
            label = "WG POS",
            unit = "%",
            commands = listOf(dme, "22D082"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D082") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // Per-bank knock retard (V engines + I6 banks treated as "front/rear").
        add(OemPid(
            oemKey = "knock_retard_b1",
            label = "KNOCK RETARD B1",
            unit = "°",
            commands = listOf(dme, "22D090"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D090") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b2",
            label = "KNOCK RETARD B2",
            unit = "°",
            commands = listOf(dme, "22D091"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D091") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // High Pressure Fuel Pump (HPFP) actual / desired pressure — BMW
        // direct-injection diagnostic gold standard. Persistent gap → HPFP
        // wear (N54 cluster) or low-pressure fuel pump fault.
        add(OemPid(
            oemKey = "hpfp_actual",
            label = "HPFP ACT",
            unit = "bar",
            commands = listOf(dme, "22D0A0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D0A0") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))
        add(OemPid(
            oemKey = "hpfp_desired",
            label = "HPFP DES",
            unit = "bar",
            commands = listOf(dme, "22D0A1"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D0A1") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))

        // Lambda actual / commanded bank 1 (BMW reports λ directly)
        add(OemPid(
            oemKey = "lambda_actual_b1",
            label = "LAMBDA ACT B1",
            unit = "λ",
            commands = listOf(dme, "22D0B0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D0B0") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 32768.0
            },
        ))

        // Cooling fan PWM
        add(OemPid(
            oemKey = "cooling_fan_duty",
            label = "FAN DUTY",
            unit = "%",
            commands = listOf(dme, "22D0C0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D0C0") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // Oil temperature — BMW reports via DME, separate from coolant temp
        add(OemPid(
            oemKey = "oil_temp_dme",
            label = "OIL TEMP",
            unit = "°C",
            commands = listOf(dme, "22D0C1"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D0C1") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Catalyst temperatures — OEM fallback.
        add(OemPid(
            oemKey = "cat_temp_b1s1",
            label = "CAT B1S1 (OEM)",
            unit = "°C",
            commands = listOf(dme, "22D0D0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D0D0") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b2s1",
            label = "CAT B2S1 (OEM)",
            unit = "°C",
            commands = listOf(dme, "22D0D1"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D0D1") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))

        // Cam/crank variance — Vanos fault diagnosis.
        add(OemPid(
            oemKey = "cam_crank_correlation",
            label = "CAM/CRANK ERR",
            unit = "°",
            commands = listOf(dme, "22D075"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D075") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Ambient air temp — OEM fallback.
        add(OemPid(
            oemKey = "ambient_temp_oem",
            label = "AMBIENT (OEM)",
            unit = "°C",
            commands = listOf(dme, "22D0C5"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D0C5") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Intake air temp — OEM fallback.
        add(OemPid(
            oemKey = "intake_temp_oem",
            label = "INTAKE (OEM)",
            unit = "°C",
            commands = listOf(dme, "22D0C6"),
            parser = { raw ->
                val bytes = udsPayload(raw, "D0C6") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))
    }
}
