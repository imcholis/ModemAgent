package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkGuardTest {
    @Test
    fun lteModes() {
        assertTrue(NetworkGuard.isLteMode(9))
        assertTrue(NetworkGuard.isLteMode(7))
        assertTrue(NetworkGuard.isLteMode(11))
        assertTrue(NetworkGuard.isLteMode(20))
        assertFalse(NetworkGuard.isLteMode(0))
        assertFalse(NetworkGuard.isLteMode(1))
        assertFalse(NetworkGuard.isLteMode(3))
        assertFalse(NetworkGuard.isLteMode(-1))
    }

    @Test
    fun parseModeHandlesNullAndGarbage() {
        assertEquals(9, NetworkGuard.parseMode("9\n"))
        assertEquals(0, NetworkGuard.parseMode("0"))
        assertNull(NetworkGuard.parseMode("null"))
        assertNull(NetworkGuard.parseMode("abc"))
    }
}
