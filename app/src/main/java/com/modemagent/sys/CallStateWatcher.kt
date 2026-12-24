package com.modemagent.sys

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.telephony.TelephonyManager
import com.modemagent.core.AgentLog

/** Watches PHONE_STATE and rejects ringing calls when rejectCalls is enabled. */
class CallStateWatcher(private val context: Context) {
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            val state = intent?.getStringExtra(TelephonyManager.EXTRA_STATE)
            if (state == TelephonyManager.EXTRA_STATE_RINGING) {
                val number = intent?.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                AgentLog.i("CALL", "ringing from ${number ?: "unknown"}")
                CallBlocker.endCall(context)
            }
        }
    }

    fun start() {
        if (registered) return
        try {
            context.registerReceiver(receiver, IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED))
            registered = true
        } catch (t: Throwable) {
            AgentLog.w("CALL", "registerReceiver gagal (permission?): ${t.message}")
        }
    }

    fun stop() {
        if (!registered) return
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Throwable) {
        }
        registered = false
    }
}
