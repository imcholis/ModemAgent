package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Test

class BandLockMenuStatusTest {
    @Test
    fun unsupportedBackendWinsOverEnabledConfig() {
        assertEquals(
            "Tidak didukung",
            BandLock.menuStatus(
                enabled = true,
                bandsCsv = "3,8,40",
                lockState = "unsupported",
                backendLabel = "Tidak tersedia"
            )
        )
    }

    @Test
    fun appliedLockShowsActiveWithBands() {
        assertEquals(
            "Aktif · B3, B8, B40",
            BandLock.menuStatus(
                enabled = true,
                bandsCsv = "3,8,40",
                lockState = "applied",
                backendLabel = "AT write (MTK)"
            )
        )
    }

    @Test
    fun enabledWithoutRuntimeStateIsNotClaimedActive() {
        assertEquals(
            "Belum diterapkan",
            BandLock.menuStatus(
                enabled = true,
                bandsCsv = "3,8,40",
                lockState = "off",
                backendLabel = ""
            )
        )
    }

    @Test
    fun disabledConfigAlwaysShowsOff() {
        assertEquals(
            "Tidak aktif",
            BandLock.menuStatus(
                enabled = false,
                bandsCsv = "3,8,40",
                lockState = "applied",
                backendLabel = "AT write (MTK)"
            )
        )
    }
}
