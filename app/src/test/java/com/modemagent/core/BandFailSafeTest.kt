package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BandFailSafeTest {
    @Test
    fun successfulResetDisablesConfigAndReportsReverted() {
        val d = BandGuard.failSafeOutcome(resetOk = true, resetError = "")
        assertTrue(d.disableConfig)
        assertEquals("reverted", d.state)
        assertEquals("", d.error)
        assertEquals("band_reverted", d.notifyKey)
        assertTrue(d.notifyText.contains("di-revert"))
    }

    @Test
    fun failedResetKeepsConfigAndReportsErrorInsteadOfReverted() {
        val d = BandGuard.failSafeOutcome(resetOk = false, resetError = "Modem menolak perintah reset")
        assertFalse(d.disableConfig)
        assertEquals("error", d.state)
        assertEquals("Modem menolak perintah reset", d.error)
        assertEquals("band_revert_failed", d.notifyKey)
        assertTrue(d.notifyText.contains("gagal"))
        assertFalse(d.notifyText.contains("di-revert"))
    }

    @Test
    fun failedResetWithoutMessageStillHasUsefulError() {
        val d = BandGuard.failSafeOutcome(resetOk = false, resetError = " ")
        assertEquals("error", d.state)
        assertTrue(d.error.isNotBlank())
        assertTrue(d.notifyText.contains("gagal"))
    }
}
