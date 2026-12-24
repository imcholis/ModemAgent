package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryAlertsTest {
    @Test
    fun lowFiresOnceAndResetsAfterRecovery() {
        val a = BatteryAlerts()
        assertTrue(a.onSample(30, false, 20, true).isEmpty())
        assertEquals(listOf(BatteryAlerts.Event.LOW), a.onSample(20, false, 20, true))
        assertTrue(a.onSample(19, false, 20, true).isEmpty()) // already alerted
        assertTrue(a.onSample(26, false, 20, true).isEmpty()) // reset above low+5
        assertEquals(listOf(BatteryAlerts.Event.LOW), a.onSample(15, false, 20, true))
    }

    @Test
    fun pluggedBatteryNeverAlertsLow() {
        val a = BatteryAlerts()
        assertTrue(a.onSample(10, true, 20, true).isEmpty())
        assertTrue(a.onSample(10, true, 20, true).isEmpty())
    }

    @Test
    fun chargerUnpluggedFiresOnTransitionOnly() {
        val a = BatteryAlerts()
        assertTrue(a.onSample(80, true, 20, true).isEmpty())
        assertEquals(listOf(BatteryAlerts.Event.CHARGER_UNPLUGGED), a.onSample(80, false, 20, true))
        assertTrue(a.onSample(79, false, 20, true).isEmpty())
        assertTrue(a.onSample(79, true, 20, true).isEmpty())
        assertEquals(listOf(BatteryAlerts.Event.CHARGER_UNPLUGGED), a.onSample(78, false, 20, true))
    }

    @Test
    fun disabledSuppressesLowButKeepsUnplugEvent() {
        val a = BatteryAlerts()
        assertTrue(a.onSample(10, false, 20, false).isEmpty())
        assertTrue(a.onSample(80, true, 20, false).isEmpty())
        assertEquals(listOf(BatteryAlerts.Event.CHARGER_UNPLUGGED), a.onSample(80, false, 20, false))
    }

    @Test
    fun unknownSamplesIgnored() {
        val a = BatteryAlerts()
        assertTrue(a.onSample(-1, false, 20, true).isEmpty())
        assertTrue(a.onSample(50, null, 20, true).isEmpty())
    }
}
