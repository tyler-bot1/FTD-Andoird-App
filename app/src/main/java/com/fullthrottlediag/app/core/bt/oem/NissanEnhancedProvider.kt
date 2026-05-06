package com.fullthrottlediag.app.core.bt.oem

/**
 * Nissan / Infiniti enhanced PID dictionary.
 *
 * Nissan ECMs respond to UDS mode 22 on header 7E0/7E8 on most CAN-equipped
 * platforms (2007+). The DID set here mirrors the Consult III dictionary that
 * field tools use — VVEL / CVTC actuals, knock retard, CVT ratio (where
 * applicable), and the AAC/IACV idle valve.
 *
 * The CVT line items are particularly useful: Jatco CVT failures are a top
 * Nissan / Infiniti diagnosis path, and the CVT ratio + temperature live data
 * is the difference between a confident judder diagnosis and guesswork.
 */
object NissanEnhancedProvider : OemPidProvider {
    override val makeFamily = "nissan"
    override val displayName = "Nissan / Infiniti"
    override val wmiPrefixes = setOf(
        // Nissan
        "1N4", "1N6", "3N1", "3N6", "3N8", "5N1", "JN1", "JN6", "JN8",
        // Infiniti
        "JNK", "JNR", "JNS", "JNX",
    )

    private val pcm = "ATSH7E0"
    private val tcm = "ATSH7E1"

    override val pids: List<OemPid> = buildList {
        // Misfire counters — cylinders 1-8 (covers 4 / 6 / 8 cyl).
        for (cyl in 1..8) {
            val did = String.format("11%02X", 0xC0 + cyl - 1)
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

        // CVTC (Continuously Variable valve Timing Control) — intake bank 1
        add(OemPid(
            oemKey = "cam_intake_b1_actual",
            label = "CVTC INT B1 ACT",
            unit = "°",
            commands = listOf(pcm, "221130"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1130") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_intake_b1_desired",
            label = "CVTC INT B1 DES",
            unit = "°",
            commands = listOf(pcm, "221131"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1131") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // VVEL lift control (350Z / 370Z / Q50) — actual vs target lift
        add(OemPid(
            oemKey = "vvel_actual",
            label = "VVEL ACT",
            unit = "°",
            commands = listOf(pcm, "221140"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1140") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0
            },
        ))

        // Per-bank knock retard
        add(OemPid(
            oemKey = "knock_retard_b1",
            label = "KNOCK RETARD B1",
            unit = "°",
            commands = listOf(pcm, "221150"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1150") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b2",
            label = "KNOCK RETARD B2",
            unit = "°",
            commands = listOf(pcm, "221151"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1151") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // AAC (Auxiliary Air Control) idle valve position — Nissan-specific
        // idle hunting / stall diagnosis.
        add(OemPid(
            oemKey = "idle_air_control_position",
            label = "AAC POSITION",
            unit = "step",
            commands = listOf(pcm, "221160"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1160") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))

        // CVT (Jatco) ratio + temp — TCM at 7E1
        add(OemPid(
            oemKey = "cvt_ratio",
            label = "CVT RATIO",
            unit = "ratio",
            commands = listOf(tcm, "221180"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1180") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 1000.0
            },
        ))
        add(OemPid(
            oemKey = "cvt_temp",
            label = "CVT TEMP",
            unit = "°C",
            commands = listOf(tcm, "221181"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1181") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cvt_line_pressure",
            label = "CVT LINE PRESS",
            unit = "kPa",
            commands = listOf(tcm, "221182"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1182") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))

        // Cooling fan duty
        add(OemPid(
            oemKey = "cooling_fan_duty",
            label = "FAN DUTY",
            unit = "%",
            commands = listOf(pcm, "221172"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1172") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // Catalyst temperatures — OEM fallback.
        add(OemPid(
            oemKey = "cat_temp_b1s1",
            label = "CAT B1S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221170"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1170") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b2s1",
            label = "CAT B2S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221171"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1171") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))

        // Cam/crank correlation error — CVTC diagnosis.
        add(OemPid(
            oemKey = "cam_crank_correlation",
            label = "CAM/CRANK ERR",
            unit = "°",
            commands = listOf(pcm, "221135"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1135") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Ambient air temp — OEM fallback.
        add(OemPid(
            oemKey = "ambient_temp_oem",
            label = "AMBIENT (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221165"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1165") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Intake air temp — OEM fallback.
        add(OemPid(
            oemKey = "intake_temp_oem",
            label = "INTAKE (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221166"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1166") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))
    }
}
