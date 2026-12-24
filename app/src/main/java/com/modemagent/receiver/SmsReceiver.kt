package com.modemagent.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.modemagent.core.AgentLog
import com.modemagent.core.ConfigStore
import com.modemagent.sys.SmsForwarder

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val cfg = ConfigStore.get()
        if (!cfg.smsForwardEnabled) return
        val messages = try {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } catch (_: Throwable) {
            null
        } ?: return
        if (messages.isEmpty()) return

        var sender = ""
        val body = StringBuilder()
        for (m in messages) {
            if (sender.isEmpty()) sender = m.displayOriginatingAddress ?: m.originatingAddress ?: "unknown"
            body.append(m.displayMessageBody ?: m.messageBody ?: "")
        }
        val finalSender = sender
        val finalBody = body.toString()
        AgentLog.i("SMS", "received from $finalSender (${finalBody.length} chars)")
        val pending = goAsync()
        Thread {
            try {
                SmsForwarder.forward(finalSender, finalBody)
            } catch (t: Throwable) {
                AgentLog.w("SMS", "forward error: ${t.message}")
            } finally {
                pending.finish()
            }
        }.start()
    }
}
