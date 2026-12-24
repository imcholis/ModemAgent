package com.modemagent.sys

import android.content.Context
import android.provider.Settings
import com.modemagent.core.AgentLog

/**
 * Airplane-mode toggle. `v1` is the Android 7 (LineageOS 14.1) method used by
 * RakitanManager's modem-hp.sh; `v2` uses `cmd connectivity` (API 28+).
 */
object Airplane {
    fun isOn(): Boolean = try {
        Shell.run("settings get global airplane_mode_on", 3_000L).out.trim() == "1"
    } catch (_: Throwable) {
        false
    }

    /** Baca langsung Settings.Global (tanpa spawn su) untuk loop monitoring. */
    fun isOn(context: Context): Boolean = try {
        Settings.Global.getInt(context.contentResolver, "airplane_mode_on", 0) == 1
    } catch (_: Throwable) {
        isOn()
    }

    fun setV1(on: Boolean): Boolean {
        val v = if (on) 1 else 0
        val put = Shell.run("settings put global airplane_mode_on $v", 3_000L)
        Shell.run(
            "am broadcast -a android.intent.action.AIRPLANE_MODE --ez state ${if (on) "true" else "false"}",
            5_000L
        )
        val ok = put.rc == 0 && isOn() == on
        AgentLog.event("airplane.v1", "state=$on", if (ok) 0 else 1)
        return ok
    }

    fun setV2(on: Boolean): Boolean {
        val cmd = if (on) "enable" else "disable"
        val r = Shell.run("cmd connectivity airplane-mode $cmd", 5_000L)
        AgentLog.event("airplane.v2", "state=$on", r.rc)
        return r.rc == 0
    }

    fun set(on: Boolean, mode: String): Boolean = if (mode == "v2") setV2(on) else setV1(on)
}
