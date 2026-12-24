package com.modemagent.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class ApkStagingTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun stagedApkIsPrivateAndIndependentFromDownloadedSource() {
        val source = File(ctx.cacheDir, "downloaded.apk").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val (staged, err) = ApkInstall.stageForInstall(ctx, source)
        assertNull("staging harus sukses: $err", err)
        assertNotNull(staged)
        assertTrue(
            "APK staging harus di penyimpanan privat: ${staged!!.absolutePath}",
            staged.absolutePath.startsWith(ctx.filesDir.absolutePath)
        )
        assertEquals(4L, staged.length())
        // Mutasi file unduhan eksternal tidak boleh mengubah salinan privat yang diverifikasi/dipasang.
        source.writeBytes(byteArrayOf(9, 9, 9))
        assertEquals(listOf<Byte>(1, 2, 3, 4), staged.readBytes().toList())
    }

    @Test
    fun rejectsMissingOrEmptySource() {
        val missing = File(ctx.cacheDir, "nope.apk")
        val (staged, err) = ApkInstall.stageForInstall(ctx, missing)
        assertNull(staged)
        assertTrue(err != null && err.contains("tidak ditemukan"))
        val empty = File(ctx.cacheDir, "empty.apk").apply { writeBytes(ByteArray(0)) }
        val (staged2, err2) = ApkInstall.stageForInstall(ctx, empty)
        assertNull(staged2)
        assertTrue(err2 != null && err2.contains("kosong"))
    }
}
