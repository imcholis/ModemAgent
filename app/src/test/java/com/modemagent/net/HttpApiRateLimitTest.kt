package com.modemagent.net

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket
import java.net.Socket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class HttpApiRateLimitTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun rejectsRequestsAbovePerIpLimit() {
        val port = ServerSocket(0).use { it.localPort }
        val api = HttpApi(
            ctx,
            {},
            headerTimeoutMs = 2_000,
            maxClients = 4,
            rateLimitPerMinute = 3,
            rateLimitWindowMs = 60_000L
        )
        assertTrue(api.start(port))
        try {
            assertEquals(200, call(port))
            assertEquals(200, call(port))
            assertEquals(200, call(port))
            assertEquals("request ke-4 harus 429", 429, call(port))
        } finally {
            api.stop()
        }
    }

    private fun call(port: Int): Int {
        Socket("127.0.0.1", port).use { s ->
            s.soTimeout = 2_000
            s.getOutputStream().write("GET /health HTTP/1.1\r\nHost: x\r\n\r\n".toByteArray(Charsets.US_ASCII))
            s.getOutputStream().flush()
            val line = s.getInputStream().bufferedReader().readLine() ?: return -1
            return line.split(" ").getOrNull(1)?.toIntOrNull() ?: -1
        }
    }
}
