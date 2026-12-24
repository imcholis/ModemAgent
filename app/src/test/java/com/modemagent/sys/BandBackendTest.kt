package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BandBackendTest {
    private val mtkAt = BandFacts(isRoot = true, isMtk = true, engineerPackage = true, atNode = "/dev/ttyC0", atWriteConfigured = true)
    private val mtkEngineer = BandFacts(isRoot = true, isMtk = true, engineerPackage = true)

    @Test
    fun nonRootHasNoBackend() {
        assertEquals(BandBackendKind.NONE, BandBackendSelector.autoBackend(BandFacts(isRoot = false, isMtk = true, engineerPackage = true)))
        assertFalse(BandBackendSelector.ratSupported(BandFacts(isRoot = false)))
    }

    @Test
    fun nonMtkHasNoBandBackend() {
        assertEquals(BandBackendKind.NONE, BandBackendSelector.autoBackend(BandFacts(isRoot = true, isMtk = false)))
        assertTrue(BandBackendSelector.ratSupported(BandFacts(isRoot = true, isMtk = false)))
    }

    @Test
    fun autoPrefersAtWriteThenEngineer() {
        assertEquals(BandBackendKind.AT_WRITE, BandBackendSelector.autoBackend(mtkAt))
        assertEquals(BandBackendKind.ENGINEER, BandBackendSelector.autoBackend(mtkEngineer))
        assertEquals(BandBackendKind.NONE, BandBackendSelector.autoBackend(mtkEngineer.copy(engineerPackage = false)))
        assertEquals(BandBackendKind.NONE, BandBackendSelector.autoBackend(mtkAt.copy(atWriteConfigured = false, engineerPackage = false)))
        // without templates, falls back to EngineerMode
        assertEquals(BandBackendKind.ENGINEER, BandBackendSelector.autoBackend(mtkAt.copy(atWriteConfigured = false)))
    }

    @Test
    fun explicitConfigurationHonoured() {
        assertEquals(BandBackendKind.AT_WRITE, BandBackendSelector.preferred(mtkAt, "at"))
        assertEquals(BandBackendKind.NONE, BandBackendSelector.preferred(mtkEngineer, "at"))
        assertEquals(BandBackendKind.ENGINEER, BandBackendSelector.preferred(mtkAt, "engineer"))
        assertEquals(BandBackendKind.NONE, BandBackendSelector.preferred(mtkAt, "settings"))
        assertEquals(BandBackendKind.ENGINEER, BandBackendSelector.preferred(mtkEngineer, "bogus"))
        assertEquals(BandBackendKind.AT_WRITE, BandBackendSelector.preferred(mtkAt, "auto"))
    }

    @Test
    fun summaryMentionsFacts() {
        val text = BandBackendSelector.summary(mtkAt, "auto")
        assertTrue(text.contains("AT write"))
        assertTrue(text.contains("root=true"))
        assertTrue(text.contains("/dev/ttyC0"))
        assertTrue(text.contains("atWrite=true"))
    }
}
