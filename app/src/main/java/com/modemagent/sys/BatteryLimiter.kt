package com.modemagent.sys

import com.modemagent.core.AgentLog

/**
 * Battery charge limiter (replaces the ACC module and the MacroDroid
 * Auto_Cut_Charger macros). Detects the right sysfs node on the device, uses
 * hysteresis (stop at high, resume at low) and verifies the write by readback.
 */
object BatteryLimiter {
    data class Node(val path: String, val stopValue: Int, val resumeValue: Int)

    val NODES = listOf(
        Node("/sys/class/power_supply/battery/batt_slate_mode", 1, 0),
        Node("/sys/class/power_supply/battery/charging_enabled", 0, 1),
        Node("/sys/class/power_supply/battery/battery_charging_enabled", 0, 1),
        Node("/sys/class/power_supply/battery/input_suspend", 1, 0)
    )

    enum class Decision { STOP, RESUME, HOLD }

    /** Pure hysteresis: stop at >= high, resume at <= low, otherwise hold state. */
    fun decide(level: Int, high: Int, low: Int, currentlyPaused: Boolean): Decision {
        if (level < 0) return Decision.HOLD
        return when {
            !currentlyPaused && level >= high -> Decision.STOP
            currentlyPaused && level <= low -> Decision.RESUME
            else -> Decision.HOLD
        }
    }

    @Volatile private var active: Node? = null
    @Volatile private var detected = false

    fun node(): Node? {
        if (detected) return active
        detected = true
        for (n in NODES) {
            if (Shell.exists(n.path)) {
                active = n
                AgentLog.i("BATT", "charging node=${n.path}")
                break
            }
        }
        if (active == null) AgentLog.w("BATT", "tidak ada node charging yang cocok")
        return active
    }

    fun readValue(n: Node): Int? = Shell.readFile(n.path)?.trim()?.toIntOrNull()

    fun apply(level: Int, high: Int, low: Int, currentlyPaused: Boolean): Boolean? {
        val n = node() ?: return null
        return when (decide(level, high, low, currentlyPaused)) {
            Decision.STOP -> if (Shell.writeFile(n.path, n.stopValue.toString())) {
                AgentLog.i("BATT", "charging STOP at $level% (wrote ${n.stopValue} to ${n.path})")
                true
            } else {
                AgentLog.w("BATT", "gagal STOP charging (write/readback ${n.path})")
                currentlyPaused
            }
            Decision.RESUME -> if (Shell.writeFile(n.path, n.resumeValue.toString())) {
                AgentLog.i("BATT", "charging RESUME at $level% (wrote ${n.resumeValue} to ${n.path})")
                false
            } else {
                AgentLog.w("BATT", "gagal RESUME charging (write/readback ${n.path})")
                currentlyPaused
            }
            Decision.HOLD -> currentlyPaused
        }
    }

    fun resetDetection() {
        detected = false
        active = null
    }
}
