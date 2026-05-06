package com.fullthrottlediag.app.core.bt.oem

import com.fullthrottlediag.app.core.bt.oem.db.OemCommandDef
import com.fullthrottlediag.app.core.bt.oem.db.OemSignalDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GenericOemDecoderTest {

    // ── Ford VCT INT B1 ACT ────────────────────────────────────
    // DID 1130, 1 byte, multiplier=0.5, offset=-64
    // Raw response: "62 1130 80" → payload [0x80] = 128
    // value = 128 * 0.5 + (-64) = 0.0 degrees
    @Test
    fun ford_vctIntB1Actual_midRange() {
        val cmd = OemCommandDef(did = "1130", signals = listOf(vctSignal))
        val raw = "62113080"
        val result = GenericOemDecoder.decode(raw, cmd, vctSignal)
        assertNotNull(result)
        assertEquals(0.0, result!!, 0.01)
    }

    // payload [0x00] → 0 * 0.5 - 64 = -64.0
    @Test
    fun ford_vctIntB1Actual_minimum() {
        val cmd = OemCommandDef(did = "1130", signals = listOf(vctSignal))
        val raw = "62113000"
        val result = GenericOemDecoder.decode(raw, cmd, vctSignal)
        assertNotNull(result)
        assertEquals(-64.0, result!!, 0.01)
    }

    // payload [0xFF] → 255 * 0.5 - 64 = 63.5
    @Test
    fun ford_vctIntB1Actual_maximum() {
        val cmd = OemCommandDef(did = "1130", signals = listOf(vctSignal))
        val raw = "621130FF"
        val result = GenericOemDecoder.decode(raw, cmd, vctSignal)
        assertNotNull(result)
        assertEquals(63.5, result!!, 0.01)
    }

    // ── GM Misfire Counter ─────────────────────────────────────
    // DID 1100, 2 bytes big-endian, raw count
    // Raw: "62110000C8" → payload [0x00, 0xC8] = 200
    @Test
    fun gm_misfireCyl1_200counts() {
        val sig = OemSignalDef(
            oemKey = "misfire_cyl_1", label = "MISFIRE CYL 1", unit = "ct",
            bitIndex = 0, bitLength = 16, multiplier = 1.0, divisor = 1.0, offset = 0.0,
        )
        val cmd = OemCommandDef(did = "1100", signals = listOf(sig))
        val raw = "62110000C8"
        val result = GenericOemDecoder.decode(raw, cmd, sig)
        assertNotNull(result)
        assertEquals(200.0, result!!, 0.01)
    }

    // ── Hyundai IONIQ 5 multi-signal BMS frame ─────────────────
    // DID 0102: byte0-1 = voltage (16-bit * 0.1), byte2-3 = current (16-bit signed * 0.1)
    @Test
    fun ioniq5_batteryVoltage() {
        val voltageSig = OemSignalDef(
            oemKey = "hv_battery_voltage", label = "HV VOLTAGE", unit = "V",
            bitIndex = 0, bitLength = 16, multiplier = 0.1, divisor = 1.0, offset = 0.0,
            min = 0.0, max = 900.0,
        )
        val cmd = OemCommandDef(did = "0102", signals = listOf(voltageSig))
        // 0x1194 = 4500 → 4500 * 0.1 = 450.0V
        val raw = "62010211940000"
        val result = GenericOemDecoder.decode(raw, cmd, voltageSig)
        assertNotNull(result)
        assertEquals(450.0, result!!, 0.01)
    }

    @Test
    fun ioniq5_batteryCurrent_positive() {
        val currentSig = OemSignalDef(
            oemKey = "hv_battery_current", label = "HV CURRENT", unit = "A",
            bitIndex = 16, bitLength = 16, signed = true,
            multiplier = 0.1, divisor = 1.0, offset = 0.0,
            min = -500.0, max = 500.0,
        )
        val cmd = OemCommandDef(did = "0102", signals = listOf(currentSig))
        // voltage bytes [0x11,0x94], current bytes [0x00, 0x64] = 100 → 10.0A
        val raw = "6201021194 0064"
        val result = GenericOemDecoder.decode(raw, cmd, currentSig)
        assertNotNull(result)
        assertEquals(10.0, result!!, 0.01)
    }

    @Test
    fun ioniq5_batteryCurrent_negative() {
        val currentSig = OemSignalDef(
            oemKey = "hv_battery_current", label = "HV CURRENT", unit = "A",
            bitIndex = 16, bitLength = 16, signed = true,
            multiplier = 0.1, divisor = 1.0, offset = 0.0,
            min = -500.0, max = 500.0,
        )
        val cmd = OemCommandDef(did = "0102", signals = listOf(currentSig))
        // current = 0xFF9C = 65436 unsigned → -100 signed → -100 * 0.1 = -10.0A
        val raw = "620102 1194 FF9C"
        val result = GenericOemDecoder.decode(raw, cmd, currentSig)
        assertNotNull(result)
        assertEquals(-10.0, result!!, 0.01)
    }

    // ── decodeAll: multi-signal in one response ────────────────
    @Test
    fun ioniq5_decodeAll_extractsBothSignals() {
        val voltageSig = OemSignalDef(
            oemKey = "hv_battery_voltage", label = "HV VOLTAGE", unit = "V",
            bitIndex = 0, bitLength = 16, multiplier = 0.1, divisor = 1.0, offset = 0.0,
        )
        val currentSig = OemSignalDef(
            oemKey = "hv_battery_current", label = "HV CURRENT", unit = "A",
            bitIndex = 16, bitLength = 16, signed = true,
            multiplier = 0.1, divisor = 1.0, offset = 0.0,
        )
        val cmd = OemCommandDef(did = "0102", signals = listOf(voltageSig, currentSig))
        val raw = "62010211940064"
        val results = GenericOemDecoder.decodeAll(raw, cmd)
        assertEquals(2, results.size)
        assertEquals(450.0, results["hv_battery_voltage"]!!, 0.01)
        assertEquals(10.0, results["hv_battery_current"]!!, 0.01)
    }

    // ── Plausibility bounds ────────────────────────────────────
    @Test
    fun plausibilityBounds_rejectsBelowMin() {
        val sig = OemSignalDef(
            oemKey = "test", label = "TEST", bitIndex = 0, bitLength = 8,
            multiplier = 1.0, divisor = 1.0, offset = -40.0,
            min = -40.0, max = 215.0,
        )
        val cmd = OemCommandDef(did = "AAAA", signals = listOf(sig))
        // min is -40, value = 0 * 1 + (-40) = -40 → on the boundary, should pass
        val raw = "62AAAA00"
        assertNotNull(GenericOemDecoder.decode(raw, cmd, sig))
    }

    @Test
    fun plausibilityBounds_rejectsAboveMax() {
        val sig = OemSignalDef(
            oemKey = "test", label = "TEST", bitIndex = 0, bitLength = 8,
            multiplier = 1.0, divisor = 1.0, offset = 0.0,
            min = 0.0, max = 100.0,
        )
        val cmd = OemCommandDef(did = "AAAA", signals = listOf(sig))
        // value = 200 → above max 100
        val raw = "62AAAAC8"
        assertNull(GenericOemDecoder.decode(raw, cmd, sig))
    }

    // ── Error cases ────────────────────────────────────────────
    @Test
    fun nodata_returnsNull() {
        val cmd = OemCommandDef(did = "1130", signals = listOf(vctSignal))
        assertNull(GenericOemDecoder.decode("NO DATA", cmd, vctSignal))
    }

    @Test
    fun negativeResponse_returnsNull() {
        val cmd = OemCommandDef(did = "1130", signals = listOf(vctSignal))
        assertNull(GenericOemDecoder.decode("7F2212", cmd, vctSignal))
    }

    @Test
    fun payloadTooShort_returnsNull() {
        val sig = OemSignalDef(
            oemKey = "test", label = "TEST", bitIndex = 0, bitLength = 16,
            multiplier = 1.0, divisor = 1.0, offset = 0.0,
        )
        val cmd = OemCommandDef(did = "1130", signals = listOf(sig))
        // Only 1 payload byte but signal needs 2
        val raw = "62113080"
        assertNull(GenericOemDecoder.decode(raw, cmd, sig))
    }

    // ── Little-endian decode ───────────────────────────────────
    @Test
    fun littleEndian_16bit() {
        val sig = OemSignalDef(
            oemKey = "test_le", label = "LE TEST", bitIndex = 0, bitLength = 16,
            littleEndian = true, multiplier = 1.0, divisor = 1.0, offset = 0.0,
        )
        val cmd = OemCommandDef(did = "BBBB", signals = listOf(sig))
        // Bytes [0x34, 0x12] little-endian → 0x1234 = 4660
        val raw = "62BBBB3412"
        val result = GenericOemDecoder.decode(raw, cmd, sig)
        assertNotNull(result)
        assertEquals(4660.0, result!!, 0.01)
    }

    // ── Divisor-based scaling ──────────────────────────────────
    @Test
    fun divisorScaling_boostKpa() {
        val sig = OemSignalDef(
            oemKey = "boost", label = "BOOST", unit = "kPa", bitIndex = 0, bitLength = 16,
            multiplier = 1.0, divisor = 100.0, offset = 0.0,
        )
        val cmd = OemCommandDef(did = "1940", signals = listOf(sig))
        // [0x27, 0x10] = 10000 → 10000 / 100 = 100.0 kPa
        val raw = "6219402710"
        val result = GenericOemDecoder.decode(raw, cmd, sig)
        assertNotNull(result)
        assertEquals(100.0, result!!, 0.01)
    }

    private val vctSignal = OemSignalDef(
        oemKey = "cam_intake_b1_actual", label = "VCT INT B1 ACT", unit = "deg",
        bitIndex = 0, bitLength = 8, multiplier = 0.5, divisor = 1.0, offset = -64.0,
        min = -64.0, max = 63.5,
    )
}
