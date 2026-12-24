package com.modemagent.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ApnErrorTextTest {
    @Test
    fun rawSuLaunchErrorIsSanitizedToRootMessage() {
        val raw = "ApnCli rc=-1: start failed: IOException: Cannot run program \"su\": error=2, No such file or directory"
        assertEquals("Perlu akses root", ApnActivity.friendlyErrorText(raw))
    }

    @Test
    fun providerRefusalKeepsReadableRootMessage() {
        assertEquals(
            "Perlu akses root untuk membaca APN",
            ApnActivity.friendlyErrorText("Butuh root untuk membaca APN (provider menolak)")
        )
    }

    @Test
    fun unrelatedErrorIsUnchanged() {
        assertEquals(
            "Tidak ada APN untuk numeric 51010",
            ApnActivity.friendlyErrorText("Tidak ada APN untuk numeric 51010")
        )
    }
}
