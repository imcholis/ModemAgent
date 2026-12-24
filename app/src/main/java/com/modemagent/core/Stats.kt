package com.modemagent.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TreeMap

/**
 * Lightweight persistent statistics for the Status "Statistik" card and /status:
 * refresh/outage/reboot counters, last recovery duration, rolling latency samples,
 * per-hour probe buckets (24h uptime + latency chart) and refreshes per day.
 * Persisted to filesDir/stats.json (throttled saves; forced on counters).
 */
object Stats {
    private const val MAX_SAMPLES = 288
    private const val HOURS_KEEP = 24
    private const val DAYS_KEEP = 7
    private const val HOUR_MS = 3_600_000L
    private const val SAVE_MIN_INTERVAL_MS = 30_000L

    data class HourStat(
        val hourStartMs: Long,
        val ok: Int,
        val fail: Int,
        val latencyAvgMs: Long
    ) {
        val total: Int get() = ok + fail
    }

    private class Bucket(var hourStartMs: Long) {
        var ok = 0
        var fail = 0
        var latencySum = 0L
        var latencyCount = 0
    }

    private val lock = Any()
    @Volatile private var appContext: Context? = null
    private var loaded = false
    private var lastSaveAt = 0L

    var refreshTotal = 0
        private set
    var refreshOk = 0
        private set
    var refreshFail = 0
        private set
    var outageTotal = 0
        private set
    var lastOutageAt = 0L
        private set
    var lastRecoveredAt = 0L
        private set
    var lastRecoveryMs = 0L
        private set
    var rebootTotal = 0
        private set
    var lastRebootAt = 0L
        private set
    private val latencies = ArrayDeque<Long>()
    private val hourBuckets = TreeMap<Long, Bucket>()
    private val refreshDays = LinkedHashMap<String, Int>()

    fun init(context: Context) {
        appContext = context.applicationContext
        synchronized(lock) {
            if (loaded) return
            loaded = true
            loadLocked()
        }
    }

    private fun file(ctx: Context): File = File(ctx.filesDir, "stats.json")

    private fun loadLocked() {
        val ctx = appContext ?: return
        val f = file(ctx)
        if (!f.exists()) return
        try {
            val o = JSONObject(f.readText(Charsets.UTF_8))
            refreshTotal = o.optInt("refreshTotal", 0)
            refreshOk = o.optInt("refreshOk", 0)
            refreshFail = o.optInt("refreshFail", 0)
            outageTotal = o.optInt("outageTotal", 0)
            lastOutageAt = o.optLong("lastOutageAt", 0L)
            lastRecoveredAt = o.optLong("lastRecoveredAt", 0L)
            lastRecoveryMs = o.optLong("lastRecoveryMs", 0L)
            rebootTotal = o.optInt("rebootTotal", 0)
            lastRebootAt = o.optLong("lastRebootAt", 0L)
            latencies.clear()
            val arr = o.optJSONArray("latencies")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    if (latencies.size < MAX_SAMPLES) latencies.addLast(arr.optLong(i))
                }
            }
            hourBuckets.clear()
            val harr = o.optJSONArray("hours")
            if (harr != null) {
                for (i in 0 until harr.length()) {
                    val h = harr.optJSONObject(i) ?: continue
                    val bucket = Bucket(h.optLong("hour", 0L))
                    bucket.ok = h.optInt("ok", 0)
                    bucket.fail = h.optInt("fail", 0)
                    bucket.latencySum = h.optLong("latencySum", 0L)
                    bucket.latencyCount = h.optInt("latencyCount", 0)
                    hourBuckets[bucket.hourStartMs] = bucket
                }
                while (hourBuckets.size > HOURS_KEEP) hourBuckets.pollFirstEntry()
            }
            refreshDays.clear()
            val days = o.optJSONObject("refreshDays")
            if (days != null) {
                val it = days.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    refreshDays[k] = days.optInt(k, 0)
                }
                while (refreshDays.size > DAYS_KEEP) {
                    refreshDays.remove(refreshDays.keys.first())
                }
            }
        } catch (t: Throwable) {
            AgentLog.w("STATS", "stats.json rusak, mulai baru: ${t.message}")
        }
    }

    fun snapshot(): JSONObject = synchronized(lock) {
        val hourlyArr = JSONArray()
        for (h in hourly()) {
            hourlyArr.put(
                JSONObject()
                    .put("hour", h.hourStartMs)
                    .put("ok", h.ok)
                    .put("fail", h.fail)
                    .put("latencyAvgMs", h.latencyAvgMs)
            )
        }
        val up = uptime24hPct()
        val days = JSONObject()
        for ((k, v) in refreshDays) days.put(k, v)
        JSONObject()
            .put("refreshTotal", refreshTotal)
            .put("refreshOk", refreshOk)
            .put("refreshFail", refreshFail)
            .put("outageTotal", outageTotal)
            .put("lastOutageAt", lastOutageAt)
            .put("lastRecoveredAt", lastRecoveredAt)
            .put("lastRecoveryMs", lastRecoveryMs)
            .put("rebootTotal", rebootTotal)
            .put("lastRebootAt", lastRebootAt)
            .put("latencySamples", latencies.size)
            .put("latencyAvgMs", avgLatencyMs())
            .put("uptime24hPct", if (up < 0) JSONObject.NULL else up)
            .put("refreshToday", refreshToday())
            .put("hourly", hourlyArr)
            .put("refreshDays", days)
    }

    fun recordProbe(ok: Boolean, latencyMs: Long, nowMs: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            if (ok && latencyMs >= 0) {
                if (latencies.size >= MAX_SAMPLES) latencies.removeFirst()
                latencies.addLast(latencyMs)
            }
            val hour = nowMs - Math.floorMod(nowMs, HOUR_MS)
            val b = hourBuckets[hour] ?: Bucket(hour).also { hourBuckets[hour] = it }
            if (ok) b.ok++ else b.fail++
            if (ok && latencyMs >= 0) {
                b.latencySum += latencyMs
                b.latencyCount++
            }
            while (hourBuckets.size > HOURS_KEEP) hourBuckets.pollFirstEntry()
        }
        save(false)
    }

    fun recordOutageStart(nowMs: Long) {
        synchronized(lock) {
            outageTotal++
            lastOutageAt = nowMs
        }
        save(true)
    }

    fun recordRecovery(nowMs: Long) {
        synchronized(lock) {
            lastRecoveredAt = nowMs
            lastRecoveryMs = if (lastOutageAt in 1..nowMs) nowMs - lastOutageAt else 0L
        }
        save(true)
    }

    fun recordRefresh(ok: Boolean, nowMs: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            refreshTotal++
            if (ok) refreshOk++ else refreshFail++
            val key = dayKey(nowMs)
            refreshDays[key] = (refreshDays[key] ?: 0) + 1
            while (refreshDays.size > DAYS_KEEP) {
                refreshDays.remove(refreshDays.keys.first())
            }
        }
        save(true)
    }

    fun recordReboot(nowMs: Long) {
        synchronized(lock) {
            rebootTotal++
            lastRebootAt = nowMs
        }
        save(true)
    }

    fun avgLatencyMs(): Long = synchronized(lock) {
        if (latencies.isEmpty()) return -1L
        var sum = 0L
        for (v in latencies) sum += v
        sum / latencies.size
    }

    fun dayKey(nowMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))

    fun refreshToday(nowMs: Long = System.currentTimeMillis()): Int =
        synchronized(lock) { refreshDays[dayKey(nowMs)] ?: 0 }

    /** 24 hourly buckets ending at the current hour (oldest → newest). */
    fun hourly(nowMs: Long = System.currentTimeMillis()): List<HourStat> = synchronized(lock) {
        val currentHour = nowMs - Math.floorMod(nowMs, HOUR_MS)
        val out = ArrayList<HourStat>(HOURS_KEEP)
        for (i in HOURS_KEEP - 1 downTo 0) {
            val h = currentHour - i * HOUR_MS
            val b = hourBuckets[h]
            out.add(
                if (b == null) HourStat(h, 0, 0, -1L)
                else HourStat(
                    h,
                    b.ok,
                    b.fail,
                    if (b.latencyCount > 0) b.latencySum / b.latencyCount else -1L
                )
            )
        }
        out
    }

    /** Uptime percentage over the 24 hourly buckets, or -1 when nothing was probed. */
    fun uptime24hPct(nowMs: Long = System.currentTimeMillis()): Double = synchronized(lock) {
        var ok = 0
        var total = 0
        for (h in hourly(nowMs)) {
            ok += h.ok
            total += h.total
        }
        if (total == 0) -1.0 else ok * 100.0 / total
    }

    fun summaryText(): String = synchronized(lock) {
        val sb = StringBuilder()
        sb.append("Pemulihan $refreshTotal× · Berhasil $refreshOk · Gagal $refreshFail · Internet Putus $outageTotal×\n")
        sb.append("Reboot $rebootTotal×")
        if (lastRebootAt > 0) sb.append(" (").append(ago(lastRebootAt)).append(")")
        if (lastRecoveredAt > 0) {
            sb.append(" · Pulih ").append(ago(lastRecoveredAt))
            if (lastRecoveryMs > 0) sb.append(" (").append(Notifier.formatDuration(lastRecoveryMs)).append(")")
        }
        val avg = avgLatencyMs()
        if (avg >= 0) sb.append("\nLatensi rata-rata ").append(avg).append(" ms (").append(latencies.size).append(" sampel)")
        val up = uptime24hPct()
        if (up >= 0) sb.append("\nKetersediaan 24 jam ").append(String.format(Locale.US, "%.1f%%", up))
        sb.append(" · Pemulihan hari ini ").append(refreshToday()).append("×")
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

    private fun save(force: Boolean) {
        val ctx = appContext ?: return
        synchronized(lock) {
            val now = System.currentTimeMillis()
            if (!force && now - lastSaveAt < SAVE_MIN_INTERVAL_MS) return
            lastSaveAt = now
            try {
                val o = snapshot()
                val arr = JSONArray()
                for (v in latencies) arr.put(v)
                o.put("latencies", arr)
                val harr = JSONArray()
                for ((h, b) in hourBuckets) {
                    harr.put(
                        JSONObject()
                            .put("hour", h)
                            .put("ok", b.ok)
                            .put("fail", b.fail)
                            .put("latencySum", b.latencySum)
                            .put("latencyCount", b.latencyCount)
                    )
                }
                o.put("hours", harr)
                val days = JSONObject()
                for ((k, v) in refreshDays) days.put(k, v)
                o.put("refreshDays", days)
                file(ctx).writeText(o.toString(), Charsets.UTF_8)
            } catch (t: Throwable) {
                AgentLog.w("STATS", "save gagal: ${t.message}")
            }
        }
    }

    /** Test helper: clears in-memory state (no file I/O). */
    fun resetForTest() {
        synchronized(lock) {
            refreshTotal = 0
            refreshOk = 0
            refreshFail = 0
            outageTotal = 0
            lastOutageAt = 0L
            lastRecoveredAt = 0L
            lastRecoveryMs = 0L
            rebootTotal = 0
            lastRebootAt = 0L
            latencies.clear()
            hourBuckets.clear()
            refreshDays.clear()
            appContext = null
            loaded = false
            lastSaveAt = 0L
        }
    }
}
