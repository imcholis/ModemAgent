package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioInfoTest {
    @Test
    fun mapsNetworkTypes() {
        // Literal TelephonyManager.NETWORK_TYPE_* values (not the stub constants, which are 0 in JVM tests).
        assertEquals("LTE", RadioInfo.netTypeName(13))
        assertEquals("LTE+", RadioInfo.netTypeName(19))
        assertEquals("3G", RadioInfo.netTypeName(3))
        assertEquals("H+", RadioInfo.netTypeName(15))
        assertEquals("EDGE", RadioInfo.netTypeName(2))
        assertEquals("2G", RadioInfo.netTypeName(1))
        assertEquals("?", RadioInfo.netTypeName(0))
        assertEquals("?", RadioInfo.netTypeName(9999))
    }

    @Test
    fun parsesIpv4SkippingLoopback() {
        assertEquals("192.168.42.129", RadioInfo.parseIpv4("    inet 192.168.42.129/24 brd 192.168.42.255 scope global rndis0"))
        assertNull(RadioInfo.parseIpv4("    inet 127.0.0.1/8 scope host lo"))
        assertNull(RadioInfo.parseIpv4("no address here"))
    }

    @Test
    fun parsesMobileIpFromIpAddrOutput() {
        val sample = """
            1: lo: <LOOPBACK,UP> mtu 65536
                inet 127.0.0.1/8 scope host lo
            10: rmnet_data0: <UP,LOWER_UP> mtu 1500
                inet 10.21.3.4/30 brd 10.21.3.7 scope global rmnet_data0
            11: rndis0: <UP> mtu 1500
                inet 192.168.42.129/24 scope global rndis0
        """.trimIndent()
        assertEquals("10.21.3.4", RadioInfo.parseMobileIp(sample))
        assertNull(RadioInfo.parseMobileIp("1: lo: <LOOPBACK>\n    inet 127.0.0.1/8"))
    }

    @Test
    fun formatsSignal() {
        assertEquals("●●●○ (-95 dBm)", RadioInfo.formatSignal(3, -95))
        assertEquals("●●●●", RadioInfo.formatSignal(4, Int.MIN_VALUE))
        assertEquals("—", RadioInfo.formatSignal(-1, Int.MIN_VALUE))
    }

    @Test
    fun formatsBytes() {
        assertEquals("512 B", RadioInfo.formatBytes(512))
        assertEquals("1.5 KB", RadioInfo.formatBytes(1536))
        assertEquals("5.0 MB", RadioInfo.formatBytes(5L * 1024 * 1024))
        assertEquals("—", RadioInfo.formatBytes(-1))
    }
}
