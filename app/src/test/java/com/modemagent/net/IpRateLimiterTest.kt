package com.modemagent.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IpRateLimiterTest {
    @Test
    fun limitsPerIpAndResetsAfterWindow() {
        var now = 1_000L
        val limiter = IpRateLimiter(maxRequests = 2, windowMs = 1_000L, nowMs = { now })
        assertTrue(limiter.allow("10.0.0.1"))
        assertTrue(limiter.allow("10.0.0.1"))
        assertFalse("request ketiga dalam window harus ditolak", limiter.allow("10.0.0.1"))
        assertTrue("IP lain tidak boleh terblokir", limiter.allow("10.0.0.2"))
        now += 1_000L
        assertTrue("setelah window lewat harus boleh lagi", limiter.allow("10.0.0.1"))
    }
}
