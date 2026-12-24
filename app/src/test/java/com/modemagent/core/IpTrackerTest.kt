package com.modemagent.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class IpTrackerTest {
    @Before
    fun setUp() {
        IpTracker.resetForTest()
    }

    @After
    fun tearDown() {
        IpTracker.resetForTest()
    }

    @Test
    fun detectsChangesOnlyAfterKnownIp() {
        assertNull(IpTracker.observe("10.0.0.1", 1_000L)) // first observation
        assertEquals("10.0.0.1", IpTracker.last())
        assertNull(IpTracker.observe("10.0.0.1", 2_000L)) // unchanged
        assertEquals("10.0.0.1", IpTracker.observe("10.0.0.2", 3_000L)) // changed
        assertEquals("10.0.0.2", IpTracker.last())
        assertEquals(3_000L, IpTracker.lastChangeAt())
        assertNull(IpTracker.observe("", 4_000L)) // blank ignored
        assertEquals("10.0.0.2", IpTracker.last())
    }

    @Test
    fun historyIsCappedAtTen() {
        for (i in 0 until 15) IpTracker.observe("10.0.0.$i", 1_000L + i)
        val h = IpTracker.history()
        assertEquals(10, h.size)
        assertEquals("10.0.0.14", h.first().ip)
        assertEquals("10.0.0.5", h.last().ip)
    }

    @Test
    fun summaryMentionsIp() {
        assertEquals("belum ada IP modem", IpTracker.summaryText())
        IpTracker.observe("10.9.8.7", 1_000L)
        assertEquals("10.9.8.7", IpTracker.last())
        org.junit.Assert.assertTrue(IpTracker.summaryText().startsWith("IP 10.9.8.7"))
    }
}
