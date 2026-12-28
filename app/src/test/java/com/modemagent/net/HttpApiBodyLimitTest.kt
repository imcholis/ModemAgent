package com.modemagent.net

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket
import java.net.Socket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class HttpApiBodyLimitTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun sendHeaderOnly(port: Int, path: String, contentLength: Int): Int {
        Socket("127.0.0.1", port).use { s ->
            s.soTimeout = 5_000
            val head = "POST $path HTTP/1.1\r\nHost: 127.0.0.1\r\n" +
                "Content-Length: $contentLength\r\n" +
                "Content-Type: application/json\r\n\r\n"
            s.getOutputStream().write(head.toByteArray(Charsets.US_ASCII))
            s.getOutputStream().flush()
            val line = s.getInputStream().bufferedReader(Charsets.US_ASCII).readLine() ?: return -1
            return line.split(" ").getOrNull(1)?.toIntOrNull() ?: -1
        }
    }

    private fun send(port: Int, path: String, body: ByteArray): Int {
        Socket("127.0.0.1", port).use { s ->
            s.soTimeout = 5_000
            val head = "POST $path HTTP/1.1\r\nHost: 127.0.0.1\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Content-Type: application/json\r\n\r\n"
            s.getOutputStream().write(head.toByteArray(Charsets.US_ASCII))
            s.getOutputStream().write(body)
            s.getOutputStream().flush()
            val line = s.getInputStream().bufferedReader(Charsets.US_ASCII).readLine() ?: return -1
            return line.split(" ").getOrNull(1)?.toIntOrNull() ?: -1
        }
    }

    private fun healthStatus(port: Int): Int {
        return try {
            Socket("127.0.0.1", port).use { s ->
                s.soTimeout = 1_500
                s.getOutputStream().write("GET /health HTTP/1.1\r\nHost: x\r\n\r\n".toByteArray(Charsets.US_ASCII))
                s.getOutputStream().flush()
                val line = s.getInputStream().bufferedReader(Charsets.US_ASCII).readLine() ?: return -1
                line.split(" ").getOrNull(1)?.toIntOrNull() ?: -1
            }
        } catch (_: Throwable) {
            -1
        }
    }

    @Test
    fun restartMovesListenerToNewPort() {
        val p1 = ServerSocket(0).use { it.localPort }
        val p2 = ServerSocket(0).use { it.localPort }
        val api = HttpApi(ctx, {}, headerTimeoutMs = 2_000, maxClients = 4)
        assertTrue(api.start(p1))
        assertEquals(200, healthStatus(p1))
        assertTrue(api.start(p2))
        assertTrue(api.isRunning())
        assertEquals("port baru harus melayani", 200, healthStatus(p2))
        assertNotEquals("port lama harus berhenti melayani", 200, healthStatus(p1))
        api.stop()
        assertTrue(!api.isRunning())
        assertNotEquals(200, healthStatus(p2))
    }

    @Test
    fun bodyLimitIsPathAware() {
        val port = ServerSocket(0).use { it.localPort }
        val api = HttpApi(ctx, {}, headerTimeoutMs = 2_000, maxClients = 4)
        assertTrue(api.start(port))
        try {
            val small = ByteArray(9_000) { 'a'.code.toByte() }
            assertEquals("body 9KB ke /status harus 413", 413, sendHeaderOnly(port, "/status", small.size))

            val configAllowed = send(port, "/config", small)
            assertEquals("body 9KB ke /config diteruskan ke auth (401)", 401, configAllowed)

            val importAllowed = send(port, "/apn/import", small)
            assertEquals("body 9KB ke /apn/import diteruskan ke auth (401)", 401, importAllowed)

            assertEquals("body >300KB ke /config harus 413", 413, sendHeaderOnly(port, "/config", 310_000))
        } finally {
            api.stop()
        }
    }
}
