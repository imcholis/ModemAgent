package com.modemagent.sys

/**
 * Edge detector for Telegram power events (battery low while unplugged, charger unplugged).
 * Pure Kotlin so the transitions are unit-tested.
 */
class BatteryAlerts {
    enum class Event { LOW, CHARGER_UNPLUGGED }

    private var wasLow = false
    private var prevPlugged: Boolean? = null

    /**
     * @param level 0..100 (outside → ignored)
     * @param plugged true when external power is connected (BATTERY_PLUGGED_* != 0)
     * @param lowPct LOW alert threshold
     * @param enabled false suppresses LOW events; plug/unplug is still tracked
     */
    fun onSample(level: Int, plugged: Boolean?, lowPct: Int, enabled: Boolean): List<Event> {
        if (level !in 0..100 || plugged == null) return emptyList()
        val out = ArrayList<Event>(1)
        if (enabled && !plugged && level <= lowPct && !wasLow) {
            wasLow = true
            out.add(Event.LOW)
        }
        if (level > lowPct + 5 || plugged) wasLow = false
        if (prevPlugged == true && !plugged) out.add(Event.CHARGER_UNPLUGGED)
        prevPlugged = plugged
        return out
    }
}
