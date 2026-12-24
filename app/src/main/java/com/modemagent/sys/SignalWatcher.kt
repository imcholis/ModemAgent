package com.modemagent.sys

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.telephony.PhoneStateListener
import android.telephony.SignalStrength
import android.telephony.TelephonyManager
import com.modemagent.core.AgentLog

/**
 * Signal strength (level 0..4, best-effort dBm, LTE RSRP/RSRQ and band) from the
 * telephony stack.
 * API < 28: PhoneStateListener.onSignalStrengthsChanged (as on LineageOS 14.1 / API 25)
 * plus hidden SignalStrength.getLteRsrp()/getLteRsrq() via reflection.
 * API >= 28: TelephonyManager.signalStrength polled from [refresh].
 * Safe when READ_PHONE_STATE is missing (values stay -1 / Int.MIN_VALUE / "").
 */
class SignalWatcher(private val context: Context) {
    @Volatile var level: Int = -1
        private set
    @Volatile var dbm: Int = Int.MIN_VALUE
        private set
    @Volatile var rsrp: Int = Int.MIN_VALUE
        private set
    @Volatile var rsrq: Int = Int.MIN_VALUE
        private set
    @Volatile var band: String = ""
        private set
    @Volatile var earfcn: Int = Int.MIN_VALUE
        private set

    private var listening = false
    private var lastBandAt = 0L
    private val listener: PhoneStateListener = object : PhoneStateListener() {
        override fun onSignalStrengthsChanged(signalStrength: SignalStrength?) {
            if (signalStrength != null) update(signalStrength)
        }
    }

    fun start() {
        if (Build.VERSION.SDK_INT < 28) {
            try {
                val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                @Suppress("DEPRECATION")
                tm.listen(listener, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS)
                listening = true
            } catch (t: Throwable) {
                AgentLog.w("RADIO", "listen signal gagal: ${t.message}")
            }
        }
    }

    fun stop() {
        if (!listening) return
        listening = false
        try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            @Suppress("DEPRECATION")
            tm.listen(listener, PhoneStateListener.LISTEN_NONE)
        } catch (_: Throwable) {
        }
    }

    /** Refresh signal on API >= 28 and band (throttled; force = bypass throttle for verify). */
    fun refresh(forceBand: Boolean = false) {
        val tm = try {
            context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        } catch (_: Throwable) {
            null
        } ?: return
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                val ss = tm.signalStrength
                if (ss != null) update(ss)
            } catch (_: Throwable) {
            }
        }
        val now = SystemClock.elapsedRealtime()
        if (forceBand || band.isEmpty() || now - lastBandAt >= 60_000L) {
            lastBandAt = now
            try {
                val cell = readServingCell(tm)
                band = cell.first
                earfcn = cell.second
            } catch (_: Throwable) {
            }
        }
    }

    private fun update(ss: SignalStrength) {
        try {
            level = ss.level.coerceIn(0, 4)
            rsrp = rsrpOf(ss)
            rsrq = rsrqOf(ss)
            dbm = dbmOf(ss)
        } catch (_: Throwable) {
        }
    }

    companion object {
        private fun invokeInt(ss: SignalStrength, method: String): Int = try {
            val m = SignalStrength::class.java.getMethod(method)
            (m.invoke(ss) as? Int) ?: Int.MIN_VALUE
        } catch (_: Throwable) {
            Int.MIN_VALUE
        }

        fun validRsrp(v: Int): Boolean = v in -140..-40
        fun validRsrq(v: Int): Boolean = v in -20..-3

        /** LTE RSRP in dBm, or Int.MIN_VALUE when unavailable. */
        fun rsrpOf(ss: SignalStrength): Int {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    for (c in ss.cellSignalStrengths) {
                        if (c is android.telephony.CellSignalStrengthLte) {
                            val r = c.rsrp
                            if (r != android.telephony.CellInfo.UNAVAILABLE && validRsrp(r)) return r
                        }
                    }
                }
            } catch (_: Throwable) {
            }
            val hidden = invokeInt(ss, "getLteRsrp")
            if (validRsrp(hidden)) return hidden
            return Int.MIN_VALUE
        }

        /** LTE RSRQ in dB, or Int.MIN_VALUE when unavailable. */
        fun rsrqOf(ss: SignalStrength): Int {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    for (c in ss.cellSignalStrengths) {
                        if (c is android.telephony.CellSignalStrengthLte) {
                            val r = c.rsrq
                            if (r != android.telephony.CellInfo.UNAVAILABLE && validRsrq(r)) return r
                        }
                    }
                }
            } catch (_: Throwable) {
            }
            val hidden = invokeInt(ss, "getLteRsrq")
            if (validRsrq(hidden)) return hidden
            return Int.MIN_VALUE
        }

        /** Best-effort dBm from SignalStrength (LTE RSRP, else GSM/CDMA). */
        fun dbmOf(ss: SignalStrength): Int {
            val rsrp = rsrpOf(ss)
            if (validRsrp(rsrp)) return rsrp
            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    for (c in ss.cellSignalStrengths) {
                        val d = c.dbm
                        if (d != android.telephony.CellInfo.UNAVAILABLE && d in -120..-30) return d
                    }
                } catch (_: Throwable) {
                }
            }
            val gsm = try {
                ss.gsmSignalStrength
            } catch (_: Throwable) {
                99
            }
            if (gsm in 0..31) return -113 + 2 * gsm
            val cdma = try {
                ss.cdmaDbm
            } catch (_: Throwable) {
                Int.MIN_VALUE
            }
            if (cdma in -120..-30) return cdma
            return Int.MIN_VALUE
        }

        /** Best-effort LTE band label + EARFCN, preferring the registered serving cell. */
        @SuppressLint("MissingPermission")
        fun readServingCell(tm: TelephonyManager): Pair<String, Int> {
            return try {
                val cells = tm.allCellInfo ?: return Pair("", Int.MIN_VALUE)
                val lteCells = cells.filterIsInstance<android.telephony.CellInfoLte>()
                val ordered = lteCells.filter { it.isRegistered } + lteCells.filterNot { it.isRegistered }
                for (ci in ordered) {
                    val earfcn = try {
                        ci.cellIdentity.earfcn
                    } catch (_: Throwable) {
                        Int.MAX_VALUE
                    }
                    if (earfcn > 0) {
                        return Pair(RadioInfo.lteBandLabel(earfcn) ?: "", earfcn)
                    }
                }
                Pair("", Int.MIN_VALUE)
            } catch (_: Throwable) {
                Pair("", Int.MIN_VALUE)
            }
        }

        /** Best-effort LTE band label (e.g. "B3") from serving-cell EARFCN (API 24+). */
        @SuppressLint("MissingPermission")
        fun bandOf(tm: TelephonyManager): String = readServingCell(tm).first
    }
}
