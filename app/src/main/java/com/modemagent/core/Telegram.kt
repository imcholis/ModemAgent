package com.modemagent.core

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Minimal Telegram Bot API sender shared by the SMS forwarder and the event notifier.
 * Never throws; returns false on any failure (logged by callers).
 */
object Telegram {
    fun isConfigured(botToken: String, chatId: String): Boolean =
        botToken.isNotBlank() && chatId.isNotBlank()

    fun buildFormPayload(chatId: String, text: String): String =
        "chat_id=" + URLEncoder.encode(chatId, "UTF-8") + "&text=" + URLEncoder.encode(text, "UTF-8")

    /** Hindari token bot tercecer di pesan error yang masuk log. */
    internal fun redactToken(text: String, token: String): String =
        if (token.isBlank()) text else text.replace(token, "***")

    data class SendResult(val ok: Boolean, val error: String = "")

    fun send(botToken: String, chatId: String, text: String, timeoutMs: Int = 10_000): Boolean =
        sendResult(botToken, chatId, text, timeoutMs).ok

    /** Seperti [send], tetapi mengembalikan error teredaksi agar bisa dilaporkan ke API. */
    fun sendResult(botToken: String, chatId: String, text: String, timeoutMs: Int = 10_000): SendResult {
        if (!isConfigured(botToken, chatId)) {
            return SendResult(false, "Token bot dan Chat ID belum diisi")
        }
        val url = URL("https://api.telegram.org/bot$botToken/sendMessage")
        val payload = buildFormPayload(chatId, text)
        var lastErr = ""
        repeat(2) { attempt ->
            try {
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = timeoutMs
                conn.readTimeout = timeoutMs
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val resp = try {
                    (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                } catch (_: Throwable) {
                    ""
                }
                conn.disconnect()
                if (code in 200..299) return SendResult(true)
                lastErr = "http $code ${redactToken(resp, botToken).take(120)}"
            } catch (t: Throwable) {
                lastErr = redactToken("${t.javaClass.simpleName}: ${t.message}", botToken)
            }
            if (attempt == 0) {
                try {
                    Thread.sleep(1_000L)
                } catch (_: InterruptedException) {
                }
            }
        }
        AgentLog.w("TG", "send failed: $lastErr")
        return SendResult(false, lastErr.ifBlank { "gagal mengirim" })
    }
}
