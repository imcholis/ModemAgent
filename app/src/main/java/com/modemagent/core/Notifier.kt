package com.modemagent.core

/**
 * Telegram event notifier (outage, recovered, refresh failed, reboot, IP change).
 * Reuses the same bot token/chat id as the SMS forwarder; rate-limited per event key
 * so a retry loop cannot spam the chat. Enabled by Config.telegramNotifyEnabled.
 */
object Notifier {
    const val DEFAULT_MIN_INTERVAL_MS = 20_000L

    private val lastSent = HashMap<String, Long>()

    fun enabled(): Boolean {
        val c = ConfigStore.get()
        return c.telegramNotifyEnabled && Telegram.isConfigured(c.telegramBotToken, c.telegramChatId)
    }

    /** Rate-limit gate: records [nowMs] for [key] and returns true if this call may send. */
    fun allow(key: String, nowMs: Long, minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS): Boolean {
        synchronized(lastSent) {
            val last = lastSent[key] ?: 0L
            if (last != 0L && nowMs - last < minIntervalMs) return false
            lastSent[key] = nowMs
            return true
        }
    }

    /**
     * Sends an event notification asynchronously (so a slow Telegram API never blocks the
     * agent loop); pass [sync] = true when the message must go out before e.g. a reboot.
     * Returns false only when disabled / rate-limited.
     */
    fun event(
        key: String,
        text: String,
        minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
        sync: Boolean = false,
        timeoutMs: Int = 10_000
    ): Boolean {
        if (!enabled()) return false
        if (!allow(key, System.currentTimeMillis(), minIntervalMs)) return false
        val c = ConfigStore.get()
        val msg = "Modem Agent\n$text"
        if (sync) {
            val ok = Telegram.send(c.telegramBotToken, c.telegramChatId, msg, timeoutMs)
            AgentLog.i("NOTIFY", "event=$key sent=$ok")
            return ok
        }
        Thread {
            val ok = Telegram.send(c.telegramBotToken, c.telegramChatId, msg)
            AgentLog.i("NOTIFY", "event=$key sent=$ok")
        }.start()
        return true
    }

    /** Sends a test message, bypassing the rate limit. */
    fun test(): Boolean = testResult().ok

    /** Sends a test message and returns the redacted error when it fails. */
    fun testResult(): Telegram.SendResult {
        val c = ConfigStore.get()
        if (!Telegram.isConfigured(c.telegramBotToken, c.telegramChatId)) {
            return Telegram.SendResult(false, "Token bot dan Chat ID belum diisi")
        }
        val result = Telegram.sendResult(c.telegramBotToken, c.telegramChatId, "Modem Agent\n✅ Tes notifikasi berhasil")
        AgentLog.i("NOTIFY", "test sent=${result.ok}")
        return result
    }

    fun formatDuration(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> "$s dtk"
            s < 3600 -> "${s / 60} mnt ${s % 60} dtk"
            else -> "${s / 3600} jam ${(s % 3600) / 60} mnt"
        }
    }

    /** Test helper. */
    fun resetForTest() {
        synchronized(lastSent) { lastSent.clear() }
    }
}
