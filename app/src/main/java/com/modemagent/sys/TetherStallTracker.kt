package com.modemagent.sys

/**
 * Detects a stalled USB tether interface: rndis0 rx/tx byte counters have not moved
 * for [stallMs] even though the interface was carrying traffic. Pure/time-injected.
 */
class TetherStallTracker(private val stallMs: Long) {
    private var lastRx = -1L
    private var lastTx = -1L
    private var lastChangeAt = 0L
    private var primed = false

    /**
     * Feed current rx/tx counters and a monotonic timestamp.
     * Returns true when a stall is detected; it re-arms for another [stallMs] window.
     */
    fun onSample(rx: Long, tx: Long, nowMs: Long): Boolean {
        if (rx < 0 || tx < 0) {
            reset()
            return false
        }
        if (!primed) {
            lastRx = rx
            lastTx = tx
            lastChangeAt = nowMs
            primed = true
            return false
        }
        if (rx != lastRx || tx != lastTx) {
            lastRx = rx
            lastTx = tx
            lastChangeAt = nowMs
            return false
        }
        if (rx + tx <= 0L) return false
        if (nowMs - lastChangeAt >= stallMs) {
            lastChangeAt = nowMs
            return true
        }
        return false
    }

    fun reset() {
        lastRx = -1L
        lastTx = -1L
        lastChangeAt = 0L
        primed = false
    }
}
