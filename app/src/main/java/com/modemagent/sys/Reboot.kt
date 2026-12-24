package com.modemagent.sys

import com.modemagent.core.AgentLog
import com.modemagent.core.AgentState
import com.modemagent.core.Notifier
import com.modemagent.core.Stats

/** Last-resort escalation when refreshes stop recovering the connection. */
object Reboot {
    @Volatile private var lastRequestAt: Long = 0L

    fun reboot(reason: String): Boolean {
        val now = System.currentTimeMillis()
        if (lastRequestAt != 0L && now - lastRequestAt < 60_000L) return false
        lastRequestAt = now
        AgentLog.e("REBOOT", "rebooting: $reason")
        AgentState.rebootCount += 1
        AgentState.lastRebootAtEpochMs = now
        Stats.recordReboot(now)
        Notifier.event("reboot", "🔁 Reboot: $reason", sync = true, timeoutMs = 3_000)
        val r = Shell.run("svc power reboot || reboot", 15_000L)
        AgentLog.event("reboot", reason, r.rc)
        return r.rc == 0
    }
}
