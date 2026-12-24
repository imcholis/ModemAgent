package com.modemagent.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class DataUsageTest {
    @Before
    fun setUp() {
        DataUsage.resetForTest()
    }

    @After
    fun tearDown() {
        DataUsage.resetForTest()
    }

    @Test
    fun firstRunStartsAtZeroThenAccumulatesDeltas() {
        val first = DataUsage.advance(DataUsage.State(), 1_000, 2_000, "2026-12")
        assertEquals("2026-12", first.monthKey)
        assertEquals(0L, first.usedBytes)
        val second = DataUsage.advance(first, 1_500, 2_400, "2026-12")
        assertEquals(500L, second.usedRx)
        assertEquals(400L, second.usedTx)
        assertEquals(900L, second.usedBytes)
    }

    @Test
    fun rebootCounterResetCountsFromZero() {
        val s0 = DataUsage.State("2026-12", 100, 50, 10_000, 5_000)
        val rebooted = DataUsage.advance(s0, 300, 700, "2026-12")
        assertEquals(400L, rebooted.usedRx)
        assertEquals(750L, rebooted.usedTx)
        assertEquals(300L, rebooted.lastRawRx)
        assertEquals(700L, rebooted.lastRawTx)
    }

    @Test
    fun monthRolloverResetsUsage() {
        val s0 = DataUsage.State("2026-11", 9_000, 9_000, 50_000, 50_000)
        val next = DataUsage.advance(s0, 60_000, 70_000, "2026-12")
        assertEquals("2026-12", next.monthKey)
        assertEquals(0L, next.usedBytes)
        assertEquals(60_000L, next.lastRawRx)
        val after = DataUsage.advance(next, 60_100, 70_200, "2026-12")
        assertEquals(300L, after.usedBytes)
    }

    @Test
    fun negativeRawValuesAreIgnored() {
        val s0 = DataUsage.State("2026-12", 10, 20, 100, 200)
        assertEquals(s0, DataUsage.advance(s0, -1, 300, "2026-12"))
        assertEquals(s0, DataUsage.advance(s0, 300, -1, "2026-12"))
    }

    @Test
    fun quotaThresholds() {
        val mb = 1024L * 1024L
        assertEquals(0, DataUsage.quotaThreshold(10 * mb, 0, 80))
        assertEquals(0, DataUsage.quotaThreshold(10 * mb, 100, 80))
        assertEquals(80, DataUsage.quotaThreshold(80 * mb, 100, 80))
        assertEquals(80, DataUsage.quotaThreshold(99 * mb, 100, 80))
        assertEquals(100, DataUsage.quotaThreshold(100 * mb, 100, 80))
        assertEquals(100, DataUsage.quotaThreshold(150 * mb, 100, 80))
    }

    @Test
    fun monthKeyFormat() {
        val key = DataUsage.monthKey(1_700_000_000_000L)
        assertEquals(7, key.length)
        assertEquals('-', key[4])
    }
}
