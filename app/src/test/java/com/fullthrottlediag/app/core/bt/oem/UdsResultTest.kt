package com.fullthrottlediag.app.core.bt.oem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UdsResultTest {

    @Test
    fun positiveResponse_parsedAsOk() {
        val result = udsResultParse("62113080", "1130")
        assertTrue(result is UdsResult.Ok)
        assertEquals(listOf(0x80), (result as UdsResult.Ok).bytes)
    }

    @Test
    fun noData_parsed() {
        val result = udsResultParse("NO DATA", "1130")
        assertTrue(result is UdsResult.NoData)
    }

    @Test
    fun unableToConnect_parsed() {
        val result = udsResultParse("UNABLE TO CONNECT", "1130")
        assertTrue(result is UdsResult.UnableToConnect)
    }

    @Test
    fun stopped_parsed() {
        val result = udsResultParse("STOPPED", "1130")
        assertTrue(result is UdsResult.Stopped)
    }

    @Test
    fun null_returnTransportError() {
        val result = udsResultParse(null, "1130")
        assertTrue(result is UdsResult.TransportError)
    }

    // NRC 0x11 = serviceNotSupported — permanent
    @Test
    fun nrc_serviceNotSupported_isPermanent() {
        val result = udsResultParse("7F2211", "1130")
        assertTrue(result is UdsResult.NegativeResponse)
        val nrc = result as UdsResult.NegativeResponse
        assertEquals(0x11, nrc.nrc)
        assertTrue(nrc.isPermanentReject())
        assertFalse(nrc.isRetryable())
    }

    // NRC 0x12 = subFunctionNotSupported — permanent
    @Test
    fun nrc_subFunctionNotSupported_isPermanent() {
        val result = udsResultParse("7F2212", "1130")
        assertTrue(result is UdsResult.NegativeResponse)
        assertTrue((result as UdsResult.NegativeResponse).isPermanentReject())
    }

    // NRC 0x31 = requestOutOfRange — permanent
    @Test
    fun nrc_requestOutOfRange_isPermanent() {
        val result = udsResultParse("7F2231", "1130")
        assertTrue(result is UdsResult.NegativeResponse)
        assertTrue((result as UdsResult.NegativeResponse).isPermanentReject())
    }

    // NRC 0x21 = busyRepeatRequest — retryable
    @Test
    fun nrc_busyRepeatRequest_isRetryable() {
        val result = udsResultParse("7F2221", "1130")
        assertTrue(result is UdsResult.NegativeResponse)
        val nrc = result as UdsResult.NegativeResponse
        assertTrue(nrc.isRetryable())
        assertFalse(nrc.isPermanentReject())
    }

    // NRC 0x78 = requestCorrectlyReceivedResponsePending — retryable
    @Test
    fun nrc_responsePending_isRetryable() {
        val result = udsResultParse("7F2278", "1130")
        assertTrue(result is UdsResult.NegativeResponse)
        assertTrue((result as UdsResult.NegativeResponse).isRetryable())
    }

    // NRC 0x7E = subFunctionNotSupportedInActiveSession — not in permanent list
    @Test
    fun nrc_sfNotSupportedInSession_notRetryable_notPermanent() {
        val result = udsResultParse("7F227E", "1130")
        assertTrue(result is UdsResult.NegativeResponse)
        val nrc = result as UdsResult.NegativeResponse
        assertFalse(nrc.isPermanentReject())
        assertFalse(nrc.isRetryable())
    }

    // Spaces in raw response
    @Test
    fun positiveResponse_withSpaces_parsedAsOk() {
        val result = udsResultParse("62 11 30 80", "1130")
        assertTrue(result is UdsResult.Ok)
    }

    @Test
    fun nrc_withSpaces_parsedCorrectly() {
        val result = udsResultParse("7F 22 11", "1130")
        assertTrue(result is UdsResult.NegativeResponse)
        assertEquals(0x11, (result as UdsResult.NegativeResponse).nrc)
    }

    // Multi-byte payload
    @Test
    fun positiveResponse_multiBytePayload() {
        val result = udsResultParse("62010211940064", "0102")
        assertTrue(result is UdsResult.Ok)
        val bytes = (result as UdsResult.Ok).bytes
        assertEquals(listOf(0x11, 0x94, 0x00, 0x64), bytes)
    }
}
