package com.modemagent.sys

/** Detects one LTE → non-LTE (3G/H+/2G) fallback per LTE session. Pure. */
class NetFallbackDetector {
    private var last = ""
    private var alerted = false

    /** Returns true once when the observed type changed from LTE/LTE+ to anything else. */
    fun observe(type: String): Boolean {
        val t = type.trim()
        if (t.isEmpty() || t == "?") return false
        val prev = last
        last = t
        if (RadioInfo.isLteName(t)) {
            alerted = false
            return false
        }
        if (prev.isNotEmpty() && RadioInfo.isLteName(prev) && !alerted) {
            alerted = true
            return true
        }
        return false
    }

    fun reset() {
        last = ""
        alerted = false
    }
}
