package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigTest {
    @Test
    fun defaultsAreValid() {
        assertTrue(Config.DEFAULTS.validate().isEmpty())
    }

    @Test
    fun sanitizedClampsOutOfRangeValues() {
        val bad = Config(
            hosts = listOf("bad host!", ""),
            probeIntervalMs = 10,
            probeTimeoutMs = 1,
            failuresBeforeRefresh = 0,
            airplaneMode = "v9",
            batteryHighPct = 30,
            batteryLowPct = 40,
            httpApiPort = 80
        ).sanitized()
        assertEquals(Config.DEFAULTS.hosts, bad.hosts)
        assertEquals(1_000L, bad.probeIntervalMs)
        assertEquals(500, bad.probeTimeoutMs)
        assertEquals(1, bad.failuresBeforeRefresh)
        assertEquals("v1", bad.airplaneMode)
        assertTrue(bad.batteryLowPct < bad.batteryHighPct)
        assertEquals(1024, bad.httpApiPort)
        assertTrue(bad.validate().isEmpty())
    }

    @Test
    fun jsonRoundTrip() {
        val c = Config.DEFAULTS.copy(
            hosts = listOf("9.9.9.9", "104.18.1.198"),
            failuresBeforeRefresh = 3,
            batteryLowPct = 45,
            telegramBotToken = "tok",
            httpApiPasswordHash = PasswordAuth.createHash("secret", iterations = 1_000)
        )
        assertEquals(c, Config.fromJson(c.toJson(), Config.DEFAULTS))
    }

    @Test
    fun fromJsonFallsBackToBase() {
        val base = Config.DEFAULTS.copy(failuresBeforeRefresh = 5, hosts = listOf("1.2.3.4"))
        val parsed = Config.fromJson(org.json.JSONObject("{}"), base)
        assertEquals(5, parsed.failuresBeforeRefresh)
        assertEquals(listOf("1.2.3.4"), parsed.hosts)
    }

    @Test
    fun validateCatchesProblems() {
        assertTrue(Config(airplaneMode = "v3").validate().isNotEmpty())
        assertTrue(Config(batteryHighPct = 50, batteryLowPct = 60).validate().isNotEmpty())
        assertTrue(Config(hosts = emptyList()).validate().isNotEmpty())
        assertTrue(Config(smsForwardEnabled = true).validate().isNotEmpty())
        assertTrue(Config(httpApiPort = 70000).validate().isNotEmpty())
    }

    @Test
    fun publicJsonHidesSecrets() {
        val c = Config.DEFAULTS.copy(
            httpApiPasswordHash = PasswordAuth.createHash("secret", iterations = 1_000),
            telegramBotToken = "b",
            telegramChatId = "c"
        )
        val pub = c.toPublicJson()
        assertFalse(pub.has("httpApiPasswordHash"))
        assertFalse(pub.has("telegramBotToken"))
        assertFalse(pub.has("telegramChatId"))
        assertTrue(c.toJson().has("httpApiPasswordHash"))
    }

    @Test
    fun v12FieldsValidateAndClamp() {
        assertTrue(
            Config(
                batteryAlertEnabled = false,
                batteryAlertLowPct = 15,
                thermalAlertEnabled = false,
                thermalLimitC = 70,
                thermalPause = false,
                signalAlertEnabled = false,
                lteGuardEnabled = true,
                ltePreferredMode = 9,
                dataSimIndex = 1,
                tetherStallRecover = true,
                tetherStallMin = 5,
                dataQuotaMb = 50_000,
                dataAlertPct = 80
            ).validate().isEmpty()
        )
        assertTrue(Config(thermalLimitC = 10).validate().isNotEmpty())
        assertTrue(Config(batteryAlertLowPct = 0).validate().isNotEmpty())
        assertTrue(Config(dataSimIndex = 2).validate().isNotEmpty())
        assertTrue(Config(ltePreferredMode = 99).validate().isNotEmpty())
        assertTrue(Config(tetherStallMin = 0).validate().isNotEmpty())
        assertTrue(Config(dataAlertPct = 5).validate().isNotEmpty())
        val clamped = Config(thermalLimitC = 5, tetherStallMin = 999, dataSimIndex = 5, ltePreferredMode = 77).sanitized()
        assertEquals(40, clamped.thermalLimitC)
        assertEquals(120, clamped.tetherStallMin)
        assertEquals(1, clamped.dataSimIndex)
        assertEquals(22, clamped.ltePreferredMode)
        assertTrue(clamped.validate().isEmpty())
    }

    @Test
    fun apnGuardFieldsValidateAndRoundTrip() {
        val c = Config.DEFAULTS.copy(
            apnGuardEnabled = true,
            apnGuardName = "Telkomsel Internet",
            apnGuardApn = "internet",
            apnGuardType = "default,supl",
            apnGuardNumeric = "51010"
        )
        assertTrue(c.validate().isEmpty())
        assertEquals(c, Config.fromJson(c.toJson(), Config.DEFAULTS))
        assertTrue(Config(apnGuardEnabled = true).validate().isNotEmpty())
        assertTrue(Config(apnGuardEnabled = true, apnGuardName = "X").validate().isNotEmpty())
        assertTrue(Config(apnGuardNumeric = "123").validate().isNotEmpty())
        val cleaned = Config.DEFAULTS.copy(apnGuardName = " X ", apnGuardApn = " apn ", apnGuardType = " ").sanitized()
        assertEquals("X", cleaned.apnGuardName)
        assertEquals("apn", cleaned.apnGuardApn)
        assertEquals("default,supl", cleaned.apnGuardType)
        val pub = c.toPublicJson()
        assertTrue(pub.has("apnGuardEnabled"))
        assertFalse(pub.has("password"))
    }

    @Test
    fun stbRoutingFieldDefaultsOffAndRoundTrips() {
        assertFalse(Config.DEFAULTS.stbRoutingEnabled)
        // Config lama tanpa field baru tetap terbaca dengan default false.
        assertFalse(Config.fromJson(org.json.JSONObject("{}"), Config.DEFAULTS).stbRoutingEnabled)
        assertFalse(Config.fromJson(org.json.JSONObject("{}")).stbRoutingEnabled)
        val c = Config.DEFAULTS.copy(stbRoutingEnabled = true)
        assertTrue(c.validate().isEmpty())
        assertTrue(c.toJson().getBoolean("stbRoutingEnabled"))
        assertEquals(c, Config.fromJson(c.toJson(), Config.DEFAULTS))
        assertTrue(c.sanitized().stbRoutingEnabled)
    }

    @Test
    fun bandFieldsValidateSanitizeAndRoundTrip() {
        val c = Config.DEFAULTS.copy(
            bandLockEnabled = true,
            bandLockBands = "8, 3, 3",
            bandLockBackend = "AT",
            bandLockReapply = false,
            bandLockFailSafeMs = 45_000L,
            bandAtLockCmd = "AT+EBAND={bands}",
            bandAtResetCmd = "AT+EBAND=0xFFFF",
            dataAlertEnabled = false,
            techMode = true
        ).sanitized()
        assertEquals("3,8", c.bandLockBands)
        assertEquals("at", c.bandLockBackend)
        assertTrue(c.validate().isEmpty())
        assertEquals(c, Config.fromJson(c.toJson(), Config.DEFAULTS))
        assertTrue(Config(bandLockEnabled = true, bandLockBands = "").validate().isNotEmpty())
        assertTrue(Config(bandLockBands = "3,99").validate().isNotEmpty())
        assertTrue(Config(bandLockBackend = "nope").validate().isNotEmpty())
        assertTrue(Config(bandLockFailSafeMs = 1000L).validate().isNotEmpty())
        assertTrue(Config(bandAtLockCmd = "AT\nBAD").validate().isNotEmpty())
        val cleaned = Config.DEFAULTS.copy(bandLockBackend = "NOPE", bandLockFailSafeMs = 999_999L).sanitized()
        assertEquals("auto", cleaned.bandLockBackend)
        assertEquals(300_000L, cleaned.bandLockFailSafeMs)
        assertTrue(cleaned.validate().isEmpty())
    }
}
