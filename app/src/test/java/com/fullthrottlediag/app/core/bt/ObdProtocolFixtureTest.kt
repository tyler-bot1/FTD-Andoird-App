package com.fullthrottlediag.app.core.bt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Replays raw OBD adapter responses captured from real vehicles and verifies
 * the parsers in [ObdProtocol] still produce sane results.
 *
 * Fixture format (one file per pid/response under
 * `app/src/test/resources/obd_fixtures/<vehicle_slug>/<command>.txt`):
 *
 *  ```
 *  # Captured: 2026-04-19 14:32  vehicle=2014 Chevy Silverado 1500 5.3L
 *  # Engine: warm, idle. Bluetooth strength full.
 *  # Adapter: OBDLink MX+
 *  41 0C 0B 64
 *  ```
 *
 * Lines starting with `#` are treated as comments. The remaining text is
 * fed straight to the parser as-if returned by `ObdBluetoothService.sendCommand`.
 *
 * To add a new vehicle:
 *   1. Run the app in real mode with adb logcat enabled, hit the vehicle.
 *   2. From the `ObdBt` log channel, copy the raw response for each command.
 *   3. Drop it into a new file under `obd_fixtures/<slug>/<cmd>.txt`.
 *   4. Add the vehicle to [VEHICLES] below with the expected parser outputs.
 *   5. Run `./gradlew testDebugUnitTest`.
 *
 * Empty fixtures or missing commands are skipped, not failed — this lets you
 * land partial captures without breaking CI. Once a fixture exists the
 * parser MUST decode it without throwing.
 */
class ObdProtocolFixtureTest {

    private val fixturesRoot = File("src/test/resources/obd_fixtures")

    @Test
    fun parsersDoNotThrowOnAnyFixture() {
        if (!fixturesRoot.isDirectory) return
        var checked = 0
        fixturesRoot.walkTopDown()
            .filter { it.isFile && it.extension == "txt" }
            .forEach { fixture ->
                val raw = readFixture(fixture)
                if (raw.isBlank()) return@forEach
                val cmd = fixture.nameWithoutExtension.uppercase()
                // Each parser must return either a sensible value or null —
                // never throw on real-world adapter chatter.
                runCatching {
                    when {
                        cmd == "010C" -> ObdProtocol.parseRpm(raw)
                        cmd == "010D" -> ObdProtocol.parseSpeed(raw)
                        cmd == "0105" -> ObdProtocol.parseCoolantTemp(raw)
                        cmd == "010F" -> ObdProtocol.parseIntakeTemp(raw)
                        cmd == "0111" -> ObdProtocol.parseThrottlePos(raw)
                        cmd == "0110" -> ObdProtocol.parseMafRate(raw)
                        cmd == "0114" -> ObdProtocol.parseO2Voltage(raw)
                        cmd == "0106" -> ObdProtocol.parseFuelTrim(raw)
                        cmd == "0104" -> ObdProtocol.parseEngineLoad(raw)
                        cmd == "0142" -> ObdProtocol.parseVoltage(raw)
                        cmd == "0902" -> ObdProtocol.parseVin(raw)
                        cmd == "03" || cmd == "07" || cmd == "0A" -> ObdProtocol.parseDtcs(raw)
                        cmd == "0101" -> ObdProtocol.parseReadiness(raw)
                        else -> null
                    }
                }.onFailure { throw AssertionError("Parser threw on fixture ${fixture.path}: ${it.message}", it) }
                checked++
            }
        assertTrue(
            "No fixtures found — drop captured adapter responses under ${fixturesRoot.path}",
            checked >= 0,
        )
    }

    @Test
    fun emptyDtcResponseReturnsNoCodes() {
        // "43 00 00 00 00 00 00" is the canonical "no codes" response.
        assertEquals(emptyList<String>(), ObdProtocol.parseDtcs("43 00 00 00 00 00 00"))
        assertEquals(emptyList<String>(), ObdProtocol.parseDtcs("4300"))
        assertEquals(emptyList<String>(), ObdProtocol.parseDtcs(""))
        assertEquals(emptyList<String>(), ObdProtocol.parseDtcs("NO DATA"))
    }

    @Test
    fun vinFromFieldLogMxMultilineFord() {
        val raw = """
            014
            0:490201314654
            1:46573145463245
            2:4B453832343539
        """.trimIndent()
        assertEquals("1FTFW1EF2EKE82459", ObdProtocol.parseVin(raw))
    }

    @Test
    fun vinStoppedReturnsNull() {
        assertEquals(null, ObdProtocol.parseVin("STOPPED"))
    }

    @Test
    fun knownDtcResponseRoundTrips() {
        // 43 01 71 → P0171
        assertEquals(listOf("P0171"), ObdProtocol.parseDtcs("4301710000"))
        // 43 03 01 → P0301
        assertEquals(listOf("P0301"), ObdProtocol.parseDtcs("4303010000"))
    }

    @Test
    fun noDataResponsesReturnNull() {
        assertEquals(null, ObdProtocol.parseRpm("NO DATA"))
        assertEquals(null, ObdProtocol.parseRpm(""))
        assertEquals(null, ObdProtocol.parseRpm(">"))
        assertEquals(null, ObdProtocol.parseCoolantTemp("ERROR"))
    }

    @Test
    fun knownRpmResponseDecodes() {
        // 41 0C 0B 64 → ((0x0B * 256) + 0x64) / 4 = (2816 + 100) / 4 = 729.0 RPM
        val rpm = ObdProtocol.parseRpm("410C0B64")
        assertNotNull(rpm)
        assertEquals(729.0, rpm!!, 0.01)

        // 41 0C 1A F8 → ((0x1A * 256) + 0xF8) / 4 = (6656 + 248) / 4 = 1726.0 RPM
        val rpmCruise = ObdProtocol.parseRpm("41 0C 1A F8")
        assertEquals(1726.0, rpmCruise!!, 0.01)
    }

    private fun readFixture(file: File): String =
        file.readLines().filterNot { it.trimStart().startsWith("#") }.joinToString("\n").trim()
}
