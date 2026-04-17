package com.fullthrottlediag.app.core.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkflowStateTest {

    @Test
    fun sessionId_returnsNullForIdle() {
        assertNull(WorkflowState.Idle.sessionId)
    }

    @Test
    fun sessionId_returnsNullForConnectionError() {
        assertNull(WorkflowState.ConnectionError("test", true).sessionId)
    }

    @Test
    fun sessionId_returnsNullForAdapterDetected() {
        assertNull(WorkflowState.AdapterDetected("ELM327", "AA:BB:CC").sessionId)
    }

    @Test
    fun sessionId_returnsNullForVehiclePowerDetected() {
        assertNull(WorkflowState.VehiclePowerDetected("AA:BB:CC", "ISO 15765-4").sessionId)
    }

    @Test
    fun sessionId_returnsNullForManualVehicleSelection() {
        assertNull(WorkflowState.ManualVehicleSelection("AA:BB:CC").sessionId)
    }

    @Test
    fun sessionId_returnsNullForVehicleIdentified() {
        assertNull(WorkflowState.VehicleIdentified("VIN123", "Toyota", "Camry", 2022, "AA:BB:CC").sessionId)
    }

    @Test
    fun sessionId_returnsSidForSessionCreated() {
        assertEquals(42, WorkflowState.SessionCreated(42, "VIN123").sessionId)
    }

    @Test
    fun sessionId_returnsSidForInitialScanRunning() {
        assertEquals(7, WorkflowState.InitialScanRunning(7).sessionId)
    }

    @Test
    fun sessionId_returnsSidForLiveDataActive() {
        assertEquals(99, WorkflowState.LiveDataActive(99, readingCount = 5).sessionId)
    }

    @Test
    fun sessionId_returnsSidForAiAnalysisRunning() {
        assertEquals(55, WorkflowState.AiAnalysisRunning(55, readingCount = 10).sessionId)
    }

    @Test
    fun sessionId_returnsSidForPaused() {
        assertEquals(11, WorkflowState.Paused(11, PauseReason.BT_LOST).sessionId)
    }

    @Test
    fun sessionId_returnsSidForReconnecting() {
        assertEquals(22, WorkflowState.Reconnecting(22, attemptCount = 3).sessionId)
    }

    @Test
    fun sessionId_returnsSidForSessionReview() {
        assertEquals(33, WorkflowState.SessionReview(33).sessionId)
    }

    @Test
    fun sessionId_returnsSidForSessionClosed() {
        assertEquals(44, WorkflowState.SessionClosed(44).sessionId)
    }

    @Test
    fun scanProgress_defaultsAllFalse() {
        val p = ScanProgress()
        assertEquals(false, p.dtcsRead)
        assertEquals(false, p.readinessRead)
        assertEquals(false, p.freezeFrameRead)
        assertEquals(false, p.baselineVoltageRead)
        assertEquals(false, p.pidScanRead)
    }

    @Test
    fun liveDataActive_defaultReadingCountIsZero() {
        val state = WorkflowState.LiveDataActive(1)
        assertEquals(0, state.readingCount)
    }

    @Test
    fun initialScanRunning_defaultProgressIsEmpty() {
        val state = WorkflowState.InitialScanRunning(1)
        assertEquals(false, state.progress.dtcsRead)
    }

    @Test
    fun baselineScanSnapshot_defaultsEmpty() {
        val snap = BaselineScanSnapshot()
        assertEquals(emptyList<String>(), snap.dtcStored)
        assertEquals(emptyList<String>(), snap.dtcPending)
        assertEquals(emptyList<String>(), snap.dtcPermanent)
        assertEquals(emptyMap<String, Boolean>(), snap.readinessMonitors)
        assertNull(snap.baselineVoltage)
    }
}
