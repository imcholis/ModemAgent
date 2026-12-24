package com.modemagent.core

import com.modemagent.BuildConfig
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Version info + update check.
 *
 * update.json format (served from the repo, e.g. raw.githubusercontent.com/<user>/<repo>/main/update.json):
 *   { "versionCode": 3, "versionName": "1.0.2", "apkUrl": "https://...apk", "notes": "..." }
 */
object Updater {
    data class UpdateInfo(val versionCode: Int, val versionName: String, val apkUrl: String, val notes: String)

    fun currentVersionName(): String = BuildConfig.VERSION_NAME
    fun currentVersionCode(): Int = BuildConfig.VERSION_CODE

    fun parse(json: JSONObject): UpdateInfo? {
        val code = json.optInt("versionCode", 0)
        if (code <= 0) return null
        val name = json.optString("versionName", "").ifBlank { code.toString() }
        val apkUrl = json.optString("apkUrl", "").trim()
        if (apkUrl.isNotEmpty() && !ApkInstall.isHttpUrl(apkUrl)) return null
        val notes = json.optString("notes", "").trim()
        return UpdateInfo(code, name, apkUrl, notes)
    }

    /** Baca stream dengan batas ukuran agar respons update.json tidak menghabiskan memori. */
    internal fun readBounded(input: InputStream, maxBytes: Int = 256 * 1024): String? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toString("UTF-8")
    }

    fun isNewer(current: Int, remote: Int): Boolean = remote > current

    /** Fetch update.json (small JSON). Returns null on any network/format error. Call off the main thread. */
    fun fetch(url: String, timeoutMs: Int = 8_000): UpdateInfo? {
        if (!ApkInstall.isHttpUrl(url)) return null
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Accept", "application/json")
            try {
                if (conn.responseCode !in 200..299) return null
                val text = conn.inputStream.use { readBounded(it) } ?: return null
                parse(JSONObject(text))
            } finally {
                conn.disconnect()
            }
        } catch (_: Throwable) {
            null
        }
    }
}
