package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Test

class PowerSaverTest {
    @Test
    fun bootMarkerPrefersBootCount() {
        assertEquals("boot:7", PowerSaver.bootMarker(7, "uuid-abc", 1_000L))
    }

    @Test
    fun fallsBackToBootId() {
        assertEquals("uuid:uuid-abc", PowerSaver.bootMarker(-1, "uuid-abc", 1_000L))
    }

    @Test
    fun fallsBackToElapsedDayBucket() {
        assertEquals("elapsed:2", PowerSaver.bootMarker(-1, "", 2 * 86_400_000L + 5L))
    }
}
