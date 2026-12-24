package com.modemagent.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NotifierTest {
    @Before
    fun setUp() {
        Notifier.resetForTest()
    }

    @After
    fun tearDown() {
        Notifier.resetForTest()
    }

    @Test
    fun rateLimitPerKey() {
        assertTrue(Notifier.allow("outage", 10_000L, 20_000L))
        assertFalse(Notifier.allow("outage", 15_000L, 20_000L))
        assertTrue(Notifier.allow("recovered", 15_000L, 20_000L)) // different key
        assertTrue(Notifier.allow("outage", 30_000L, 20_000L)) // interval passed
    }

    @Test
    fun formatsDuration() {
        assertEquals("45 dtk", Notifier.formatDuration(45_000L))
        assertEquals("1 mnt 5 dtk", Notifier.formatDuration(65_000L))
        assertEquals("2 jam 3 mnt", Notifier.formatDuration(7_380_000L))
        assertEquals("0 dtk", Notifier.formatDuration(-5L))
    }

    @Test
    fun eventDoesNothingWhenUnconfigured() {
        // Default config has empty bot token / chat id -> notifications disabled.
        assertFalse(Notifier.enabled())
        assertFalse(Notifier.event("outage", "x"))
        assertFalse(Notifier.test())
    }

    @Test
    fun telegramHelpers() {
        assertFalse(Telegram.isConfigured("", "1"))
        assertFalse(Telegram.isConfigured("t", " "))
        assertTrue(Telegram.isConfigured("t", "1"))
        val p = Telegram.buildFormPayload("123", "halo dunia & tes")
        assertTrue(p.startsWith("chat_id=123&text="))
        assertTrue(p.contains("halo+dunia+%26+tes"))
    }
}
