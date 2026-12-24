package com.modemagent.net

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket
import java.net.Socket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class HttpApiSlowClientTest {
    @Test
    fun slowHeaderClientDoesNotBlockOtherClients() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val port = ServerSocket(0).use { it.localPort }
        val api = HttpApi(ctx, {})
        assertTrue("server harus bind ke port $port", api.start(port))
        val slow = Socket("127.0.0.1", port)
        try {
            slow.soTimeout = 2_000
            // Kirim header sebagian lalu tahan koneksi (slowloris).
            slow.getOutputStream().write("GET /health HTTP/1.1\r\n".toByteArray(Charsets.US_ASCII))
            slow.getOutputStream().flush()
            Thread.sleep(200)
            Socket("127.0.0.1", port).use { fast ->
                fast.soTimeout = 1_500
                fast.getOutputStream().write("GET /health HTTP/1.1\r\nHost: x\r\n\r\n".toByteArray(Charsets.US_ASCII))
                fast.getOutputStream().flush()
                val status = fast.getInputStream().bufferedReader().readLine()
                assertTrue("klien lain harus tetap dilayani, dapat: $status", status?.contains(" 200 ") == true)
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
