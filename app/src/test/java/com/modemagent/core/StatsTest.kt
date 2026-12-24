package com.modemagent.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StatsTest {
    @Before
    fun setUp() {
        Stats.resetForTest()
    }

    @After
    fun tearDown() {
        Stats.resetForTest()
    }

    @Test
    fun probeSamplesAreAveragedAndCapped() {
        repeat(300) { Stats.recordProbe(true, 100) }
        Stats.recordProbe(false, 5) // failures are not sampled
        Stats.recordProbe(true, -1) // unknown latency ignored
        assertEquals(288, Stats.snapshot().getInt("latencySamples"))
        assertEquals(100L, Stats.avgLatencyMs())
    }

    @Test
    fun emptyStatsHaveNoLatency() {
        assertEquals(-1L, Stats.avgLatencyMs())
        assertEquals(0, Stats.snapshot().getInt("refreshTotal"))
    }

    @Test
    fun countersAndRecoveryDuration() {
        Stats.recordRefresh(true)
        Stats.recordRefresh(false)
        Stats.recordOutageStart(1_000_000L)
        Stats.recordRecovery(1_015_000L)
        Stats.recordReboot(2_000_000L)
        val s = Stats.snapshot()
        assertEquals(2, s.getInt("refreshTotal"))
        assertEquals(1, s.getInt("refreshOk"))
        assertEquals(1, s.getInt("refreshFail"))
        assertEquals(1, s.getInt("outageTotal"))
        assertEquals(15_000L, s.getLong("lastRecoveryMs"))
        assertEquals(1, s.getInt("rebootTotal"))
        assertEquals(2_000_000L, s.getLong("lastRebootAt"))
    }

    @Test
    fun summaryTextMentionsCounters() {
        Stats.recordProbe(true, 120)
        Stats.recordRefresh(true)
        Stats.recordOutageStart(1_000L)
        Stats.recordRecovery(4_000L)
        val t = Stats.summaryText()
        assertTrue(t.contains("Pemulihan 1"))
        assertTrue(t.contains("Internet Putus 1"))
        assertTrue(t.contains("3 dtk"))
        assertTrue(t.contains("Ketersediaan 24 jam"))
        assertTrue(t.contains("Pemulihan hari ini"))
    }

    @Test
    fun hourlyBucketsDriveUptimeAndLatencyChart() {
        val baseHour = 1_700_000_000_000L - Math.floorMod(1_700_000_000_000L, 3_600_000L)
        Stats.recordProbe(true, 100, baseHour + 1_000)
        Stats.recordProbe(false, -1, baseHour + 2_000)
        Stats.recordProbe(true, 300, baseHour + 3_600_000)
        val now = baseHour + 3_600_000 + 500
        val hourly = Stats.hourly(now)
        assertEquals(24, hourly.size)
        val current = hourly.last()
        assertEquals(1, current.ok)
        assertEquals(0, current.fail)
        assertEquals(300L, current.latencyAvgMs)
        val prev = hourly[22]
        assertEquals(1, prev.ok)
        assertEquals(1, prev.fail)
        assertEquals(100L, prev.latencyAvgMs)
        // 2 of 3 probes OK over the 24h window
        assertEquals(66.67, Stats.uptime24hPct(now), 0.1)
        assertEquals(24, Stats.snapshot().getJSONArray("hourly").length())
    }

    @Test
    fun hourlyBucketsAreCappedAt24() {
        val baseHour = 1_700_000_000_000L - Math.floorMod(1_700_000_000_000L, 3_600_000L)
        for (i in 0 until 30) Stats.recordProbe(true, 50, baseHour + i * 3_600_000L)
        val hourly = Stats.hourly(baseHour + 29 * 3_600_000L)
        assertEquals(24, hourly.size)
        assertEquals(50L, hourly.last().latencyAvgMs)
        // no probes in the window -> -1
        assertEquals(-1.0, Stats.uptime24hPct(baseHour + 100 * 3_600_000L), 0.0001)
    }

    @Test
    fun refreshIsCountedPerDay() {
        val day1 = 1_700_000_000_000L
        Stats.recordRefresh(true, day1)
        Stats.recordRefresh(false, day1 + 1_000)
        assertEquals(2, Stats.refreshToday(day1 + 2_000))
        val day3 = day1 + 2 * 86_400_000L
        Stats.recordRefresh(true, day3)
        assertEquals(1, Stats.refreshToday(day3 + 1_000))
        assertEquals(2, Stats.snapshot().optJSONObject("refreshDays")?.optInt(Stats.dayKey(day1), 0))
    }
}
