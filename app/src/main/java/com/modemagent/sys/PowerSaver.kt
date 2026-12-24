package com.modemagent.sys

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import com.modemagent.core.AgentLog
import java.io.File

/** One-shot power saver applied after boot (replaces the MacroDroid "hemat daya" macro). */
object PowerSaver {
    /**
     * Penanda boot stabil untuk memastikan [applyOnce] hanya jalan sekali per boot,
     * bukan setiap kali service restart (update aplikasi, watchdog, crash).
     */
    fun bootMarker(context: Context): String {
        val bootCount = try {
            Settings.Global.getInt(context.contentResolver, "boot_count", -1)
        } catch (_: Throwable) {
            -1
        }
        val bootId = try {
            File("/proc/sys/kernel/random/boot_id").readText().trim()
        } catch (_: Throwable) {
            ""
        }
        return bootMarker(bootCount, bootId, SystemClock.elapsedRealtime())
    }

    internal fun bootMarker(bootCount: Int, bootId: String, elapsedMs: Long): String = when {
        bootCount >= 0 -> "boot:$bootCount"
        bootId.isNotBlank() -> "uuid:$bootId"
        else -> "elapsed:" + (elapsedMs / 86_400_000L)
    }

    private fun isScreenOn(context: Context): Boolean = try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isScreenOn
    } catch (_: Throwable) {
        false
    }

    fun applyOnce(context: Context): Boolean {
        val cmds = listOf(
            "svc wifi disable" to 4_000L,
            "svc bluetooth disable" to 4_000L,
            "settings put secure location_mode 0" to 3_000L,
            "settings put global bluetooth_on 0" to 3_000L,
            // Matches MacroDroid "HEMAT DAYA" SetPriorityMode option 2 (no interruptions).
            "settings put global zen_mode 2" to 3_000L
        )
        var failed = 0
        for ((cmd, timeout) in cmds) {
            val r = Shell.run(cmd, timeout)
            if (r.rc != 0) {
                failed++
                AgentLog.w("POWER", "$cmd gagal rc=${r.rc}")
            }
        }
        // keyevent 26 adalah toggle: hanya kirim kalau layar memang sedang ON.
        var screenOffOk = true
        if (isScreenOn(context)) {
            val r = Shell.run("input keyevent 26", 3_000L)
            screenOffOk = r.rc == 0
            if (!screenOffOk) {
                failed++
                AgentLog.w("POWER", "input keyevent 26 gagal rc=${r.rc}")
            }
        }
        AgentLog.i(
            "POWER",
            "power saver applied (wifi/bt/gps off, dnd on, screen ${if (screenOffOk) "off" else "gagal"})" +
                if (failed > 0) " · $failed gagal" else ""
        )
        return failed == 0
    }
}
