package com.modemagent.sys

import com.modemagent.core.AgentLog

/**
 * Guard mode jaringan pilihan + pemilih SIM data via `settings` (root).
 * AOSP RILConstants: 0..22 valid; 9 = LTE/GSM/WCDMA (auto) default. Nilai pilihan
 * pengguna (termasuk 2G/3G) ditulis apa adanya ke Settings.Global yang dibaca
 * telephony stack; siklus radio/airplane atau reboot membuat sebagian ROM membacanya.
 */
object NetworkGuard {
    val LTE_MODES = setOf(7, 8, 9, 10, 11, 12, 18, 19, 20, 21, 22)
    val PREF_KEYS = listOf("preferred_network_mode", "preferred_network_mode1", "preferred_network_mode2")

    data class WriteResult(val ok: Boolean, val changes: List<String> = emptyList(), val error: String = "")

    fun isLteMode(mode: Int): Boolean = mode in LTE_MODES

    /** Target mode for the guard; invalid config values fall back to 9 (auto). */
    fun targetMode(preferredMode: Int): Int = if (preferredMode in 0..22) preferredMode else 9

    fun parseMode(raw: String): Int? = raw.trim().toIntOrNull()

    /** Current preferred-network modes keyed by settings key (absent keys omitted). */
    fun readPreferredModes(): Map<String, Int?> {
        val out = LinkedHashMap<String, Int?>()
        for (k in PREF_KEYS) {
            val r = Shell.run("settings get global $k", 10_000L)
            if (r.rc != 0) continue
            val v = r.out.trim()
            if (v == "null" || v.isEmpty()) continue
            out[k] = parseMode(v)
        }
        return out
    }

    fun readDataSim(): Int? {
        val r = Shell.run("settings get global multi_sim_data_call", 10_000L)
        if (r.rc != 0) return null
        return parseMode(r.out)
    }

    /**
     * Enforce the configured preferred mode and (optionally) data SIM slot.
     * Returns human-readable change lines (empty = nothing to do / already compliant).
     */
    fun enforce(lteGuardEnabled: Boolean, preferredMode: Int, dataSimIndex: Int): List<String> {
        val changes = ArrayList<String>()
        if (lteGuardEnabled) {
            val target = targetMode(preferredMode)
            val modes = readPreferredModes()
            if (modes.isEmpty()) {
                val r = Shell.run("settings put global preferred_network_mode $target", 10_000L)
                if (r.rc == 0) changes.add("preferred_network_mode diset ke $target")
                else AgentLog.w("NETGUARD", "gagal set preferred_network_mode=$target rc=${r.rc}")
            } else {
                for ((key, mode) in modes) {
                    if (mode == target) continue
                    val r = Shell.run("settings put global $key $target", 10_000L)
                    if (r.rc == 0) changes.add("$key: ${mode?.toString() ?: "?"} -> $target (kunci mode)")
                    else AgentLog.w("NETGUARD", "gagal set $key=$target rc=${r.rc}")
                }
            }
        }
        if (dataSimIndex in 0..1) {
            val cur = readDataSim()
            if (cur != dataSimIndex) {
                val r = Shell.run("settings put global multi_sim_data_call $dataSimIndex", 10_000L)
                if (r.rc == 0) {
                    changes.add("SIM data: ${cur?.toString() ?: "?"} -> $dataSimIndex (restart radio/reboot untuk terapkan)")
                } else {
                    AgentLog.w("NETGUARD", "gagal set multi_sim_data_call=$dataSimIndex rc=${r.rc}")
                }
            }
        }
        for (c in changes) AgentLog.i("NETGUARD", c)
        return changes
    }

    /**
     * Explicitly writes [mode] to all present preferred_network_mode* keys (or default key)
     * and verifies the readback. Failures are returned, never reported as success.
     */
    fun setMode(
        mode: Int,
        read: () -> Map<String, Int?> = { readPreferredModes() },
        run: (String) -> Shell.Result = { cmd -> Shell.run(cmd, 10_000L) }
    ): WriteResult {
        if (mode !in 0..22) return WriteResult(false, error = "Mode jaringan tidak valid (0..22)")
        val modes = read()
        val targets: List<Pair<String, Int?>> =
            if (modes.isEmpty()) listOf("preferred_network_mode" to null) else modes.map { it.key to it.value }
        val changes = ArrayList<String>()
        val failed = ArrayList<String>()
        for ((key, cur) in targets) {
            if (cur == mode) continue
            val r = run("settings put global $key $mode")
            if (r.rc == 0) {
                changes.add(if (modes.isEmpty()) "$key=$mode" else "$key: ${cur?.toString() ?: "?"} -> $mode")
            } else {
                failed.add("$key (rc=${r.rc})")
            }
        }
        if (failed.isNotEmpty()) {
            return WriteResult(false, changes, "Gagal menulis mode jaringan: ${failed.joinToString(", ")}")
        }
        val after = read()
        val mismatched = targets.map { it.first }.filter { after[it] != mode }
        if (mismatched.isNotEmpty()) {
            return WriteResult(false, changes, "Verifikasi mode jaringan gagal: ${mismatched.joinToString(", ")}")
        }
        for (c in changes) AgentLog.i("NETGUARD", c)
        return WriteResult(true, changes)
    }
}
