package com.fullthrottlediag.app.feature.live

import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.feature.hub.ALL_PIDS
import com.fullthrottlediag.app.feature.hub.PidCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveDataPidStateTest {

    // ── filterFramesForDisplay tests ────────────────────────────────────────

    @Test
    fun filterDisplay_oneMinuteWindowDropsOlderFrames() {
        val frames = listOf(
            ObdFrame(timestamp = 10_000L, rpm = 700.0),
            ObdFrame(timestamp = 50_000L, rpm = 710.0),
            ObdFrame(timestamp = 75_000L, rpm = 720.0),
        )
        val result = filterFramesForDisplay(frames, GraphTimeRange.ONE_MIN)
        assertEquals(listOf(frames[1], frames[2]), result)
    }

    @Test
    fun filterDisplay_fiveMinuteWindowKeepsAll() {
        val now = 100_000L
        val frames = listOf(
            ObdFrame(timestamp = now - 200_000L, rpm = 700.0),
            ObdFrame(timestamp = now - 100_000L, rpm = 710.0),
            ObdFrame(timestamp = now, rpm = 720.0),
        )
        val result = filterFramesForDisplay(frames, GraphTimeRange.FIVE_MIN)
        assertEquals(frames, result)
    }

    @Test
    fun filterDisplay_allSessionReturnsIdenticalList() {
        val frames = listOf(
            ObdFrame(timestamp = 1_000L, rpm = 700.0),
            ObdFrame(timestamp = 900_001L, rpm = 750.0),
        )
        assertSame(frames, filterFramesForDisplay(frames, GraphTimeRange.ALL_SESSION))
    }

    @Test
    fun filterDisplay_emptyBufferReturnsEmpty() {
        val empty = emptyList<ObdFrame>()
        assertEquals(empty, filterFramesForDisplay(empty, GraphTimeRange.ONE_MIN))
        assertEquals(empty, filterFramesForDisplay(empty, GraphTimeRange.ALL_SESSION))
    }

    @Test
    fun filterDisplay_fifteenMinuteBoundary() {
        val newest = 1_000_000L
        val frames = listOf(
            ObdFrame(timestamp = newest - 900_001L, rpm = 700.0),
            ObdFrame(timestamp = newest - 900_000L, rpm = 710.0),
            ObdFrame(timestamp = newest - 500_000L, rpm = 720.0),
            ObdFrame(timestamp = newest, rpm = 730.0),
        )
        val result = filterFramesForDisplay(frames, GraphTimeRange.FIFTEEN_MIN)
        assertEquals(listOf(frames[1], frames[2], frames[3]), result)
    }

    @Test
    fun filterDisplay_singleFrameAlwaysKept() {
        val frame = ObdFrame(timestamp = 5_000L, rpm = 800.0)
        GraphTimeRange.values().forEach { range ->
            val result = filterFramesForDisplay(listOf(frame), range)
            assertEquals("range=${range.label}", listOf(frame), result)
        }
    }

    @Test
    fun filterDisplay_rangeChangeDoesNotMutateInput() {
        val frames = mutableListOf(
            ObdFrame(timestamp = 1_000L, rpm = 700.0),
            ObdFrame(timestamp = 70_000L, rpm = 750.0),
        )
        val snapshot = frames.toList()
        filterFramesForDisplay(frames, GraphTimeRange.ONE_MIN)
        assertEquals(snapshot, frames)
    }

    @Test
    fun statusUsesSupportedBitmapBeforeNoData() {
        assertEquals(
            PidStatus.Unsupported,
            statusForPidReading(
                pidHex = "0C",
                value = null,
                supportedMode01Pids = setOf(0x0D),
                hasFrame = true,
            ),
        )
    }

    @Test
    fun nullReadingOnAReceivedFrameIsNoData() {
        assertEquals(
            PidStatus.NoData,
            statusForPidReading(
                pidHex = "0C",
                value = null,
                supportedMode01Pids = setOf(0x0C),
                hasFrame = true,
            ),
        )
    }

    @Test
    fun missingFrameKeepsPidWaiting() {
        assertEquals(
            PidStatus.Waiting,
            statusForPidReading(
                pidHex = "0C",
                value = null,
                supportedMode01Pids = emptySet(),
                hasFrame = false,
            ),
        )
    }

    @Test
    fun timeWindowTrimKeepsRecentFramesOnly() {
        val frames = listOf(
            ObdFrame(timestamp = 1_000L, rpm = 700.0),
            ObdFrame(timestamp = 30_000L, rpm = 725.0),
            ObdFrame(timestamp = 62_000L, rpm = 750.0),
        )

        assertEquals(
            listOf(frames[1], frames[2]),
            trimFramesToWindow(frames, windowMs = 60_000L),
        )
    }

    @Test
    fun activeOnlyHidesPidsWithoutARealReading() {
        val visible = listOf("rpm", "speed", "coolant")
        val ordered = orderedLivePids(
            visiblePidKeys = visible.toSet(),
            descriptors = ALL_PIDS.filter { it.key in visible },
            liveValues = mapOf(
                "rpm" to 715.0,
                "speed" to null,
                "coolant" to 88.0,
            ),
            pidStatusMap = mapOf(
                "rpm" to PidStatus.Responding,
                "speed" to PidStatus.NoData,
                "coolant" to PidStatus.Responding,
            ),
            activeOnly = true,
        )

        assertEquals(listOf("rpm", "coolant"), ordered.map { it.key })
    }

    @Test
    fun inactiveViewStillOrdersRespondingPidsFirst() {
        val visible = listOf("speed", "rpm", "coolant")
        val ordered = orderedLivePids(
            visiblePidKeys = visible.toSet(),
            descriptors = ALL_PIDS.filter { it.key in visible },
            liveValues = mapOf(
                "speed" to null,
                "rpm" to 715.0,
                "coolant" to 88.0,
            ),
            pidStatusMap = mapOf(
                "speed" to PidStatus.NoData,
                "rpm" to PidStatus.Responding,
                "coolant" to PidStatus.Responding,
            ),
            activeOnly = false,
        )

        assertEquals(listOf("rpm", "coolant", "speed"), ordered.map { it.key })
    }

    @Test
    fun listGridPidsAreSectionedByVisualCategory() {
        val sections = categorizedLivePidSections(
            visiblePidKeys = setOf("rpm", "coolant", "fuelTrim", "ltftBank1"),
            descriptors = ALL_PIDS,
            liveValues = mapOf(
                "rpm" to 715.0,
                "coolant" to 88.0,
                "fuelTrim" to 2.0,
                "ltftBank1" to null,
            ),
            pidStatusMap = emptyMap(),
            activeOnly = false,
        )

        assertEquals(listOf(PidCategory.Engine, PidCategory.FuelTrims), sections.map { it.category })
        assertEquals(listOf("rpm", "coolant"), sections[0].pids.map { it.key })
        assertEquals(listOf("fuelTrim", "ltftBank1"), sections[1].pids.map { it.key })
    }

}
