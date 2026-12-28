package com.modemagent.core

/**
 * Turns technical agent log lines into short human-readable activity entries for the
 * Aktivitas tab when Mode Teknis is off. Raw lines stay available in Mode Teknis.
 */
object LogFormatter {
    private val connectRe = Regex("^Terhubung ke (.+?) · (\\d+) ms$")

    /** Friendly label for a log tag (no brackets). */
    fun tagLabel(tag: String): String = when (tag.uppercase()) {
        "AGENT" -> "Agent"
        "PROBE" -> "Koneksi"
        "REFRESH" -> "Pemulihan"
        "AIRPLANE" -> "Auto Mode Pesawat"
        "TETHER" -> "Sharing USB"
        "BAND" -> "Lock Band LTE"
        "APN" -> "APN"
        "NOTIFY" -> "Notifikasi"
        "DOCTOR" -> "Cek Kesehatan"
        "UPDATE" -> "Pembaruan"
        "API" -> "Akses API"
        "SMS" -> "SMS"
        "CFG" -> "Pengaturan"
        "STATS" -> "Statistik"
        "LOG" -> "Sistem"
        else -> tag
    }

    /**
     * Returns a human sentence for [message], or null when the entry is internal noise
     * (config dumps, logger init) that should be hidden outside Mode Teknis.
     */
    fun friendly(tag: String, message: String): String? {
        val msg = message.trim()
        val t = tag.uppercase()
        if (msg.isEmpty()) return null
        if (t == "CFG" && msg.startsWith("config updated")) return null
        if (t == "LOG" && msg.startsWith("logger initialised")) return null
        if (msg.startsWith("hosts=[") || msg.contains("interval=") && msg.contains("fails=")) return null
        if (msg.startsWith("config exported") || msg.startsWith("config imported")) return "Pengaturan disimpan ke file"
        if (msg.contains("config rusak")) return "Pengaturan rusak — memakai nilai bawaan"
        if (t == "PROBE") {
            connectRe.matchEntire(msg)?.let { m ->
                return "Internet terhubung · ${m.groupValues[2]} ms"
            }
        }
        var out = msg
            .replace("rndis0", "USB")
            .replace("rmnet0", "modem")
            .replace("tidak ada node charging yang cocok", "Kontrol pengisian baterai tidak ditemukan")
            .replace("Tidak ada node charging yang cocok", "Kontrol pengisian baterai tidak ditemukan")
            .replace(Regex("\\btimeout\\b", RegexOption.IGNORE_CASE), "waktu habis")
            .replace("Timeout", "Waktu habis")
        Regex("^APN utama: (.+?) \\([^)]*\\)$").matchEntire(out)?.let { m ->
            out = "APN utama: ${m.groupValues[1]}"
        }
        if (out.contains("=") && out.contains(" ") && (out.contains("rc=") || out.contains("host="))) {
            // Drop raw parameter tails such as "rc=1 host=..." that only matter for debugging.
            out = out.substringBefore(" rc=").substringBefore(" host=").trim()
        }
        return out
    }
}
