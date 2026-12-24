package com.modemagent.receiver

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.modemagent.core.AgentLog
import com.modemagent.core.AgentService
import com.modemagent.core.AgentState
import java.io.File

/**
 * ADB/broadcast control surface:
 *
 *   adb shell am broadcast -a com.modemagent.REFRESH
 *   adb shell am broadcast -a com.modemagent.STATUS     -> /sdcard/ModemAgent/status.txt
 *   adb shell am broadcast -a com.modemagent.START
 *   adb shell am broadcast -a com.modemagent.STOP
 */
class ActionReceiver : BroadcastReceiver() {
    @SuppressLint("SdCardPath")
    override fun onReceive(context: Context, intent: Intent?) {
        val a = intent?.action ?: return
        AgentLog.init(context)
        when (a) {
            "com.modemagent.REFRESH" -> {
                AgentLog.i("ACTION", "broadcast REFRESH")
                AgentService.start(context, AgentService.ACTION_REFRESH)
            }
            "com.modemagent.STATUS" -> {
                // status.txt tetap di /sdcard/ModemAgent sesuai docs/install-adb.sh; fallback ke internal.
                val dir = try {
                    val ext = File("/sdcard/ModemAgent")
                    if (!ext.exists()) ext.mkdirs()
                    if (ext.isDirectory && ext.canWrite()) ext
                    else File(context.filesDir, "ModemAgent").also { it.mkdirs() }
                } catch (_: Throwable) {
                    File(context.filesDir, "ModemAgent").also { it.mkdirs() }
                }
                try {
                    val f = File(dir, "status.txt")
                    f.writeText(AgentState.text(), Charsets.UTF_8)
                    AgentLog.i("ACTION", "broadcast STATUS -> ${f.absolutePath}")
                } catch (t: Throwable) {
                    AgentLog.w("ACTION", "tulis status gagal: ${t.message}")
                }
            }
            "com.modemagent.START" -> {
                AgentLog.i("ACTION", "broadcast START")
                AgentService.start(context)
            }
            "com.modemagent.STOP" -> {
                AgentLog.i("ACTION", "broadcast STOP")
                AgentService.start(context, AgentService.ACTION_STOP)
            }
        }
    }
}
