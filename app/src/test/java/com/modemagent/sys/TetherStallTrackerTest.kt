package com.modemagent.sys

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TetherStallTrackerTest {
    private val minute = 60_000L

    @Test
    fun triggersAfterStallWindowAndRearms() {
        val t = TetherStallTracker(10 * minute)
        assertFalse(t.onSample(1_000, 2_000, 0))
        assertFalse(t.onSample(1_000, 2_000, 9 * minute))
        assertTrue(t.onSample(1_000, 2_000, 10 * minute))
        assertFalse(t.onSample(1_000, 2_000, 11 * minute))
        assertTrue(t.onSample(1_000, 2_000, 20 * minute))
    }

    @Test
    fun trafficChangeResetsTimer() {
        val t = TetherStallTracker(10 * minute)
        assertFalse(t.onSample(1_000, 2_000, 0))
        assertFalse(t.onSample(1_100, 2_000, 8 * minute))
        assertFalse(t.onSample(1_100, 2_100, 15 * minute))
        assertFalse(t.onSample(1_100, 2_100, 24 * minute))
        assertTrue(t.onSample(1_100, 2_100, 25 * minute))
    }

    @Test
    fun zeroCountersNeverTrigger() {
        val t = TetherStallTracker(minute)
        assertFalse(t.onSample(0, 0, 0))
        assertFalse(t.onSample(0, 0, 100 * minute))
    }

    @Test
    fun negativeCountersResetTracker() {
        val t = TetherStallTracker(minute)
        assertFalse(t.onSample(500, 500, 0))
        assertFalse(t.onSample(-1, 500, 5 * minute))
        assertFalse(t.onSample(500, 500, 6 * minute)) // re-primed at 6m
        assertFalse(t.onSample(500, 500, 6 * minute + minute - 1))
        assertTrue(t.onSample(500, 500, 7 * minute))
    }
}
