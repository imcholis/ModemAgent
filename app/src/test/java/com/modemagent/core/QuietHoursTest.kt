package com.modemagent.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursTest {
    @Test
    fun disabledIsNeverQuiet() {
        assertFalse(QuietHours.isQuiet(3, false, 0, 5))
    }

    @Test
    fun normalWindow() {
        assertTrue(QuietHours.isQuiet(0, true, 0, 5))
        assertTrue(QuietHours.isQuiet(4, true, 0, 5))
        assertFalse(QuietHours.isQuiet(5, true, 0, 5))
        assertFalse(QuietHours.isQuiet(23, true, 0, 5))
    }

    @Test
    fun windowCrossingMidnight() {
        assertTrue(QuietHours.isQuiet(22, true, 22, 6))
        assertTrue(QuietHours.isQuiet(23, true, 22, 6))
        assertTrue(QuietHours.isQuiet(0, true, 22, 6))
        assertTrue(QuietHours.isQuiet(5, true, 22, 6))
        assertFalse(QuietHours.isQuiet(6, true, 22, 6))
        assertFalse(QuietHours.isQuiet(12, true, 22, 6))
    }

    @Test
    fun emptyWindowIsNeverQuiet() {
        assertFalse(QuietHours.isQuiet(3, true, 5, 5))
    }

    @Test
    fun endHour24CoversToMidnight() {
        assertTrue(QuietHours.isQuiet(23, true, 22, 24))
        assertFalse(QuietHours.isQuiet(0, true, 22, 24))
    }
}
