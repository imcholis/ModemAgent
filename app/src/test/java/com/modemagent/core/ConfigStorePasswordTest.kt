package com.modemagent.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RoboConfig

@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [34])
class ConfigStorePasswordTest {
    private fun ctx(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun legacyTokenConfigMigratesToDefaultPasswordHash() {
        val ctx = ctx()
        ConfigStore.init(ctx)
        val legacy = JSONObject().put("enabled", true).put("httpApiToken", "old-token-1234567890")
        ConfigStore.configFile(ctx).writeText(legacy.toString(2), Charsets.UTF_8)
        val loaded = ConfigStore.reload()
        assertTrue(PasswordAuth.verifyHash(loaded.httpApiPasswordHash, PasswordAuth.DEFAULT_PASSWORD))
        assertFalse(PasswordAuth.verifyHash(loaded.httpApiPasswordHash, "old-token-1234567890"))
        val saved = ConfigStore.configFile(ctx).readText(Charsets.UTF_8)
        assertFalse(saved.contains("httpApiToken"))
        assertTrue(saved.contains("httpApiPasswordHash"))
    }

    @Test
    fun blankHashIsFilledWithDefaultPasswordHash() {
        val ctx = ctx()
        ConfigStore.init(ctx)
        val updated = ConfigStore.update(Config.DEFAULTS.copy(httpApiPasswordHash = ""))
        assertTrue(PasswordAuth.isValidHash(updated.httpApiPasswordHash))
        assertTrue(PasswordAuth.verifyHash(updated.httpApiPasswordHash, PasswordAuth.DEFAULT_PASSWORD))
    }

    @Test
    fun resetHashCanBeStoredAndVerified() {
        val ctx = ctx()
        ConfigStore.init(ctx)
        val hash = PasswordAuth.createHash("newpass1", iterations = 1_000)
        val updated = ConfigStore.update(ConfigStore.get().copy(httpApiPasswordHash = hash))
        assertTrue(PasswordAuth.verifyHash(updated.httpApiPasswordHash, "newpass1"))
        assertTrue(PasswordAuth.verifyHash(ConfigStore.get().httpApiPasswordHash, "newpass1"))
    }
}
