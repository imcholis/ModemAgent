package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Test

class RadioInfoLanIpTest {
    @Test
    fun prefersRndisThenWlanThenFallback() {
        assertEquals(
            "192.168.42.150",
            RadioInfo.pickLanIp(
                listOf(
                    "rmnet4" to "10.1.1.1",
                    "rndis0" to "192.168.42.150",
                    "wlan0" to "192.168.1.50"
                )
            )
        )
        assertEquals(
            "192.168.1.50",
            RadioInfo.pickLanIp(listOf("rmnet4" to "10.1.1.1", "wlan0" to "192.168.1.50"))
        )
        assertEquals("192.168.42.129", RadioInfo.pickLanIp(emptyList()))
    }
}
