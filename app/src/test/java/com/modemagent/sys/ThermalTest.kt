package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThermalTest {
    @Test
    fun normalizeHandlesMilliTenthsAndCelsius() {
        assertEquals(45.0, Thermal.normalizeTempC("45000")!!, 0.001)
        assertEquals(45.0, Thermal.normalizeTempC("450")!!, 0.001)
        assertEquals(45.0, Thermal.normalizeTempC("45")!!, 0.001)
        assertEquals(42.0, Thermal.normalizeTempC(" 42000 ")!!, 0.001)
        assertEquals(99.9, Thermal.normalizeTempC("999")!!, 0.001)
        assertNull(Thermal.normalizeTempC("abc"))
        assertNull(Thermal.normalizeTempC(""))
        assertNull(Thermal.normalizeTempC("200000"))
        assertNull(Thermal.normalizeTempC("-99999"))
    }

    @Test
    fun parseAndPickHottestCpuZone() {
        val out = """
            /sys/class/thermal/thermal_zone0|cpu-thermal|45000
            /sys/class/thermal/thermal_zone1|battery|38000
            /sys/class/thermal/thermal_zone2|mtktscpu|52000
            /sys/class/thermal/thermal_zone3|bad|oops
        """.trimIndent()
        val zones = Thermal.parseZones(out)
        assertEquals(3, zones.size)
        assertEquals(52.0, Thermal.pickTempC(zones)!!, 0.001)
    }

    @Test
    fun fallbackIgnoresBatteryAndCharger() {
        val zones = listOf(
            Thermal.Zone("a", "battery", 41.0),
            Thermal.Zone("b", "charger", 60.0),
            Thermal.Zone("c", "xo-thermal", 47.0)
        )
        assertEquals(47.0, Thermal.pickTempC(zones)!!, 0.001)
    }

    @Test
    fun emptyZones() {
        assertNull(Thermal.pickTempC(emptyList()))
        assertNull(Thermal.parseZoneLine("bad-line"))
    }
}
