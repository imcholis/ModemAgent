package com.modemagent.core

import com.modemagent.sys.BandBackendKind
import com.modemagent.sys.BandManager
import com.modemagent.sys.Shell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoctorChecksTest {
    @Test
    fun airplaneCheckSanitizesSuLaunchFailure() {
        val result = Shell.Result(
            rc = -1,
            out = "start failed: IOException: Cannot run program \"su\": CreateProcess error=2"
        )
        val c = Doctor.airplaneCheck(result, Config.DEFAULTS.copy(airplaneMode = "v1"))
        assertFalse(c.pass)
        assertEquals("Perlu akses root", c.detail)
    }

    @Test
    fun airplaneCheckReportsModeWhenShellSucceeds() {
        val c = Doctor.airplaneCheck(Shell.Result(0, "0"), Config.DEFAULTS.copy(airplaneMode = "v2"))
        assertTrue(c.pass)
        assertEquals("airplane_mode_on=0 mode=v2", c.detail)
    }

    @Test
    fun bandLockCheckNamesMissingBackend() {
        val snap = BandManager.BandSnapshot(
            lockBands = listOf(3, 8, 40),
            lockState = "applied",
            lockError = "",
            servingBand = "3"
        )
        val c = Doctor.bandLockCheck(
            Config.DEFAULTS.copy(bandLockEnabled = true),
            BandBackendKind.NONE,
            snap
        )
        assertFalse(c.pass)
        assertTrue(c.detail.contains("backend=Tidak tersedia"))
        assertTrue(c.detail.contains("state=applied"))
    }

    @Test
    fun bandLockCheckPassesWhenBackendAndStateMatch() {
        val snap = BandManager.BandSnapshot(
            lockBands = listOf(3),
            lockState = "applied",
            lockError = "",
            servingBand = "3"
        )
        val c = Doctor.bandLockCheck(
            Config.DEFAULTS.copy(bandLockEnabled = true),
            BandBackendKind.AT_WRITE,
            snap
        )
        assertTrue(c.pass)
        assertTrue(c.detail.contains("backend=AT write (MTK)"))
    }

    @Test
    fun writeSettingsCheckRequiresAnEffectiveWritePath() {
        val viaAppOps = Doctor.writeSettingsCheck(canWrite = true, writeSecure = false, appops = true)
        assertTrue(viaAppOps.pass)
        assertTrue(viaAppOps.detail.contains("appops=allow"))
        assertTrue(viaAppOps.detail.contains("writeSecure=false"))

        val none = Doctor.writeSettingsCheck(canWrite = true, writeSecure = false, appops = false)
        assertFalse(none.pass)

        val direct = Doctor.writeSettingsCheck(canWrite = true, writeSecure = true, appops = false)
        assertTrue(direct.pass)
    }
}
