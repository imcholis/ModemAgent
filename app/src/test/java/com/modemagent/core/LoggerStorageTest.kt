package com.modemagent.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class LoggerStorageTest {
    @Test
    fun logFileStaysInPrivateAppStorage() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        AgentLog.resetForTest()
        AgentLog.init(ctx)
        val file = AgentLog.logFile()
        assertNotNull("logFile harus tersedia", file)
        assertTrue(
            "log agent harus di penyimpanan privat aplikasi, bukan storage publik: ${file!!.absolutePath}",
            file.absolutePath.startsWith(ctx.filesDir.absolutePath)
        )
    }
}
