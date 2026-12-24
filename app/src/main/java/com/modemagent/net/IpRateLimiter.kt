package com.modemagent.net

import java.util.ArrayDeque

/** Sliding-window rate limiter per alamat IP; clock dapat diinjeksi untuk test. */
internal class IpRateLimiter(
    maxRequests: Int,
    windowMs: Long,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    private val maxRequests = maxRequests.coerceAtLeast(1)
    private val windowMs = windowMs.coerceAtLeast(1L)
    private val hits = HashMap<String, ArrayDeque<Long>>()

    @Synchronized
    fun allow(ip: String): Boolean {
        val now = nowMs()
        val q = hits.getOrPut(ip) { ArrayDeque() }
        pruneQueue(q, now)
        if (q.size >= maxRequests) return false
        q.addLast(now)
        if (hits.size > 128) prune(now)
        return true
    }

    private fun pruneQueue(q: ArrayDeque<Long>, now: Long) {
        while (q.isNotEmpty()) {
            val first = q.peekFirst() ?: break
            if (now - first < windowMs) break
            q.pollFirst()
        }
    }

    private fun prune(now: Long) {
        val it = hits.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            pruneQueue(e.value, now)
            if (e.value.isEmpty()) it.remove()
        }
    }
}
