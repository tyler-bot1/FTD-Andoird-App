package com.fullthrottlediag.app.core.bt.oem

/**
 * Chrysler / Dodge / Jeep / Ram / RAM (FCA / Stellantis) enhanced PID dictionary.
 *
 * SGW-protected vehicles (2018+) need a Security Gateway bypass — that work is OUT
 * of scope for this phase. On older or unlocked SGW vehicles, mode 22 on header
 * 7E0/7E8 returns Hemi misfire counters, cam phaser data, and turbo PIDs (Hellcat).
 */
object ChryslerEnhancedProvider : OemPidProvider {
    override val makeFamily = "fca"
    override val displayName = "Chrysler / Dodge / Jeep / Ram (FCA)"
    override val wmiPrefixes = setOf(
        "1C3", "1C4", "1C6", "1C8", "1D3", "1D4", "1D7", "1D8", "1J4", "1J8",
        "2C3", "2C4", "2C8", "2D3", "2D4", "2D8", "3C3", "3C4", "3C6", "3C8",
        "3D3", "3D4", "3D7", "WD3", "WD5", "ZAC",
    )

    private val pcm = "ATSH7E0"

    override val pids: List<OemPid> = buildList {
        for (cyl in 1..8) {
            val did = String.format("FB%02X", cyl)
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

        // MDS (cylinder deactivation) state — 4 vs 8 cyl
        add(OemPid(
            oemKey = "mds_active",
            label = "MDS ACTIVE",
            unit = "0/1",
            commands = listOf(pcm, "22F2A0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F2A0") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))

        // Hellcat / Trackhawk supercharger boost (DIES boost on diesels)
        add(OemPid(
            oemKey = "boost_actual",
            label = "BOOST ACT",
            unit = "psi",
            commands = listOf(pcm, "22F4B0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F4B0") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "boost_desired",
            label = "BOOST DES",
            unit = "psi",
            commands = listOf(pcm, "22F4B1"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F4B1") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // Knock retard summary + per-bank — applies to all Hemi V8 / Pentastar V6.
        add(OemPid(
            oemKey = "knock_retard",
            label = "KNOCK RETARD",
            unit = "°",
            commands = listOf(pcm, "22F44A"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F44A") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b1",
            label = "KNOCK RETARD B1",
            unit = "°",
            commands = listOf(pcm, "22F44B"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F44B") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b2",
            label = "KNOCK RETARD B2",
            unit = "°",
            commands = listOf(pcm, "22F44C"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F44C") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // Cam target / actual — bank 1 (P0011/P0014 family on Pentastar/Hemi).
        add(OemPid(
            oemKey = "cam_intake_b1_actual",
            label = "CAM INT B1 ACT",
            unit = "°",
            commands = listOf(pcm, "22F420"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F420") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_intake_b1_desired",
            label = "CAM INT B1 DES",
            unit = "°",
            commands = listOf(pcm, "22F421"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F421") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Bank 2 cam target / actual (Hemi V8, Pentastar V6).
        add(OemPid(
            oemKey = "cam_intake_b2_actual",
            label = "CAM INT B2 ACT",
            unit = "°",
            commands = listOf(pcm, "22F422"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F422") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_intake_b2_desired",
            label = "CAM INT B2 DES",
            unit = "°",
            commands = listOf(pcm, "22F423"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F423") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Cooling fan duty cycle — relevant on Hemi MDS engines that pull a
        // lot of heat into the radiator under city load.
        add(OemPid(
            oemKey = "cooling_fan_duty",
            label = "FAN DUTY",
            unit = "%",
            commands = listOf(pcm, "22F4A2"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F4A2") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // Catalyst temperatures — OEM fallback.
        add(OemPid(
            oemKey = "cat_temp_b1s1",
            label = "CAT B1S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "22F430"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F430") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b2s1",
            label = "CAT B2S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "22F431"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F431") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))

        // Cam exhaust bank 1 — Hemi / Pentastar exhaust phaser.
        add(OemPid(
            oemKey = "cam_exhaust_b1_actual",
            label = "CAM EXH B1 ACT",
            unit = "°",
            commands = listOf(pcm, "22F424"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F424") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Cam/crank correlation error.
        add(OemPid(
            oemKey = "cam_crank_correlation",
            label = "CAM/CRANK ERR",
            unit = "°",
            commands = listOf(pcm, "22F425"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F425") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Ambient air temp — OEM fallback.
        add(OemPid(
            oemKey = "ambient_temp_oem",
            label = "AMBIENT (OEM)",
            unit = "°C",
            commands = listOf(pcm, "22F410"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F410") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Intake air temp — OEM fallback.
        add(OemPid(
            oemKey = "intake_temp_oem",
            label = "INTAKE (OEM)",
            unit = "°C",
            commands = listOf(pcm, "22F411"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F411") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Transmission gear + temp (TCM at 7E1).
        add(OemPid(
            oemKey = "trans_gear_actual",
            label = "TRANS GEAR ACT",
            unit = "gear",
            commands = listOf("ATSH7E1", "22F450"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F450") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))
        add(OemPid(
            oemKey = "trans_oil_temp",
            label = "ATF TEMP",
            unit = "°C",
            commands = listOf("ATSH7E1", "22F451"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F451") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))
    }
}
