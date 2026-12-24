package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetTest {
    private val base = Config.DEFAULTS.copy(batteryHighPct = 80, httpApiPort = 9090, hosts = listOf("9.9.9.9"))

    @Test
    fun allPresetsProduceValidConfigAndKeepOtherFields() {
        for (p in Preset.values()) {
            val c = p.apply(base)
            assertTrue("${p.name} invalid: ${c.validate()}", c.validate().isEmpty())
            assertEquals(80, c.batteryHighPct)
            assertEquals(9090, c.httpApiPort)
            assertEquals(listOf("9.9.9.9"), c.hosts)
        }
    }

    @Test
    fun presetValuesDiffer() {
        val stabil = Preset.STABIL.apply(base)
        val agresif = Preset.AGRESIF.apply(base)
        val hemat = Preset.HEMAT.apply(base)
        assertEquals(15_000L, stabil.probeIntervalMs)
        assertEquals(5_000L, agresif.probeIntervalMs)
        assertEquals(30_000L, hemat.probeIntervalMs)
        assertTrue(stabil.escalateReboot)
        assertTrue(agresif.escalateReboot)
        assertFalse(hemat.escalateReboot)
        assertEquals(1, agresif.failuresBeforeRefresh)
        assertEquals(3, stabil.failuresBeforeRefresh)
    }
}
