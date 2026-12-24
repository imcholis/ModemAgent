package com.modemagent.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.modemagent.core.AgentLog
import com.modemagent.core.Watchdog

class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        try {
            AgentLog.init(context)
            Watchdog.onWatchdog(context)
        } catch (t: Throwable) {
            AgentLog.w("WATCHDOG", "error: ${t.message}")
        }
    }
}
