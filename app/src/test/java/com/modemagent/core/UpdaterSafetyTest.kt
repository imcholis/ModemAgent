package com.modemagent.core

import org.json.JSONObject
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterSafetyTest {
    @Test
    fun rejectsUnsafeApkUrl() {
        assertNull(
            Updater.parse(
                JSONObject("{\"versionCode\":6,\"versionName\":\"1.0.5\",\"apkUrl\":\"javascript:alert(1)\"}")
            )
        )
        assertNull(
            Updater.parse(
                JSONObject("{\"versionCode\":6,\"versionName\":\"1.0.5\",\"apkUrl\":\"ftp://x/a.apk\"}")
            )
        )
        assertNull(
            Updater.parse(
                JSONObject("{\"versionCode\":6,\"versionName\":\"1.0.5\",\"apkUrl\":\"https://\"}")
            )
        )
        assertTrue(
            Updater.parse(
                JSONObject("{\"versionCode\":6,\"versionName\":\"1.0.5\",\"apkUrl\":\"https://x/a.apk\"}")
            ) != null
        )
    }
}
