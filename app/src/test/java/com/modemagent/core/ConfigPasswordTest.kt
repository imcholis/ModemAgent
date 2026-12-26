package com.modemagent.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigPasswordTest {
    @Test
    fun malformedPasswordHashIsInvalid() {
        val errors = Config.DEFAULTS.copy(httpApiPasswordHash = "not-a-valid-hash").validate()
        assertTrue(errors.any { it.contains("httpApiPasswordHash") })
    }

    @Test
    fun validPasswordHashIsAccepted() {
        val hash = PasswordAuth.createHash("123456", iterations = 1_000)
        val errors = Config.DEFAULTS.copy(httpApiPasswordHash = hash).validate()
        assertTrue(errors.isEmpty())
    }

    @Test
    fun publicJsonHidesPasswordHash() {
        val hash = PasswordAuth.createHash("123456", iterations = 1_000)
        val c = Config.DEFAULTS.copy(httpApiPasswordHash = hash)
        assertFalse(c.toPublicJson().has("httpApiPasswordHash"))
        assertTrue(c.toJson().has("httpApiPasswordHash"))
    }
}
