package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BandNodeTest {
    @Test
    fun deviceNodeValidationRejectsTraversalAndInjection() {
        assertTrue(BandAt.isAllowedDeviceNode("/dev/ttyC0"))
        assertTrue(BandAt.isAllowedDeviceNode("/dev/ttyC2"))
        assertFalse(BandAt.isAllowedDeviceNode("/dev/../system/bin/sh"))
        assertFalse(BandAt.isAllowedDeviceNode("/dev/ttyC0/../ttyC1"))
        assertFalse(BandAt.isAllowedDeviceNode("/dev/ttyC0/"))
        assertFalse(BandAt.isAllowedDeviceNode("/dev/"))
        assertFalse(BandAt.isAllowedDeviceNode("/sys/class/thermal"))
        assertFalse(BandAt.isAllowedDeviceNode("/dev/ttyC0; reboot"))
        assertFalse(BandAt.isAllowedDeviceNode("/dev/ttyC0 extra"))
        assertFalse(BandAt.isAllowedDeviceNode(""))
    }
}

class ApkInstallVerifyTest {
    @Test
    fun isHttpUrlRejectsMalformedUrls() {
        assertTrue(ApkInstall.isHttpUrl("https://github.com/x/a.apk"))
        assertTrue(ApkInstall.isHttpUrl("http://192.168.1.1/a.apk?x=1"))
        assertFalse(ApkInstall.isHttpUrl("https://"))
        assertFalse(ApkInstall.isHttpUrl("javascript:alert(1)"))
        assertFalse(ApkInstall.isHttpUrl("ftp://x/a.apk"))
        assertFalse(ApkInstall.isHttpUrl("https://example.com/a b.apk"))
        assertFalse(ApkInstall.isHttpUrl("http:example.com/a.apk"))
        assertFalse(ApkInstall.isHttpUrl(""))
    }

    @Test
    fun verifyArchiveRejectsWrongPackage() {
        val err = ApkInstall.verifyArchive(
            expectedPackage = "com.modemagent",
            currentVersionCode = 19,
            expectedVersionCode = 20,
            archivePackage = "com.evil",
            archiveVersionCode = 20,
            archiveCerts = listOf("aa"),
            installedCerts = listOf("aa")
        )
        assertTrue(err != null && err.contains("Paket APK tidak sesuai"))
    }

    @Test
    fun verifyArchiveRejectsDowngradeAndOlderThanAnnounced() {
        val downgrade = ApkInstall.verifyArchive(
            "pkg", 19, 20, "pkg", 19, listOf("aa"), listOf("aa")
        )
        assertTrue(downgrade != null && downgrade.contains("tidak lebih baru"))
        val older = ApkInstall.verifyArchive(
            "pkg", 19, 21, "pkg", 20, listOf("aa"), listOf("aa")
        )
        assertTrue(older != null && older.contains("tidak sesuai pengumuman"))
    }

    @Test
    fun verifyArchiveRejectsMissingOrDifferentSigner() {
        val different = ApkInstall.verifyArchive(
            "pkg", 19, 20, "pkg", 20, listOf("bb"), listOf("aa")
        )
        assertTrue(different != null && different.contains("Sertifikat"))
        val missing = ApkInstall.verifyArchive(
            "pkg", 19, 20, "pkg", 20, emptyList(), listOf("aa")
        )
        assertTrue(missing != null && missing.contains("Sertifikat"))
        val noInstalled = ApkInstall.verifyArchive(
            "pkg", 19, 20, "pkg", 20, listOf("aa"), emptyList()
        )
        assertTrue(noInstalled != null && noInstalled.contains("Sertifikat"))
    }

    @Test
    fun verifyArchiveAcceptsMatchingUpdate() {
        assertNull(
            ApkInstall.verifyArchive(
                "com.modemagent", 19, 20,
                "com.modemagent", 20,
                listOf("aa", "bb"), listOf("bb", "aa")
            )
        )
        assertNull(
            ApkInstall.verifyArchive(
                "com.modemagent", 19, -1,
                "com.modemagent", 20,
                listOf("aa"), listOf("aa")
            )
        )
    }
}

class LoggerFormatterTest {
    @Test
    fun formatterIsNotSharedAcrossThreads() {
        val field = try {
            AgentLog::class.java.getDeclaredField("fmt")
        } catch (_: NoSuchFieldException) {
            null
        }
        assertTrue(
            "formatter tanggal harus ThreadLocal/per-thread, bukan dibagi antar thread",
            field == null || ThreadLocal::class.java.isAssignableFrom(field.type)
        )
    }
}
