package com.fullthrottlediag.app.core.bt.oem

/**
 * Hyundai / Kia / Genesis enhanced PID dictionary.
 *
 * Hyundai Motor Group ECMs respond to UDS mode 22 on header 7E0/7E8 across
 * the GDi / Theta II / Lambda II / Smartstream platforms. The DID set here is
 * lifted from the GDS (Global Diagnostic System) / Carman dictionaries and
 * focuses on the data techs need for the platform's well-known failure modes:
 * Theta II rod-bearing-related misfire patterns, GDi knock retard, and CVVT /
 * dual-CVVT phaser tracking.
 */
object HyundaiKiaEnhancedProvider : OemPidProvider {
    override val makeFamily = "hyundai_kia"
    override val displayName = "Hyundai / Kia / Genesis"
    override val wmiPrefixes = setOf(
        // Hyundai
        "5NM", "5NP", "5XX", "5XY", "KMH", "KM8", "KMF", "KMJ",
        // Kia
        "5XX", "5XY", "KNA", "KND", "KNF", "KNH", "KNM", "U5Y", "U6Y",
        // Genesis
        "KMT", "KMU",
    )

    private val pcm = "ATSH7E0"
    private val tcm = "ATSH7E1"

    override val pids: List<OemPid> = buildList {
        // Misfire counters — cylinders 1-6 (4-cyl Theta II / Smartstream and
        // 6-cyl Lambda II V6 / Tau V8 max usage).
        for (cyl in 1..8) {
            val did = String.format("11%02X", 0xE0 + cyl - 1)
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

        // CVVT — intake / exhaust phaser actual + desired bank 1
        add(OemPid(
            oemKey = "cam_intake_b1_actual",
            label = "CVVT INT B1 ACT",
            unit = "°",
            commands = listOf(pcm, "221180"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1180") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_intake_b1_desired",
            label = "CVVT INT B1 DES",
            unit = "°",
            commands = listOf(pcm, "221181"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1181") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_exhaust_b1_actual",
            label = "CVVT EXH B1 ACT",
            unit = "°",
            commands = listOf(pcm, "221182"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1182") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_exhaust_b1_desired",
            label = "CVVT EXH B1 DES",
            unit = "°",
            commands = listOf(pcm, "221183"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1183") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Knock retard summary + per-bank
        add(OemPid(
            oemKey = "knock_retard",
            label = "KNOCK RETARD",
            unit = "°",
            commands = listOf(pcm, "221190"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1190") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b1",
            label = "KNOCK RETARD B1",
            unit = "°",
            commands = listOf(pcm, "221191"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1191") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b2",
            label = "KNOCK RETARD B2",
            unit = "°",
            commands = listOf(pcm, "221192"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1192") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // GDi turbo (1.6T / 2.0T / 3.3T) — boost actual / desired
        add(OemPid(
            oemKey = "boost_actual",
            label = "BOOST ACT",
            unit = "kPa",
            commands = listOf(pcm, "2211A0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11A0") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))
        add(OemPid(
            oemKey = "boost_desired",
            label = "BOOST DES",
            unit = "kPa",
            commands = listOf(pcm, "2211A1"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11A1") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))

        // GDi high pressure fuel pump
        add(OemPid(
            oemKey = "hpfp_actual",
            label = "HPFP ACT",
            unit = "bar",
            commands = listOf(pcm, "2211B0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11B0") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))
        add(OemPid(
            oemKey = "hpfp_desired",
            label = "HPFP DES",
            unit = "bar",
            commands = listOf(pcm, "2211B1"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11B1") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))

        // 8-speed automatic / DCT — TCM at 7E1
        add(OemPid(
            oemKey = "trans_gear_commanded",
            label = "TRANS GEAR CMD",
            unit = "gear",
            commands = listOf(tcm, "2211C0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11C0") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))
        add(OemPid(
            oemKey = "trans_gear_actual",
            label = "TRANS GEAR ACT",
            unit = "gear",
            commands = listOf(tcm, "2211C1"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11C1") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))
        add(OemPid(
            oemKey = "trans_oil_temp",
            label = "TRANS OIL TEMP",
            unit = "°C",
            commands = listOf(tcm, "2211C2"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11C2") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Cooling fan duty
        add(OemPid(
            oemKey = "cooling_fan_duty",
            label = "FAN DUTY",
            unit = "%",
            commands = listOf(pcm, "2211D0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11D0") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // Catalyst temperatures — OEM fallback.
        add(OemPid(
            oemKey = "cat_temp_b1s1",
            label = "CAT B1S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "2211F0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11F0") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b2s1",
            label = "CAT B2S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "2211F1"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11F1") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))

        // Cam/crank correlation error — Theta II / Smartstream diagnosis.
        add(OemPid(
            oemKey = "cam_crank_correlation",
            label = "CAM/CRANK ERR",
            unit = "°",
            commands = listOf(pcm, "221185"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1185") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Ambient air temp — OEM fallback.
        add(OemPid(
            oemKey = "ambient_temp_oem",
            label = "AMBIENT (OEM)",
            unit = "°C",
            commands = listOf(pcm, "2211F5"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11F5") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Intake air temp — OEM fallback.
        add(OemPid(
            oemKey = "intake_temp_oem",
            label = "INTAKE (OEM)",
            unit = "°C",
            commands = listOf(pcm, "2211F6"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11F6") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))
    }
}
