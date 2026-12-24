package com.modemagent.sys

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import com.modemagent.core.AgentLog

/**
 * USB tethering (RNDIS) state and recovery.
 *
 * AOSP 7.1.2 note (verified against ConnectivityService/Tethering sources):
 * `svc usb setFunctions rndis` alone only switches the USB function. The tethering
 * stack (192.168.42.129 on rndis0, dnsmasq, forwarding) is started only by
 * IConnectivityManager.setUsbTethering(true) -> Tethering.tetherMatchingInterfaces().
 * So the strategies below call that hidden API first, in-process (needs
 * WRITE_SECURE_SETTINGS granted via `pm grant`) and then as uid 0 through
 * `app_process` ([TetherCli]), before falling back to function-only switches.
 */
object Tethering {
    fun isOn(): Boolean {
        if (NetworkProbe.ifaceUp("rndis")) return true
        return Shell.run("ip addr show rndis0 2>/dev/null | grep -q 'inet '", 3_000L).rc == 0
    }

    fun ensure(context: Context, waitMs: Long): Boolean {
        if (isOn()) return true

        // 1) hidden ConnectivityManager.setUsbTethering(true) from our process.
        if (setUsbTetheringApi(context, true)) {
            AgentLog.event("tether.api", "setUsbTethering(true)", 0)
            if (awaitOn(waitMs)) return true
        }

        // 2) present the RNDIS function (keeping adb) then start the tethering stack.
        val fn = Shell.run("svc usb setFunctions rndis,adb", 5_000L)
        AgentLog.event("tether.func", "svc usb setFunctions rndis,adb", fn.rc)
        sleep(800L)
        if (setUsbTetheringApi(context, true)) {
            AgentLog.event("tether.api2", "setUsbTethering(true) after rndis,adb", 0)
            if (awaitOn(waitMs)) return true
        }

        // 3) same call as uid 0 via app_process (works without WRITE_SECURE_SETTINGS).
        if (rootSetUsbTethering(context, true)) {
            if (awaitOn(waitMs)) return true
        }

        // 4) function-only fallbacks — selalu sertakan adb agar kontrol via STB tidak hilang.
        for (s in listOf("svc usb setFunctions rndis,adb", "setprop sys.usb.config rndis,adb")) {
            val r = Shell.run(s, 5_000L)
            AgentLog.event("tether.fallback", s, r.rc)
            if (awaitOn(waitMs)) return true
        }
        return isOn()
    }

    /** Tears tethering down and brings it back up (used by the stalled-traffic recovery). */
    fun restart(context: Context, waitMs: Long): Boolean {
        val off = setUsbTetheringApi(context, false) || rootSetUsbTethering(context, false)
        AgentLog.i("TETHER", "restart: setUsbTethering(false) ok=$off")
        if (!off) Shell.run("svc usb setFunctions adb", 5_000L)
        sleep(1_200L)
        return ensure(context, waitMs)
    }

    private fun sleep(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (_: InterruptedException) {
        }
    }

    private fun awaitOn(waitMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + waitMs
        while (System.currentTimeMillis() < deadline) {
            if (isOn()) return true
            sleep(500L)
        }
        return isOn()
    }

    fun hasWriteSecurePermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private fun setUsbTetheringApi(context: Context, enable: Boolean): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val m = ConnectivityManager::class.java.getMethod("setUsbTethering", java.lang.Boolean.TYPE)
            val rc = m.invoke(cm, enable) as? Int
            val ok = rc == 0
            if (!ok) AgentLog.w("TETHER", "setUsbTethering($enable) rc=$rc")
            ok
        } catch (t: Throwable) {
            AgentLog.w("TETHER", "setUsbTethering tidak bisa: ${t.javaClass.simpleName}: ${t.message}")
            false
        }
    }

    private fun rootSetUsbTethering(context: Context, enable: Boolean): Boolean {
        val apk = context.applicationInfo.sourceDir
        val arg = if (enable) "enable" else "disable"
        val cmd = "CLASSPATH=${Shell.quote(apk)} app_process /system/bin com.modemagent.sys.TetherCli $arg"
        val r = Shell.run(cmd, 20_000L)
        AgentLog.event("tether.cli", "TetherCli $arg", r.rc)
        if (r.rc != 0) AgentLog.w("TETHER", "TetherCli: ${r.out.take(200)}")
        return r.rc == 0
    }
}
