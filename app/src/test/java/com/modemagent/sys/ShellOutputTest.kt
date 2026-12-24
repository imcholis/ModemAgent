package com.modemagent.sys

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellOutputTest {
    private val linkerWarning =
        "WARNING: linker: /sbin/magisk32: unsupported flags DT_FLAGS_1=0x8000001"

    @Test
    fun linkerWarningIsNoise() {
        assertTrue(Shell.isNoiseLine(linkerWarning))
        assertTrue(Shell.isNoiseLine("  $linkerWarning"))
    }

    @Test
    fun normalOutputIsNotNoise() {
        assertFalse(Shell.isNoiseLine("0"))
        assertFalse(Shell.isNoiseLine("EXTERNAL_STORAGE"))
        assertFalse(Shell.isNoiseLine(""))
    }

    @Test
    fun uidZeroIsDetectedWithOrWithoutNoise() {
        assertTrue(Shell.isUidZero("0"))
        assertTrue(Shell.isUidZero("$linkerWarning\n0"))
        assertTrue(Shell.isUidZero("0\n"))
    }

    @Test
    fun nonRootUidIsNotRoot() {
        assertFalse(Shell.isUidZero("10073"))
        assertFalse(Shell.isUidZero(""))
        assertFalse(Shell.isUidZero(linkerWarning))
        assertFalse(Shell.isUidZero("WARNING: linker: /sbin/magisk32: unsupported flags DT_FLAGS_1=0x8000001\n10073"))
    }
}
