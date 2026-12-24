package com.modemagent.sys

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class ApnManagerBackupGuardTest {
    @Test
    fun backupFailureBlocksApnMutation() {
        val err = ApnManager.backupBlocked(false)
        assertTrue("gagal backup harus mengembalikan pesan error", err != null && err.contains("cadangan"))
        assertNull(ApnManager.backupBlocked(true))
    }
}
