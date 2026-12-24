package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApnBackupTest {
    private val sample = listOf(
        Apn(id = 1, name = "Telkomsel Internet", apn = "internet", numeric = "51010", mcc = "510", mnc = "10", preferred = true),
        Apn(id = 2, name = "Telkomsel MMS", apn = "mms", numeric = "51010", mcc = "510", mnc = "10", type = "mms")
    )

    @Test
    fun encodeDecodeRoundTrip() {
        val data = ApnBackupData(savedAt = 1234L, numeric = "51010", preferredId = 1L, apns = sample)
        val text = ApnBackup.encode(data)
        val parsed = ApnBackup.decode(text)
        assertNotNull(parsed)
        assertEquals(data, parsed)
        assertEquals("Telkomsel Internet", ApnBackup.preferredEntry(parsed!!)?.name)
    }

    @Test
    fun preferredEntryFallsBackToFlag() {
        val data = ApnBackupData(preferredId = -1L, apns = sample)
        assertEquals("Telkomsel Internet", ApnBackup.preferredEntry(data)?.name)
    }

    @Test
    fun rejectsMalformedOrUnsupportedBackup() {
        assertNull(ApnBackup.decode("not json"))
        assertNull(ApnBackup.decode("{}"))
        assertNull(ApnBackup.decode("{\"schema\":99,\"apns\":[]}"))
        val empty = ApnBackup.decode("{\"schema\":1,\"apns\":[{\"name\":\"\",\"apn\":\"x\"},{\"name\":\"A\",\"apn\":\"\"}]}")
        assertNotNull(empty)
        assertTrue(empty!!.apns.isEmpty())
    }
}
