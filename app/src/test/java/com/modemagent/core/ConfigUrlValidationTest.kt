package com.modemagent.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigUrlValidationTest {
    @Test
    fun urlFieldsMustBeValidHttpUrls() {
        assertTrue(Config(updateUrl = "httpfoo").validate().isNotEmpty())
        assertTrue(Config(updateUrl = "ftp://example.com/update.json").validate().isNotEmpty())
        assertTrue(Config(updateUrl = "https://example.com/update.json").validate().isEmpty())
        assertTrue(Config(updateUrl = "http://192.168.1.10:8080/update.json").validate().isEmpty())
        assertTrue(Config(aiBaseUrl = "javascript:alert(1)").validate().isNotEmpty())
        assertTrue(Config(aiBaseUrl = "http://192.168.1.10:11434/v1").validate().isEmpty())
    }

    @Test
    fun urlValidatorRejectsBadPortsAndControlChars() {
        assertTrue(Config(updateUrl = "https://example.com:99999/update.json").validate().isNotEmpty())
        assertTrue(Config(updateUrl = "https://example.com:0/update.json").validate().isNotEmpty())
        assertTrue(Config(updateUrl = "https://example.com/up\u0001date.json").validate().isNotEmpty())
        assertTrue(Config(updateUrl = "https://example.com:65535/update.json").validate().isEmpty())
        assertFalse(Config.isValidHttpUrl("https://x:99999/a"))
        assertFalse(Config.isValidHttpUrl("https://x/a b"))
        assertTrue(Config.isValidHttpUrl("https://x:443/a?b=c"))
    }
}
