package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

class ConfigImportLimitTest {
    @Test
    fun readTextBoundedAcceptsSmallAndRejectsOversize() {
        assertEquals("hello", ConfigStore.readTextBounded(ByteArrayInputStream("hello".toByteArray()), 10))
        assertNull(ConfigStore.readTextBounded(ByteArrayInputStream(ByteArray(11) { 'a'.code.toByte() }), 10))
        assertEquals("", ConfigStore.readTextBounded(ByteArrayInputStream(ByteArray(0)), 10))
    }

    @Test
    fun importLimitIsAtLeastReasonableConfigSize() {
        assertEquals(256 * 1024, ConfigStore.MAX_IMPORT_BYTES)
    }
}
