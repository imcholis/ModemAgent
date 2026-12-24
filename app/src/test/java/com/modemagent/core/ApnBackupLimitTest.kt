package com.modemagent.core

import org.json.JSONObject
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApnBackupLimitTest {
    @Test
    fun oversizedBackupIsRejected() {
        val big = "x".repeat(ApnBackup.MAX_BACKUP_BYTES + 1)
        assertNull(ApnBackup.decode(big))
    }

    @Test
    fun entriesAreCapped() {
        val arr = StringBuilder("[")
        for (i in 0 until ApnBackup.MAX_APN_ENTRIES + 25) {
            if (i > 0) arr.append(',')
            arr.append("{\"name\":\"APN$i\",\"apn\":\"apn$i\"}")
        }
        arr.append("]")
        val json = JSONObject().put("schema", 1).put("apns", org.json.JSONArray(arr.toString())).toString()
        val data = ApnBackup.decode(json)
        assertNotNull(data)
        assertTrue(data!!.apns.size <= ApnBackup.MAX_APN_ENTRIES)
    }
}
