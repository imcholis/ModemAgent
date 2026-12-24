package com.modemagent.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test
    fun parsesValidUpdateJson() {
        val info = Updater.parse(
            JSONObject("{\"versionCode\":5,\"versionName\":\"1.0.4\",\"apkUrl\":\"https://x/a.apk\",\"notes\":\"fix\"}")
        )
        assertEquals(5, info!!.versionCode)
        assertEquals("1.0.4", info.versionName)
        assertEquals("https://x/a.apk", info.apkUrl)
        assertEquals("fix", info.notes)
    }

    @Test
    fun rejectsInvalidJson() {
        assertNull(Updater.parse(JSONObject("{}")))
        assertNull(Updater.parse(JSONObject("{\"versionCode\":0}")))
    }

    @Test
    fun comparesVersions() {
        assertTrue(Updater.isNewer(3, 4))
        assertFalse(Updater.isNewer(4, 4))
        assertFalse(Updater.isNewer(5, 4))
    }
}
