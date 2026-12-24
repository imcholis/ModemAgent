package com.modemagent.sys

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetFallbackDetectorTest {
    @Test
    fun firesOncePerLteSession() {
        val d = NetFallbackDetector()
        assertFalse(d.observe("LTE"))
        assertTrue(d.observe("3G"))
        assertFalse(d.observe("3G"))
        assertFalse(d.observe("H+"))
        assertFalse(d.observe("LTE"))
        assertTrue(d.observe("EDGE"))
    }

    @Test
    fun ignoresUnknownAndNonLteFirstObservation() {
        val d = NetFallbackDetector()
        assertFalse(d.observe("?"))
        assertFalse(d.observe(""))
        assertFalse(d.observe("3G"))
        assertFalse(d.observe("H+"))
        assertFalse(d.observe("LTE+"))
        assertTrue(d.observe("3G"))
    }

    @Test
    fun ltePlusAndLteAreSameFamily() {
        val d = NetFallbackDetector()
        assertFalse(d.observe("LTE"))
        assertFalse(d.observe("LTE+"))
        assertTrue(d.observe("H+"))
    }
}
