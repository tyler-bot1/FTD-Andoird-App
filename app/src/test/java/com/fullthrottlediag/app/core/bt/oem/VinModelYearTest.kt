package com.fullthrottlediag.app.core.bt.oem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VinModelYearTest {

    /** Field VIN — MY2014 F-150 (user log). */
    @Test
    fun northAmericanModelYear_f150FieldLog_resolves2014() {
        assertEquals(2014, northAmericanModelYearFromVin("1FTFW1EF2EKE82459"))
    }

    @Test
    fun pickupLegacy914_matches2009Through2014_1ftWmi() {
        assertTrue(FordPickupLegacy914EnhancedProvider.matchesVin("1FTPWXXX09ABCDEFG")) // MY2009 (10th digit 9)
        assertTrue(FordPickupLegacy914EnhancedProvider.matchesVin("1FTFW1EF2EKE82459")) // MY2014
        assertFalse(FordPickupLegacy914EnhancedProvider.matchesVin("1FTPWXXXEFABCDEFG")) // MY2015 (10th digit F)
    }

    @Test
    fun pickupLegacy914_rejectsNonTruckWmi() {
        assertFalse(FordPickupLegacy914EnhancedProvider.matchesVin("1FA6P8CF0E1234567")) // Ford car WMI, not 1FT/1FM pickup profile
    }
}
