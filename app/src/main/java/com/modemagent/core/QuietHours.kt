package com.modemagent.core

import java.util.Calendar

/**
 * Quiet hours: during the window [startHour, endHour) automatic refresh/reboot is suppressed
 * (probing, stats and logs keep running). Supports windows that cross midnight (e.g. 22 -> 6).
 */
object QuietHours {
    fun isQuiet(hour: Int, enabled: Boolean, startHour: Int, endHour: Int): Boolean {
        if (!enabled) return false
        val h = hour.coerceIn(0, 23)
        val s = startHour.coerceIn(0, 23)
        val e = endHour.coerceIn(0, 24)
        if (s == e) return false
        return if (s < e) h in s until e else (h >= s || h < e)
    }

    fun currentHour(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
}
