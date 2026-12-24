package com.modemagent.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.modemagent.core.AgentLog
import com.modemagent.core.AgentService
import com.modemagent.core.Watchdog

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val a = intent?.action ?: return
        if (a != Intent.ACTION_BOOT_COMPLETED && a != "android.intent.action.QUICKBOOT_POWERON") return
        AgentLog.init(context)
        AgentLog.i("BOOT", "boot received action=$a")
        try {
            Watchdog.schedule(context)
        } catch (_: Throwable) {
        }
        AgentService.start(context)
    }
}
