package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshPolicyTest {
    @Test
    fun belowThresholdDoesNothing() {
        val p = RefreshPolicy(failuresBeforeRefresh = 2, refreshAttempts = 2)
        assertEquals(Action.NONE, p.onProbe(false, 1_000))
        assertEquals(1, p.consecutiveFailures)
        assertEquals(Action.NONE, p.onProbe(true, 2_000))
        assertEquals(0, p.consecutiveFailures)
    }

    @Test
    fun thresholdTriggersRefresh() {
        val p = RefreshPolicy(2, 2)
        assertEquals(Action.NONE, p.onProbe(false, 1_000))
        assertEquals(Action.REFRESH, p.onProbe(false, 2_000))
        assertTrue(p.inOutage)
        assertEquals(1, p.refreshAttemptsInOutage)
    }

    @Test
    fun retriesThenReboots() {
        val p = RefreshPolicy(2, 2, escalateReboot = true, rebootCooldownMs = 60_000)
        p.onProbe(false, 1_000)
        p.onProbe(false, 2_000) // REFRESH, attempts=1
        assertEquals(Action.REFRESH, p.onRefreshResult(false, 3_000)) // attempts=2
        assertEquals(Action.REBOOT, p.onRefreshResult(false, 4_000))
        assertEquals(4_000, p.lastRebootAt)
    }

    @Test
    fun successfulRefreshResets() {
        val p = RefreshPolicy(2, 2)
        p.onProbe(false, 1_000)
        p.onProbe(false, 2_000)
        assertEquals(Action.NONE, p.onRefreshResult(true, 3_000))
        assertEquals(0, p.consecutiveFailures)
        assertFalse(p.inOutage)
    }

    @Test
    fun rebootCooldownPreventsImmediateReboot() {
        val p = RefreshPolicy(2, 2, escalateReboot = true, rebootCooldownMs = 60_000)
        p.onProbe(false, 1_000)
        p.onProbe(false, 2_000)
        p.onRefreshResult(false, 3_000)
        assertEquals(Action.REBOOT, p.onRefreshResult(false, 4_000))
        // new outage inside cooldown
        p.onProbe(false, 5_000)
        assertEquals(Action.REFRESH, p.onProbe(false, 6_000))
        assertEquals(Action.REFRESH, p.onRefreshResult(false, 7_000))
        assertEquals(Action.NONE, p.onRefreshResult(false, 8_000))
        // after cooldown the outage can escalate again
        p.onProbe(false, 100_000)
        p.onProbe(false, 101_000)
        p.onRefreshResult(false, 102_000)
        assertEquals(Action.REBOOT, p.onRefreshResult(false, 103_000))
    }

    @Test
    fun manualRefreshCountsAsAttempt() {
        val p = RefreshPolicy(2, 2)
        p.onManualRefresh()
        assertEquals(1, p.refreshAttemptsInOutage)
        assertEquals(Action.REFRESH, p.onRefreshResult(false, 1_000))
        assertEquals(Action.REBOOT, p.onRefreshResult(false, 2_000))
    }

    @Test
    fun noEscalationStopsAfterAttempts() {
        val p = RefreshPolicy(2, 2, escalateReboot = false)
        p.onProbe(false, 1_000)
        p.onProbe(false, 2_000)
        assertEquals(Action.REFRESH, p.onRefreshResult(false, 3_000))
        assertEquals(Action.NONE, p.onRefreshResult(false, 4_000))
        assertFalse(p.inOutage)
        assertEquals(0, p.consecutiveFailures)
    }
}
