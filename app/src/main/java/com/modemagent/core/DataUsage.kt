package com.modemagent.core

import android.content.Context
import android.net.TrafficStats
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Monthly mobile data usage counter (rx+tx) derived from TrafficStats mobile byte
 * counters (since-boot). Persists in filesDir/data_usage.json; the month rolls over
 * automatically. Pure state transition ([advance]) is unit-tested.
 */
object DataUsage {
    data class State(
        val monthKey: String = "",
        val usedRx: Long = 0L,
        val usedTx: Long = 0L,
        val lastRawRx: Long = 0L,
        val lastRawTx: Long = 0L
    ) {
        val usedBytes: Long get() = usedRx + usedTx
    }

    private val lock = Any()
    @Volatile private var appContext: Context? = null
    private var loaded = false
    private var state = State()
    private var lastSaveAt = 0L

    fun init(context: Context) {
        appContext = context.applicationContext
        synchronized(lock) {
            if (loaded) return
            loaded = true
            loadLocked()
        }
    }

    fun monthKey(nowMs: Long): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date(nowMs))

    /** Pure month/reboot-aware accumulator. Negative raw values (unsupported) are ignored. */
    fun advance(prev: State, rawRx: Long, rawTx: Long, monthKey: String): State {
        if (rawRx < 0 || rawTx < 0) return prev
        if (prev.monthKey != monthKey) {
            // New month (or first run): start counting from the current counters.
            return State(monthKey = monthKey, usedRx = 0L, usedTx = 0L, lastRawRx = rawRx, lastRawTx = rawTx)
        }
        // A smaller raw counter means the device rebooted; count the new boot's bytes.
        val dRx = if (rawRx >= prev.lastRawRx) rawRx - prev.lastRawRx else rawRx
        val dTx = if (rawTx >= prev.lastRawTx) rawTx - prev.lastRawTx else rawTx
        return State(
            monthKey = monthKey,
            usedRx = prev.usedRx + dRx,
            usedTx = prev.usedTx + dTx,
            lastRawRx = rawRx,
            lastRawTx = rawTx
        )
    }

    /** Quota threshold reached: 0 none, alertPct (e.g. 80) or 100. quotaMb<=0 → 0. */
    fun quotaThreshold(usedBytes: Long, quotaMb: Int, alertPct: Int): Int {
        if (quotaMb <= 0 || usedBytes < 0) return 0
        val quotaBytes = quotaMb.toLong() * 1024L * 1024L
        if (quotaBytes <= 0L) return 0
        if (usedBytes >= quotaBytes) return 100
        val pct = usedBytes * 100.0 / quotaBytes
        return if (pct >= alertPct.coerceIn(1, 100)) alertPct else 0
    }

    /** Samples TrafficStats mobile counters, advances the month accumulator and persists. */
    fun observe(nowMs: Long = System.currentTimeMillis()): State {
        val rawRx = try {
            TrafficStats.getMobileRxBytes()
        } catch (_: Throwable) {
            -1L
        }
        val rawTx = try {
            TrafficStats.getMobileTxBytes()
        } catch (_: Throwable) {
            -1L
        }
        val key = monthKey(nowMs)
        val snapshot: State
        synchronized(lock) {
            state = advance(state, rawRx, rawTx, key)
            snapshot = state
            val ctx = appContext
            if (ctx != null && nowMs - lastSaveAt >= 30_000L) {
                lastSaveAt = nowMs
                try {
                    File(ctx.filesDir, "data_usage.json").writeText(
                        JSONObject()
                            .put("monthKey", state.monthKey)
                            .put("usedRx", state.usedRx)
                            .put("usedTx", state.usedTx)
                            .put("lastRawRx", state.lastRawRx)
                            .put("lastRawTx", state.lastRawTx)
                            .toString(),
                        Charsets.UTF_8
                    )
                } catch (t: Throwable) {
                    AgentLog.w("DATA", "save gagal: ${t.message}")
                }
            }
        }
        return snapshot
    }

    fun current(): State = synchronized(lock) { state }

    private fun loadLocked() {
        val ctx = appContext ?: return
        val f = File(ctx.filesDir, "data_usage.json")
        if (!f.exists()) return
        try {
            val o = JSONObject(f.readText(Charsets.UTF_8))
            state = State(
                monthKey = o.optString("monthKey", ""),
                usedRx = o.optLong("usedRx", 0L),
                usedTx = o.optLong("usedTx", 0L),
                lastRawRx = o.optLong("lastRawRx", 0L),
                lastRawTx = o.optLong("lastRawTx", 0L)
            )
        } catch (t: Throwable) {
            AgentLog.w("DATA", "data_usage.json rusak: ${t.message}")
        }
    }

    /** Test helper: clears in-memory state (no file I/O). */
    fun resetForTest() {
        synchronized(lock) {
            state = State()
            appContext = null
            loaded = false
            lastSaveAt = 0L
        }
    }
}
