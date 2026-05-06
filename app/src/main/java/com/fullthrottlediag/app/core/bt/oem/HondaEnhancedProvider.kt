package com.fullthrottlediag.app.core.bt.oem

/**
 * Honda / Acura enhanced PID dictionary.
 *
 * Honda PCMs respond to UDS mode 22 on header 7E0/7E8 (CAN-bus equipped Hondas
 * 2008+). Earlier KWP-based vehicles (pre-2008 Civic / Accord / Element) are
 * out of scope for this provider — they use a different protocol the MX+ can
 * still talk to but with a separate header / framing scheme.
 *
 * The DID set here is the common HDS / MVCI dictionary covering misfire
 * counters, VTC/VTEC actuals, knock retard, and the EVAP large-leak strategy
 * Honda is famous for failing.
 */
object HondaEnhancedProvider : OemPidProvider {
    override val makeFamily = "honda"
    override val displayName = "Honda / Acura"
    override val wmiPrefixes = setOf(
        // Honda — North America assembled + Japanese imports
        "1HG", "2HG", "2HK", "2HJ", "5J6", "5J8", "5FN", "5FR", "5FP",
        "JHM", "JHL", "JHF", "19X", "19U", "19V", "19W", "19Y",
        // Acura
        "SHH", "JH4",
    )

    private val pcm = "ATSH7E0"  // Engine PCM — primary on every CAN-bus Honda
    private val tcm = "ATSH7E1"  // Transmission control module (when present)

    override val pids: List<OemPid> = buildList {
        // Misfire counters — cylinders 1-6 (Honda V6 / I4). Honda uses the
        // 0x1180 + cylinder index range on most modern PCMs.
        for (cyl in 1..6) {
            val did = String.format("11%02X", 0x80 + cyl - 1)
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

        // VTC (Variable Timing Control) — intake cam actual / desired bank 1.
        // P0341/P0344 family on Honda points here, plus Earth-Dreams J35 V6.
        add(OemPid(
            oemKey = "cam_intake_b1_actual",
            label = "VTC INT B1 ACT",
            unit = "°",
            commands = listOf(pcm, "221196"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1196") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))
        add(OemPid(
            oemKey = "cam_intake_b1_desired",
            label = "VTC INT B1 DES",
            unit = "°",
            commands = listOf(pcm, "221197"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1197") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // VTEC engagement state (0/1) — many techs want to verify VTEC is
        // actually engaging during high-RPM testing.
        add(OemPid(
            oemKey = "vtec_engaged",
            label = "VTEC ENGAGED",
            unit = "0/1",
            commands = listOf(pcm, "221198"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1198") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble()
            },
        ))

        // Knock retard summary
        add(OemPid(
            oemKey = "knock_retard",
            label = "KNOCK RETARD",
            unit = "°",
            commands = listOf(pcm, "2211A0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11A0") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 4.0
            },
        ))

        // EVAP fuel tank pressure (Honda's notoriously sensitive system)
        add(OemPid(
            oemKey = "ftp_kpa",
            label = "FTP",
            unit = "kPa",
            commands = listOf(pcm, "2211B4"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11B4") ?: return@OemPid null
                if (bytes.size < 2) null else (((bytes[0] * 256.0) + bytes[1]) - 32768.0) / 100.0
            },
        ))

        // i-VTM4 / SH-AWD torque distribution for Acura (shows rear axle
        // torque %, useful when diagnosing AWD complaints).
        add(OemPid(
            oemKey = "rear_torque_pct",
            label = "REAR TORQUE %",
            unit = "%",
            commands = listOf("ATSH7E2", "2211C0"),
            parser = { raw ->
                val bytes = udsPayload(raw, "11C0") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))

        // VTC exhaust cam — Earth-Dreams V6 (J35Y6 / J35Y8) + 1.5T / 2.0T.
        // DID 0x119A on most modern Hondas; provisional and will skip after a
        // few NRC responses on PCMs that don't expose it.
        add(OemPid(
            oemKey = "cam_exhaust_b1_actual",
            label = "VTC EXH B1 ACT",
            unit = "°",
            commands = listOf(pcm, "22119A"),
            parser = { raw ->
                val bytes = udsPayload(raw, "119A") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Engine torque (actual / desired) — Honda HDS DIDs in the 0x110x
        // range. 2 bytes scaled in Nm, signed.
        add(OemPid(
            oemKey = "engine_torque_actual",
            label = "ENGINE TQ ACT",
            unit = "Nm",
            commands = listOf(pcm, "22110F"),
            parser = { raw ->
                val bytes = udsPayload(raw, "110F") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) - 32768.0
            },
        ))
        add(OemPid(
            oemKey = "engine_torque_desired",
            label = "ENGINE TQ DES",
            unit = "Nm",
            commands = listOf(pcm, "221110"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1110") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) - 32768.0
            },
        ))

        // ── TCM (header 0x7E1) — input + output shaft speeds + ATF temp.
        // 2021 Pilot / Ridgeline / Passport use the ZF 9HP-style 9AT; input
        // shaft speed lives at DID 0x1003, output at 0x1004 in the Honda
        // address map. Values are 2-byte big-endian RPM.
        add(OemPid(
            oemKey = "trans_input_rpm",
            label = "TRANS IN",
            unit = "rpm",
            commands = listOf(tcm, "221003"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1003") ?: return@OemPid null
                if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
            },
        ))
        add(OemPid(
            oemKey = "trans_output_rpm",
            label = "TRANS OUT",
            unit = "rpm",
            commands = listOf(tcm, "221004"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1004") ?: return@OemPid null
                if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
            },
        ))
        add(OemPid(
            oemKey = "trans_oil_temp",
            label = "ATF TEMP",
            unit = "°C",
            commands = listOf(tcm, "221101"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1101") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // ── Maintenance Minder. Honda packs the sub-code (A/B) plus the
        // numeric items (1..6) into a single 16-bit word at PCM DID 0x1F00.
        // High nibble = sub-code (A=1, B=2), low 12 bits = bitmask of items.
        // We expose it as a numeric "code" the UI translates to a label like
        // B12 / A1 / B17 etc.
        add(OemPid(
            oemKey = "maintenance_minder_code",
            label = "MAINT MINDER",
            unit = "code",
            commands = listOf(pcm, "221F00"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1F00") ?: return@OemPid null
                if (bytes.size < 2) null else (bytes[0] * 256.0) + bytes[1]
            },
        ))

        // Oil life remaining (%) — Honda DID 0x1F01 byte 0, scaled 0..100.
        add(OemPid(
            oemKey = "oil_life_percent",
            label = "OIL LIFE",
            unit = "%",
            commands = listOf(pcm, "221F01"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1F01") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0].toDouble().coerceIn(0.0, 100.0)
            },
        ))

        // Catalyst temperatures — OEM fallback for Mode 01 PIDs 3C-3F.
        add(OemPid(
            oemKey = "cat_temp_b1s1",
            label = "CAT B1S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221140"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1140") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))
        add(OemPid(
            oemKey = "cat_temp_b2s1",
            label = "CAT B2S1 (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221141"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1141") ?: return@OemPid null
                if (bytes.size < 2) null else ((bytes[0] * 256.0) + bytes[1]) / 10.0 - 40.0
            },
        ))

        // Cam/crank correlation error — VTC chain diagnosis.
        add(OemPid(
            oemKey = "cam_crank_correlation",
            label = "CAM/CRANK ERR",
            unit = "°",
            commands = listOf(pcm, "221199"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1199") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] / 2.0 - 64.0
            },
        ))

        // Ambient air temp — OEM fallback when Mode 01 PID 0x46 not supported.
        add(OemPid(
            oemKey = "ambient_temp_oem",
            label = "AMBIENT (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221130"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1130") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Intake air temp — OEM fallback.
        add(OemPid(
            oemKey = "intake_temp_oem",
            label = "INTAKE (OEM)",
            unit = "°C",
            commands = listOf(pcm, "221131"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1131") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] - 40.0
            },
        ))

        // Throttle / APP fallback via Honda mode-22 in case the PCM doesn't
        // honor Mode 01 PIDs 0x11 / 0x49 (rare — but seen on some 2018+ Honda
        // CAN-FD setups when the gateway filters mode 01 to UDS-only).
        add(OemPid(
            oemKey = "throttle_pos_oem",
            label = "THROTTLE (OEM)",
            unit = "%",
            commands = listOf(pcm, "221107"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1107") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))
        add(OemPid(
            oemKey = "accel_pedal_oem",
            label = "APP D (OEM)",
            unit = "%",
            commands = listOf(pcm, "221108"),
            parser = { raw ->
                val bytes = udsPayload(raw, "1108") ?: return@OemPid null
                if (bytes.isEmpty()) null else bytes[0] * 100.0 / 255.0
            },
        ))
    }
}
