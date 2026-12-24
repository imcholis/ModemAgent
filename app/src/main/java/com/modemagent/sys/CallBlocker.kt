package com.modemagent.sys

import android.content.Context
import android.telephony.TelephonyManager
import com.modemagent.core.AgentLog

/**
 * Rejects incoming calls so a wrong number cannot pull the modem from LTE to 3G
 * (CSFB) and stall the connection. Uses the hidden ITelephony.endCall() via
 * reflection, which works on Android 7.1 (API 25).
 */
object CallBlocker {
    @Volatile private var failedLogged = false

    fun endCall(context: Context): Boolean {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            val getItel = tm.javaClass.getDeclaredMethod("getITelephony")
            getItel.isAccessible = true
            val itel = getItel.invoke(tm)
            val endCall = itel.javaClass.getDeclaredMethod("endCall")
            endCall.isAccessible = true
            endCall.invoke(itel)
            AgentLog.i("CALL", "incoming call rejected")
            true
        } catch (t: Throwable) {
            if (!failedLogged) {
                failedLogged = true
                AgentLog.w("CALL", "endCall gagal: ${t.javaClass.simpleName}: ${t.message}")
            }
            false
        }
    }
}
