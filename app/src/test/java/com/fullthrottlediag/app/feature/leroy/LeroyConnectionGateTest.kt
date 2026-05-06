package com.fullthrottlediag.app.feature.leroy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LeroyConnectionGateTest {

    @Test
    fun activeSessionUsesLiveDataWhenConnectedVinHasNotArrivedYet() {
        assertTrue(
            canUseConnectedVehicleDataForLeroy(
                sessionVin = "1FTFW1ET0EFA12345",
                connectedVin = null,
                sessionStatus = "active",
                isHistoricalReview = false,
            ),
        )
    }

    @Test
    fun completeHistoricalSessionDoesNotUseLiveDataWhenConnectedVinIsMissing() {
        assertFalse(
            canUseConnectedVehicleDataForLeroy(
                sessionVin = "1FTFW1ET0EFA12345",
                connectedVin = null,
                sessionStatus = "complete",
                isHistoricalReview = true,
            ),
        )
    }

    @Test
    fun mismatchedVinsDoNotUseConnectedVehicleData() {
        assertFalse(
            canUseConnectedVehicleDataForLeroy(
                sessionVin = "1FTFW1ET0EFA12345",
                connectedVin = "2FMPK4J90EBA99999",
                sessionStatus = "active",
                isHistoricalReview = false,
            ),
        )
    }

    @Test
    fun duplicateQuestionEventKeepsVisibleQuestion() {
        assertTrue(
            shouldPreservePendingQuestionForDuplicate(
                incomingPrompt = "Can you confirm whether the misfire happens hot?",
                lastSurfacedQuestionPrompt = "Can you confirm whether the misfire happens hot?",
                currentPendingQuestionPrompt = "Can you confirm whether the misfire happens hot?",
            ),
        )
    }

    @Test
    fun blankQuestionPromptIsNotSurfaceable() {
        assertFalse(isUserSurfaceableQuestionPrompt("   "))
    }

    @Test
    fun customerConcernPrefersOptionalPromptOverSessionConcern() {
        assertEquals(
            "Stalls when hot",
            resolveLeroyCustomerConcern(
                pendingConcern = "Stalls when hot",
                sessionConcern = "Check engine light",
            ),
        )
    }

    @Test
    fun customerConcernFallsBackToSessionConcernWhenPromptBlank() {
        assertEquals(
            "Check engine light",
            resolveLeroyCustomerConcern(
                pendingConcern = "   ",
                sessionConcern = "Check engine light",
            ),
        )
    }

    @Test
    fun customerConcernCanRemainAbsentWhenOptionalPromptBlank() {
        assertNull(
            resolveLeroyCustomerConcern(
                pendingConcern = "",
                sessionConcern = null,
            ),
        )
    }
}
