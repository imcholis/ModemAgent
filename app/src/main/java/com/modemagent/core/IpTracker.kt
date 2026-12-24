package com.modemagent.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Tracks the mobile data IP (rmnet*) and keeps a small persisted history of changes. */
object IpTracker {
    private const val MAX_HISTORY = 10

    data class Entry(val ip: String, val at: Long)

    private val lock = Any()
    @Volatile private var appContext: Context? = null
    private var loaded = false
    private var lastIp = ""
    private var lastChangeAt = 0L
    private val history = ArrayList<Entry>()

    fun init(context: Context) {
        appContext = context.applicationContext
        synchronized(lock) {
            if (loaded) return
            loaded = true
            loadLocked()
        }
    }

    /**
     * Records an observed mobile IP. Returns the previous IP when it changed from a known
     * non-empty IP, or null when unchanged / first observation / blank.
     */
    fun observe(ip: String, nowMs: Long): String? {
        val clean = ip.trim()
        if (clean.isEmpty()) return null
        synchronized(lock) {
            if (clean == lastIp) return null
            val prev = if (lastIp.isEmpty()) null else lastIp
            lastIp = clean
            lastChangeAt = nowMs
            history.add(0, Entry(clean, nowMs))
            while (history.size > MAX_HISTORY) history.removeAt(history.size - 1)
            saveLocked()
            return prev
        }
    }

    fun last(): String = synchronized(lock) { lastIp }
    fun lastChangeAt(): Long = synchronized(lock) { lastChangeAt }
    fun history(): List<Entry> = synchronized(lock) { ArrayList(history) }

    fun summaryText(): String = synchronized(lock) {
        if (lastIp.isEmpty()) return "belum ada IP modem"
        val sb = StringBuilder("IP $lastIp")
        if (lastChangeAt > 0) sb.append(" · ganti ").append(ago(lastChangeAt))
        if (history.size > 1) sb.append(" (").append(history.size).append(" riwayat)")
        sb.toString()
    }

    private fun ago(epochMs: Long): String {
        val d = System.currentTimeMillis() - epochMs
        return when {
            d < 0 -> "-"
            d < 60_000 -> "${d / 1000} dtk lalu"
            d < 3_600_000 -> "${d / 60_000} mnt lalu"
            d < 86_400_000 -> "${d / 3_600_000} jam lalu"
            else -> "${d / 86_400_000} hari lalu"
        }
    }

    private fun file(ctx: Context): File = File(ctx.filesDir, "ip_history.json")

    private fun loadLocked() {
        val ctx = appContext ?: return
        val f = file(ctx)
        if (!f.exists()) return
        try {
            val o = JSONObject(f.readText(Charsets.UTF_8))
            lastIp = o.optString("lastIp", "")
            lastChangeAt = o.optLong("lastChangeAt", 0L)
            history.clear()
            val arr = o.optJSONArray("history")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    val ip = e.optString("ip", "")
                    if (ip.isNotEmpty() && history.size < MAX_HISTORY) {
                        history.add(Entry(ip, e.optLong("at", 0L)))
                    }
                }
            }
        } catch (t: Throwable) {
            AgentLog.w("IP", "ip_history.json rusak, mulai baru: ${t.message}")
        }
    }

    private fun saveLocked() {
        val ctx = appContext ?: return
        try {
            val arr = JSONArray()
            for (e in history) arr.put(JSONObject().put("ip", e.ip).put("at", e.at))
            val o = JSONObject()
                .put("lastIp", lastIp)
                .put("lastChangeAt", lastChangeAt)
                .put("history", arr)
            file(ctx).writeText(o.toString(), Charsets.UTF_8)
        } catch (t: Throwable) {
            AgentLog.w("IP", "save gagal: ${t.message}")
        }
    }

    /** Test helper. */
    fun resetForTest() {
        synchronized(lock) {
            lastIp = ""
            lastChangeAt = 0L
            history.clear()
            appContext = null
            loaded = false
        }
    }
}
