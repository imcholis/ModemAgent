package com.modemagent.sys

import com.modemagent.core.AgentLog

/**
 * ADB health watchdog.
 *
 * AOSP 7.1.2 (UsbDeviceManager) rules that make ADB "sering diskonek" sticky:
 *  - at boot `mAdbEnabled` is derived from `persist.sys.usb.config` containing "adb"
 *    (and ADB_ENABLED is then forced to match);
 *  - at runtime `Settings.Global.ADB_ENABLED` (AdbSettingsObserver) toggles `mAdbEnabled`;
 *  - `applyAdbFunction()` adds/removes "adb" in the active USB function list from `mAdbEnabled`,
 *    so when ADB is disabled, even `svc usb setFunctions rndis,adb` or `setUsbTethering(true)`
 *    silently strips "adb".
 *
 * [ensure] repairs all three: persist prop, adb_enabled setting and the active function list
 * (keeping `rndis,adb` when tethering is on).
 */
object AdbHealth {
    data class State(
        val enabled: Boolean,
        val adbdRunning: Boolean,
        val functions: String,
        val adbInFunctions: Boolean,
        val persist: String
    )

    fun state(): State {
        val r = Shell.run(
            "echo adb_enabled=\$(settings get global adb_enabled); " +
                "echo adbd=\$(getprop init.svc.adbd); " +
                "echo usb_state=\$(getprop sys.usb.state); " +
                "echo usb_config=\$(getprop sys.usb.config); " +
                "echo usb_persist=\$(getprop persist.sys.usb.config)",
            4_000L
        )
        val kv = HashMap<String, String>()
        for (line in r.out.lineSequence()) {
            val i = line.indexOf('=')
            if (i > 0) kv[line.substring(0, i).trim()] = line.substring(i + 1).trim()
        }
        val funcs = (kv["usb_state"] ?: "").ifEmpty { kv["usb_config"] ?: "" }
        val persist = kv["usb_persist"] ?: ""
        return State(
            enabled = kv["adb_enabled"] == "1",
            adbdRunning = kv["adbd"] == "running",
            functions = funcs,
            adbInFunctions = hasAdb(funcs),
            persist = persist
        )
    }

    private fun hasAdb(csv: String): Boolean = csv.split(",").any { it.trim() == "adb" }

    /** Restores ADB when it got switched off. Returns true when adb_enabled=1 and adbd is running. */
    fun ensure(): Boolean {
        val s = state()
        var changed = false

        if (!s.enabled) {
            val r = Shell.run("settings put global adb_enabled 1", 3_000L)
            AgentLog.event("adb.restore", "adb_enabled=1", r.rc)
            changed = true
        }
        if (!hasAdb(s.persist)) {
            val newVal = s.persist.trim().let { if (it.isEmpty() || it == "none") "adb" else "$it,adb" }
            val r = Shell.run("setprop persist.sys.usb.config ${Shell.quote(newVal)}", 3_000L)
            AgentLog.event("adb.restore", "persist.sys.usb.config=$newVal", r.rc)
            changed = true
        }
        if (changed) sleep(600L)

        val s2 = state()
        if (!s2.adbInFunctions) {
            val target = if (Tethering.isOn()) {
                "rndis,adb"
            } else {
                val cur = s2.functions.split(",").map { it.trim() }.filter { it.isNotEmpty() && it != "adb" }
                if (cur.isEmpty()) "adb" else (cur + "adb").joinToString(",")
            }
            val r = Shell.run("svc usb setFunctions ${Shell.quote(target)}", 5_000L)
            AgentLog.event("adb.restore", "svc usb setFunctions $target", r.rc)
            sleep(600L)
        }

        val s3 = state()
        if (changed || !s3.adbInFunctions || !s3.adbdRunning) {
            AgentLog.i("ADB", "state: enabled=${s3.enabled} adbd=${s3.adbdRunning} funcs=${s3.functions} persist=${s3.persist}")
        }
        return s3.enabled && s3.adbdRunning
    }

    private fun sleep(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (_: InterruptedException) {
        }
    }

    // ---------------------------------------------------- ADB over TCP (scrcpy remote)

    /** True if adbd is listening on [port] (checks /proc/net/tcp{,6} for state LISTEN/0A). */
    fun tcpPortListening(port: Int): Boolean {
        if (port <= 0) return false
        val hex = String.format("%04X", port)
        val r = Shell.run(
            "cat /proc/net/tcp /proc/net/tcp6 2>/dev/null | grep -i ':${hex} ' | grep -q ' 0A '",
            3_000L
        )
        return r.rc == 0
    }

    /**
     * Makes adbd listen on TCP [port] (Android 7: `service.adb.tcp.port` + restart adbd).
     * Restarting adbd only drops the adb session briefly; the agent loop is independent of adb.
     */
    fun ensureTcpAdb(port: Int): Boolean {
        if (port <= 0) return true
        val cur = Shell.prop("service.adb.tcp.port")
        if (cur == port.toString() && tcpPortListening(port)) return true
        Shell.run("setprop service.adb.tcp.port $port", 3_000L)
        Shell.run("stop adbd; start adbd", 8_000L)
        sleep(1_200L)
        val ok = tcpPortListening(port)
        AgentLog.i("ADB", "tcp adb port $port -> listening=$ok")
        return ok
    }

    /**
     * Stops ADB over TCP and verifies the listener is gone: `service.adb.tcp.port=-1`,
     * restart adbd, lalu cek /proc/net/tcp. Dipakai saat config `adbTcpPort` diubah ke 0
     * (sebelumnya hanya berhenti memantau sehingga listener lama tetap terbuka).
     */
    fun disableTcp(
        prop: (String) -> String = { Shell.prop(it) },
        runShell: (String, Long) -> Shell.Result = { cmd, timeout -> Shell.run(cmd, timeout) },
        listening: (Int) -> Boolean = { tcpPortListening(it) },
        sleepMs: (Long) -> Unit = { sleep(it) }
    ): Boolean {
        val cur = prop("service.adb.tcp.port").trim()
        val curPort = cur.toIntOrNull() ?: 0
        val stillListening = curPort > 0 && listening(curPort)
        val propertySet = cur.isNotEmpty() && cur != "-1" && cur != "0"
        if (propertySet || stillListening) {
            runShell("setprop service.adb.tcp.port -1", 3_000L)
            runShell("stop adbd; start adbd", 8_000L)
            sleepMs(1_200L)
            AgentLog.i("ADB", "tcp adb dinonaktifkan (sebelumnya port ${cur.ifEmpty { "?" }})")
        }
        return curPort <= 0 || !listening(curPort)
    }

    private val PUBKEY_REGEX = Regex("^(ssh-(rsa|dss|ed25519)|ecdsa-sha2-nistp(256|384|521))\\s+[A-Za-z0-9+/=]{32,}\\s*[^\\r\\n]{0,120}$")

    fun isValidPubkey(line: String): Boolean {
        if (line.length < 40 || line.length > 2048) return false
        return PUBKEY_REGEX.matches(line.trim())
    }

    /**
     * Authorizes an adb public key on the phone without the on-screen dialog: appends the key
     * to /data/misc/adb/adb_keys (0600 root:root, SELinux label adb_keys_file). adbd re-reads
     * that file on every connection attempt, so no restart is needed.
     */
    fun installKey(keyLine: String): Boolean {
        val key = keyLine.trim()
        if (!isValidPubkey(key)) return false
        val q = Shell.quote(key)
        val cmd = "mkdir -p /data/misc/adb; " +
            "touch /data/misc/adb/adb_keys; " +
            "grep -qF $q /data/misc/adb/adb_keys || echo $q >> /data/misc/adb/adb_keys; " +
            "chown root:root /data/misc/adb/adb_keys 2>/dev/null; chmod 600 /data/misc/adb/adb_keys; " +
            "(restorecon /data/misc/adb/adb_keys 2>/dev/null || chcon u:object_r:adb_keys_file:s0 /data/misc/adb/adb_keys 2>/dev/null); " +
            "grep -cF $q /data/misc/adb/adb_keys"
        val r = Shell.run(cmd, 5_000L)
        val count = r.out.lineSequence().lastOrNull()?.trim()?.toIntOrNull() ?: 0
        val ok = r.rc == 0 && count > 0
        AgentLog.event("adb.key", "install key ${key.take(24)}…", if (ok) 0 else 1)
        return ok
    }
}
