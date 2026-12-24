package com.modemagent.core

import org.json.JSONArray
import org.json.JSONObject

/** Local APN snapshot used for backup/restore and SAF export/import. */
data class ApnBackupData(
    val savedAt: Long = 0L,
    val numeric: String = "",
    val preferredId: Long = -1L,
    val apns: List<Apn> = emptyList()
)

object ApnBackup {
    const val FILE_NAME = "apn_backup.json"
    const val PREV_FILE_NAME = "apn_backup_prev.json"
    const val SCHEMA_VERSION = 1
    const val MAX_BACKUP_BYTES = 256 * 1024
    const val MAX_APN_ENTRIES = 1000

    fun encode(data: ApnBackupData): String {
        val arr = JSONArray()
        for (a in data.apns) arr.put(a.toJson(includePassword = true))
        return JSONObject()
            .put("schema", SCHEMA_VERSION)
            .put("savedAt", data.savedAt)
            .put("numeric", data.numeric)
            .put("preferredId", data.preferredId)
            .put("apns", arr)
            .toString(2)
    }

    /** Returns null for malformed/unsupported/oversized files instead of throwing. */
    fun decode(text: String): ApnBackupData? {
        if (text.length > MAX_BACKUP_BYTES) return null
        return try {
            val o = JSONObject(text)
            val schema = o.optInt("schema", 1)
            if (schema > SCHEMA_VERSION) return null
            val arr = o.optJSONArray("apns") ?: return null
            val count = minOf(arr.length(), MAX_APN_ENTRIES)
            val list = ArrayList<Apn>()
            for (i in 0 until count) {
                val ao = arr.optJSONObject(i) ?: continue
                val apn = Apn.fromJson(ao)
                if (apn.name.isNotBlank() && apn.apn.isNotBlank()) list.add(apn)
            }
            ApnBackupData(
                savedAt = o.optLong("savedAt", 0L),
                numeric = o.optString("numeric", "").trim(),
                preferredId = o.optLong("preferredId", -1L),
                apns = list
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun preferredEntry(data: ApnBackupData): Apn? =
        data.apns.firstOrNull { data.preferredId > 0 && it.id == data.preferredId }
            ?: data.apns.firstOrNull { it.preferred }
}
