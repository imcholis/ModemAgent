package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryLimiterTest {
    @Test
    fun stopsAtHighThreshold() {
        assertEquals(BatteryLimiter.Decision.STOP, BatteryLimiter.decide(85, 85, 50, false))
        assertEquals(BatteryLimiter.Decision.STOP, BatteryLimiter.decide(90, 85, 50, false))
    }

    @Test
    fun holdsBetweenThresholds() {
        assertEquals(BatteryLimiter.Decision.HOLD, BatteryLimiter.decide(84, 85, 50, false))
        assertEquals(BatteryLimiter.Decision.HOLD, BatteryLimiter.decide(51, 85, 50, true))
        assertEquals(BatteryLimiter.Decision.HOLD, BatteryLimiter.decide(90, 85, 50, true))
    }

    @Test
    fun resumesAtLowThreshold() {
        assertEquals(BatteryLimiter.Decision.RESUME, BatteryLimiter.decide(50, 85, 50, true))
        assertEquals(BatteryLimiter.Decision.RESUME, BatteryLimiter.decide(40, 85, 50, true))
    }

    @Test
    fun unknownLevelHolds() {
        assertEquals(BatteryLimiter.Decision.HOLD, BatteryLimiter.decide(-1, 85, 50, false))
        assertEquals(BatteryLimiter.Decision.HOLD, BatteryLimiter.decide(-1, 85, 50, true))
    }
}
