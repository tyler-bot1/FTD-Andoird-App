package com.fullthrottlediag.app.core.bt.oem

/**
 * Volkswagen Audi Group (VW, Audi, Skoda, SEAT, Porsche) UDS dictionary.
 *
 * VAG ECMs use UDS over CAN with header 7E0/7E8 on most platforms (MQB / MLB / J1).
 * The DIDs here mirror the common VCDS / OBDeleven measuring blocks.
 */
object VagEnhancedProvider : OemPidProvider {
    override val makeFamily = "vag"
    override val displayName = "VW / Audi / Skoda / SEAT (VAG)"
    override val wmiPrefixes = setOf(
        // Volkswagen / Audi / Skoda / SEAT / Porsche. NOTE: "WBA" is owned by
        // BMW, not VAG — kept off this list intentionally so BmwEnhancedProvider
        // wins on BMW VINs.
        "WVW", "WV1", "WV2", "WAU", "WA1", "WAV", "TMB", "VSS", "VWV",
        "1V2", "3VW", "3VV", "9BW", "WP0", "WP1",
    )

    private val pcm = "ATSH7E0"

    override val pids: List<OemPid> = buildList {
        for (cyl in 1..6) {
            val did = String.format("F40%X", cyl)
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

        // Boost (turbo) — desired vs actual
        add(OemPid(
            oemKey = "boost_desired",
            label = "BOOST DES",
            unit = "kPa",
            commands = listOf(pcm, "22F438"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F438") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))
        add(OemPid(
            oemKey = "boost_actual",
            label = "BOOST ACT",
            unit = "kPa",
            commands = listOf(pcm, "22F439"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F439") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))

        // Cam phaser intake bank 1 — ACT and DES (P0011 / P0014 diagnostic
        // pair). Mismatch > a few degrees = phaser sticking, oil control
        // valve fault, or low oil pressure to the phaser.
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

        // Lambda actual / commanded — VAG runs lambda (λ) directly rather than
        // raw AFR. λ < 1 = rich, λ > 1 = lean. Commanded vs actual gap is the
        // same diagnostic story as STFT/LTFT but on a faster sample window.
        add(OemPid(
            oemKey = "lambda_actual_b1",
            label = "LAMBDA ACT B1",
            unit = "λ",
            commands = listOf(pcm, "22F405"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F405") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) * 0.0000305 + 0.5
            },
        ))
        add(OemPid(
            oemKey = "lambda_commanded_b1",
            label = "LAMBDA CMD B1",
            unit = "λ",
            commands = listOf(pcm, "22F406"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F406") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) * 0.0000305 + 0.5
            },
        ))

        // Turbo charge pressure model — what the OEM controller *expected*
        // boost to be vs the actual boost reported above. Persistent
        // model-vs-actual gap = leaking charge pipe, wastegate actuator
        // calibration drift, or turbo wear.
        add(OemPid(
            oemKey = "boost_model",
            label = "BOOST MODEL",
            unit = "kPa",
            commands = listOf(pcm, "22F43A"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F43A") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0
            },
        ))

        // Per-bank knock retard (V engines / VR6)
        add(OemPid(
            oemKey = "knock_retard_b1",
            label = "KNOCK RETARD B1",
            unit = "°",
            commands = listOf(pcm, "22F440"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F440") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))
        add(OemPid(
            oemKey = "knock_retard_b2",
            label = "KNOCK RETARD B2",
            unit = "°",
            commands = listOf(pcm, "22F441"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F441") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // DSG / S tronic / Tiptronic gear (TCM at 7E1/7E9 on most VAG).
        add(OemPid(
            oemKey = "trans_gear_actual",
            label = "TRANS GEAR ACT",
            unit = "gear",
            commands = listOf("ATSH7E1", "22F443"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F443") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))

        // Catalyst temperatures — OEM fallback.
        add(OemPid(
            oemKey = "cat_temp_b1s1",
            label = "CAT B1S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "22F460"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F460") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b2s1",
            label = "CAT B2S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "22F461"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F461") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))

        // Cam/crank correlation error — timing chain diagnosis.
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

        // Transmission oil temp (DSG / S tronic).
        add(OemPid(
            oemKey = "trans_oil_temp",
            label = "DSG TEMP",
            unit = "°C",
            commands = listOf("ATSH7E1", "22F444"),
            parser = { raw ->
                val bytes = udsPayload(raw, "F444") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))
    }
}
