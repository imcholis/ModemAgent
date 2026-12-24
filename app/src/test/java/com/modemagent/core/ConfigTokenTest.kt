package com.modemagent.core

import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigTokenTest {
    @Test
    fun shortHttpApiTokenIsInvalid() {
        val errors = Config.DEFAULTS.copy(httpApiToken = "short").validate()
        assertTrue(errors.any { it.contains("httpApiToken") })
    }

    @Test
    fun sixteenCharTokenIsValid() {
        val errors = Config.DEFAULTS.copy(httpApiToken = "1234567890abcdef").validate()
        assertTrue(errors.isEmpty())
    }

    @Test
    fun generatedTokenHasSafeLength() {
        assertTrue(ConfigStore.randomToken().length >= Config.MIN_TOKEN_LEN)
    }
}
