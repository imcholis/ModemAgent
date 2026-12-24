package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkInstallTest {
    @Test
    fun validatesUrls() {
        assertTrue(ApkInstall.isHttpUrl("https://github.com/x/a.apk"))
        assertTrue(ApkInstall.isHttpUrl("http://192.168.1.1/a.apk"))
        assertFalse(ApkInstall.isHttpUrl("ftp://x/a.apk"))
        assertFalse(ApkInstall.isHttpUrl(""))
    }

    @Test
    fun derivesApkFileName() {
        assertEquals(
            "ModemAgent-1.1.0-debug.apk",
            ApkInstall.fileNameFrom("https://github.com/x/releases/download/v1.1.0/ModemAgent-1.1.0-debug.apk")
        )
        assertEquals("download.apk", ApkInstall.fileNameFrom("https://x.test/download?file=abc"))
        assertEquals("update.apk", ApkInstall.fileNameFrom("https://x.test/"))
    }
}
