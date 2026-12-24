package com.modemagent.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.modemagent.receiver.WatchdogReceiver
import com.modemagent.sys.Reboot
import java.util.Calendar

/**
 * AlarmManager heartbeat (every 2 minutes):
 *  - restarts AgentService if it is not running or its heartbeat is stale
 *  - triggers the optional daily scheduled reboot (default 04:00)
 */
object Watchdog {
    private const val REQ_WATCHDOG = 1001
    private const val PREFS_WATCHDOG = "modemagent_watchdog"
    private const val PREFS_SERVICE = "modemagent_service"
    private const val INTERVAL_MS = 120_000L
    private const val HEARTBEAT_STALE_MS = 150_000L

    fun schedule(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context)
        val triggerAt = System.currentTimeMillis() + INTERVAL_MS
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } catch (_: Throwable) {
            try {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } catch (_: Throwable) {
            }
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val i = Intent(context, WatchdogReceiver::class.java)
        return PendingIntent.getBroadcast(context, REQ_WATCHDOG, i, PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun onWatchdog(context: Context) {
        val cfg = ConfigStore.get()
        val prefs = context.getSharedPreferences(PREFS_WATCHDOG, Context.MODE_PRIVATE)
        val nowEpoch = System.currentTimeMillis()

        if (cfg.enabled) {
            val heartbeat = context.getSharedPreferences(PREFS_SERVICE, Context.MODE_PRIVATE)
                .getLong("heartbeat_epoch", 0L)
            val stale = nowEpoch - heartbeat > HEARTBEAT_STALE_MS
            if (!AgentService.running || stale) {
                AgentLog.w("WATCHDOG", "service tidak hidup/heartbeat basi (running=${AgentService.running}, stale=$stale) -> start")
                AgentService.start(context)
            }

            if (cfg.autoReboot && cfg.rebootHour in 0..23) {
                val cal = Calendar.getInstance()
                val day = (cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)).toLong()
                if (cal.get(Calendar.HOUR_OF_DAY) == cfg.rebootHour && prefs.getLong("last_sched_reboot_day", -1L) != day) {
                    prefs.edit().putLong("last_sched_reboot_day", day).apply()
                    AgentLog.i("WATCHDOG", "scheduled reboot ${cfg.rebootHour}:00")
                    Reboot.reboot("scheduled daily reboot")
                }
            }
        }
        schedule(context)
    }
}
