package com.modemagent.sys

/**
 * CPU/SoC temperature from sysfs thermal zones (`/sys/class/thermal/thermal_zone*`).
 * Works without root when sysfs is world-readable (usual on Android) and falls back
 * to the root shell. Parsing/selection are pure and unit-tested.
 */
object Thermal {
    data class Zone(val path: String, val type: String, val tempC: Double)

    private val CPU_HINTS = listOf("cpu", "tscpu", "soc", "cluster", "core", "ap_", "gpu", "mtkts")

    /** Normalize a thermal_zone temp value to °C (millidegree, tenths or plain °C). */
    fun normalizeTempC(raw: String): Double? {
        val v = raw.trim().toDoubleOrNull() ?: return null
        val c = when {
            v >= 1000.0 -> v / 1000.0
            v >= 200.0 -> v / 10.0
            else -> v
        }
        return if (c in -20.0..150.0) c else null
    }

    /** Parse one shell line: `/sys/class/thermal/thermal_zone0|cpu-thermal|45000`. */
    fun parseZoneLine(line: String): Zone? {
        val p = line.split('|')
        if (p.size < 3) return null
        val path = p[0].trim()
        val type = p[1].trim()
        val temp = normalizeTempC(p[2]) ?: return null
        if (path.isEmpty()) return null
        return Zone(path, type, temp)
    }

    fun parseZones(output: String): List<Zone> =
        output.lineSequence().mapNotNull { parseZoneLine(it) }.toList()

    /** Hottest CPU/SoC-like zone; falls back to any non-battery/charger/USB zone. */
    fun pickTempC(zones: List<Zone>): Double? {
        if (zones.isEmpty()) return null
        val cpu = zones.filter { z -> CPU_HINTS.any { z.type.lowercase().contains(it) } }
        val pool = cpu.ifEmpty {
            zones.filter { z ->
                val t = z.type.lowercase()
                "batt" !in t && "charger" !in t && "usb" !in t
            }
        }
        return pool.maxOfOrNull { it.tempC } ?: zones.maxOfOrNull { it.tempC }
    }

    fun readZones(): List<Zone> {
        val cmd = "for z in /sys/class/thermal/thermal_zone*; do " +
            "[ -r \"\$z/temp\" ] && echo \"\$z|\$(cat \$z/type 2>/dev/null)|\$(cat \$z/temp 2>/dev/null)\"; done"
        val r = Shell.run(cmd, 4_000L, root = false)
        if (r.rc == 0 && r.out.isNotBlank()) {
            val list = parseZones(r.out)
            if (list.isNotEmpty()) return list
        }
        val r2 = Shell.run(cmd, 4_000L, root = true)
        if (r2.rc == 0) return parseZones(r2.out)
        return emptyList()
    }

    fun readCpuTempC(): Double? = pickTempC(readZones())
}
