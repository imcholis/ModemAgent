package com.modemagent.sys

import com.modemagent.core.AgentLog
import com.modemagent.core.ConfigStore
import com.modemagent.core.Telegram
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Forwards incoming SMS (OTP/quota) to a Telegram chat via the Bot API. */
object SmsForwarder {
    fun forward(sender: String, body: String): Boolean {
        val cfg = ConfigStore.get()
        if (!cfg.smsForwardEnabled || !Telegram.isConfigured(cfg.telegramBotToken, cfg.telegramChatId)) {
            return false
        }
        val time = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        val text = "Modem Agent\n📨 SMS DITERUSKAN!\n\n👤 Dari: $sender\n🗓️ Waktu: $time\n\n🗨️ Pesan:\n$body"
        val ok = Telegram.send(cfg.telegramBotToken, cfg.telegramChatId, text)
        if (ok) AgentLog.i("SMS", "forwarded to telegram") else AgentLog.w("SMS", "forward failed")
        return ok
    }
}
