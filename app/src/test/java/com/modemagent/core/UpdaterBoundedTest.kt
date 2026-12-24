package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

class UpdaterBoundedTest {
    @Test
    fun readBoundedAcceptsSmallPayloadAndRejectsOversize() {
        assertEquals("hello", Updater.readBounded(ByteArrayInputStream("hello".toByteArray()), 10))
        assertNull(Updater.readBounded(ByteArrayInputStream(ByteArray(11) { 'a'.code.toByte() }), 10))
        assertEquals("", Updater.readBounded(ByteArrayInputStream(ByteArray(0)), 10))
    }
}
