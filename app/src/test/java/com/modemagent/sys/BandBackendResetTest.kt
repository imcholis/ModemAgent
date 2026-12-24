package com.modemagent.sys

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BandBackendResetTest {
    @Test
    fun resetRequiresAtBackend() {
        assertNull(BandBackendSelector.resetSupportError(BandBackendKind.AT_WRITE))
        val engineer = BandBackendSelector.resetSupportError(BandBackendKind.ENGINEER)
        assertTrue(engineer != null && engineer.contains("EngineerMode"))
        val none = BandBackendSelector.resetSupportError(BandBackendKind.NONE)
        assertTrue(none != null && none.contains("Tidak tersedia"))
    }
}
