package com.modemagent.net

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class HttpApiLimitsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun trickledHeaderHitsTotalDeadline() {
        val port = ServerSocket(0).use { it.localPort }
        val api = HttpApi(ctx, {}, headerTimeoutMs = 600, maxClients = 4)
        assertTrue(api.start(port))
        val started = System.currentTimeMillis()
        val line = AtomicReference<String?>(null)
        val s = Socket("127.0.0.1", port)
        try {
            s.soTimeout = 4_000
            val reader = Thread {
                try {
                    line.set(s.getInputStream().bufferedReader().readLine())
                } catch (_: Throwable) {
                }
            }
            reader.isDaemon = true
            reader.start()
            try {
                repeat(30) {
                    s.getOutputStream().write('G'.code)
                    s.getOutputStream().flush()
                    Thread.sleep(100)
                }
            } catch (_: Throwable) {
            }
            reader.join(3_000)
            val elapsed = System.currentTimeMillis() - started
            assertTrue(
                "header lambat harus diputus total deadline (<2500ms), elapsed=$elapsed line=${line.get()}",
                elapsed < 2_500 && line.get()?.contains("400") == true
            )
        } finally {
            try {
                s.close()
            } catch (_: Throwable) {
            }
            api.stop()
        }
    }

    @Test
    fun rejectsConnectionsBeyondMaxClients() {
        val port = ServerSocket(0).use { it.localPort }
        val api = HttpApi(ctx, {}, headerTimeoutMs = 2_000, maxClients = 1)
        assertTrue(api.start(port))
        val slow = Socket("127.0.0.1", port)
        try {
            slow.getOutputStream().write("GET /health HTTP/1.1\r\n".toByteArray(Charsets.US_ASCII))
            slow.getOutputStream().flush()
            Thread.sleep(200)
            Socket("127.0.0.1", port).use { second ->
                second.soTimeout = 1_500
                second.getOutputStream().write("GET /health HTTP/1.1\r\nHost: x\r\n\r\n".toByteArray(Charsets.US_ASCII))
                second.getOutputStream().flush()
                val line = try {
                    second.getInputStream().bufferedReader().readLine()
                } catch (_: Throwable) {
                    null
                }
                assertTrue("klien melebihi batas harus ditolak/ditutup, dapat: $line", line == null || !line.contains(" 200 "))
            }
        } finally {
            try {
                slow.close()
            } catch (_: Throwable) {
            }
            api.stop()
        }
    }
}
