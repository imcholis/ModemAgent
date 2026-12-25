package com.modemagent.sys

import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.util.Base64
import com.modemagent.core.Apn
import org.json.JSONArray
import org.json.JSONObject
import java.lang.reflect.Method

/**
 * Root CLI executed through app_process (same pattern as [TetherCli]):
 *
 *   CLASSPATH=<base.apk> app_process /system/bin com.modemagent.sys.ApnCli list 51010
 *   ... ApnCli add <base64-json>
 *   ... ApnCli update <base64-json>
 *   ... ApnCli delete <id>
 *   ... ApnCli select <id>
 *   ... ApnCli preferred
 *
 * As uid 0 the TelephonyProvider permission checks pass and we can read/write the
 * `telephony` ContentProvider (`content://telephony/carriers*`). Every command prints
 * exactly one JSON line: `{"ok":true,...}` or `{"ok":false,"error":"..."}`.
 * All APN payloads are base64 JSON arguments so arbitrary APN strings never touch
 * shell quoting.
 */
object ApnCli {
    private val CARRIERS_URI: Uri = Uri.parse("content://telephony/carriers")
    private val PREFERRED_URI: Uri = Uri.parse("content://telephony/carriers/preferapn")
    private val CURRENT_URI: Uri = Uri.parse("content://telephony/carriers/current")

    @JvmStatic
    fun main(args: Array<String>) {
        val code = try {
            run(args)
        } catch (t: Throwable) {
            emit(err("${t.javaClass.simpleName}: ${t.message}"))
            1
        }
        System.exit(code)
    }

    private fun run(args: Array<String>): Int {
        val cmd = args.firstOrNull()?.trim()?.lowercase(LocaleHolder.US) ?: ""
        val resolver = try {
            ExternalProvider()
        } catch (_: Throwable) {
            emit(err("tidak bisa akses system context TelephonyProvider"))
            return 2
        }
        return try {
            when (cmd) {
                "list" -> list(resolver, args.getOrNull(1)?.trim().orEmpty())
                "preferred" -> preferred(resolver)
                "add" -> add(resolver, decodeApn(args.getOrNull(1)))
                "update" -> update(resolver, decodeApn(args.getOrNull(1)))
                "delete" -> delete(resolver, args.getOrNull(1)?.toLongOrNull() ?: -1L)
                "select" -> select(resolver, args.getOrNull(1)?.toLongOrNull() ?: -1L)
                else -> {
                    emit(err("command tidak dikenal: $cmd"))
                    2
                }
            }
        } finally {
            resolver.close()
        }
    }

    /** Holder so the CLI object has no dependency on kotlin.text locale helpers in core. */
    private object LocaleHolder {
        val US = java.util.Locale.US
    }

    private fun emit(o: JSONObject) {
        println(o.toString())
    }

    private fun err(message: String): JSONObject =
        JSONObject().put("ok", false).put("error", message)

    fun encodeApn(apn: Apn): String = Base64.encodeToString(
        apn.toJson(includePassword = true).toString().toByteArray(Charsets.UTF_8),
        Base64.NO_WRAP
    )

    private fun decodeApn(arg: String?): Apn? {
        if (arg.isNullOrBlank()) return null
        return try {
            val json = String(Base64.decode(arg, Base64.NO_WRAP), Charsets.UTF_8)
            Apn.fromJson(JSONObject(json))
        } catch (_: Throwable) {
            null
        }
    }

    private interface Provider {
        fun query(uri: Uri, selection: String? = null, args: Array<String>? = null): Cursor?
        fun insert(uri: Uri, values: ContentValues): Uri?
        fun update(uri: Uri, values: ContentValues, selection: String? = null, args: Array<String>? = null): Int
        fun delete(uri: Uri, selection: String? = null, args: Array<String>? = null): Int
        fun close() {}
    }

    /**
     * Akses provider `telephony` tanpa app record: ActivityThread.systemMain() gagal di
     * Android 7.1 (handler butuh Looper, lalu SecurityException karena proses bukan app).
     * Meniru perintah `content`: minta provider dari AMS lewat
     * `getContentProviderExternal("telephony", 0, token)`.
     */
    private class ExternalProvider : Provider {
        private val am: Any
        private val token: Any
        private val binderClass: Class<*>
        private val provider: Any
        private val caller: String = if (android.os.Process.myUid() == 0) "root" else "com.android.shell"

        init {
            binderClass = Class.forName("android.os.IBinder")
            val amn = Class.forName("android.app.ActivityManagerNative")
            val manager = amn.getMethod("getDefault").invoke(null)
                ?: throw IllegalStateException("ActivityManager tidak tersedia")
            am = manager
            token = Class.forName("android.os.Binder").getDeclaredConstructor().newInstance()
            val holder = am.javaClass
                .getMethod("getContentProviderExternal", String::class.java, Integer.TYPE, binderClass)
                .invoke(am, AUTHORITY, 0, token)
                ?: throw IllegalStateException("provider telephony tidak ditemukan")
            provider = holder.javaClass.getField("provider").get(holder)
                ?: throw IllegalStateException("provider telephony null")
        }

        private fun call(name: String, args: Array<Any?>): Any? {
            // Utamakan signature legacy (callingPackage, Uri, ...) sesuai API 24-25; jangan
            // memilih overload baru seperti query(Bundle) yang parameternya lebih banyak.
            val candidates = provider.javaClass.methods.filter {
                it.name == name && it.parameterTypes.any { p -> p == Uri::class.java } &&
                    (it.parameterTypes.size == args.size || it.parameterTypes.size == args.size + 1)
            }
            val m: Method = candidates.firstOrNull {
                it.parameterTypes.size == args.size + 1 && it.parameterTypes[0] == String::class.java
            } ?: candidates.firstOrNull {
                it.parameterTypes.size == args.size && it.parameterTypes[0] != String::class.java
            } ?: candidates.firstOrNull()
                ?: throw IllegalStateException("method $name tidak tersedia di provider")
            val full: Array<Any?> =
                if (m.parameterTypes.isNotEmpty() && m.parameterTypes[0] == String::class.java) {
                    arrayOf(caller, *args)
                } else {
                    args
                }
            return m.invoke(provider, *full)
        }

        override fun query(uri: Uri, selection: String?, args: Array<String>?): Cursor? =
            call("query", arrayOf(uri, null, selection, args, null, null)) as? Cursor

        override fun insert(uri: Uri, values: ContentValues): Uri? =
            call("insert", arrayOf(uri, values)) as? Uri

        override fun update(uri: Uri, values: ContentValues, selection: String?, args: Array<String>?): Int =
            (call("update", arrayOf(uri, values, selection, args)) as? Int) ?: 0

        override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int =
            (call("delete", arrayOf(uri, selection, args)) as? Int) ?: 0

        override fun close() {
            try {
                am.javaClass
                    .getMethod("removeContentProviderExternal", String::class.java, binderClass)
                    .invoke(am, AUTHORITY, token)
            } catch (_: Throwable) {
            }
        }

        companion object {
            private const val AUTHORITY = "telephony"
        }
    }

    // ------------------------------------------------------------------- reads

    private fun list(r: Provider, numeric: String): Int {
        val rows = queryCarriers(r, numeric)
        val preferredId = queryPreferredId(r)
        val currentIds = queryCurrentIds(r)
        val arr = JSONArray()
        for (a in rows) {
            arr.put(
                a.copy(
                    preferred = a.preferred || a.id == preferredId,
                    current = if (currentIds.isNotEmpty()) a.id in currentIds else a.current
                ).toJson(includePassword = true)
            )
        }
        emit(
            JSONObject()
                .put("ok", true)
                .put("apns", arr)
                .put("preferredId", preferredId)
                .put("currentId", currentIds.firstOrNull() ?: -1L)
        )
        return 0
    }

    private fun preferred(r: Provider): Int {
        val id = queryPreferredId(r)
        val apn = if (id > 0) readById(r, id) else null
        val o = JSONObject().put("ok", true).put("preferredId", id)
        if (apn != null) o.put("apn", apn.toJson(includePassword = true))
        emit(o)
        return 0
    }

    private fun queryCarriers(r: Provider, numeric: String): List<Apn> {
        fun query(selection: String?, args: Array<String>?): List<Apn>? {
            return try {
                r.query(CARRIERS_URI, selection, args)?.use { c -> readAll(c) }
            } catch (_: Throwable) {
                null
            }
        }
        if (numeric.isNotBlank()) {
            val filtered = query("numeric=?", arrayOf(numeric))
            if (!filtered.isNullOrEmpty()) return filtered
        }
        val all = query(null, null) ?: return emptyList()
        if (numeric.isBlank()) return all
        val anyNumeric = all.any { it.numeric.isNotBlank() }
        return if (anyNumeric) all.filter { it.numeric == numeric } else all
    }

    private fun queryPreferredId(r: Provider): Long {
        return try {
            r.query(PREFERRED_URI)?.use { c ->
                if (!c.moveToFirst()) return@use -1L
                val idIdx = c.getColumnIndex("_id")
                if (idIdx >= 0 && !c.isNull(idIdx)) return@use c.getLong(idIdx)
                val apnIdIdx = c.getColumnIndex("apn_id")
                if (apnIdIdx >= 0 && !c.isNull(apnIdIdx)) return@use c.getLong(apnIdIdx)
                -1L
            } ?: -1L
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun queryCurrentIds(r: Provider): Set<Long> {
        val ids = LinkedHashSet<Long>()
        try {
            r.query(CURRENT_URI)?.use { c ->
                val idx = c.getColumnIndex("_id")
                if (idx >= 0 && c.moveToFirst()) {
                    do {
                        if (!c.isNull(idx)) ids.add(c.getLong(idx))
                    } while (c.moveToNext())
                }
            }
        } catch (_: Throwable) {
        }
        return ids
    }

    private fun readById(r: Provider, id: Long): Apn? {
        if (id <= 0) return null
        return try {
            r.query(ContentUris.withAppendedId(CARRIERS_URI, id))?.use { c ->
                if (c.moveToFirst()) apnFromRow(c) else null
            }
        } catch (_: Throwable) {
            null
        }
    }

    // ------------------------------------------------------------------ writes

    private fun add(r: Provider, apn: Apn?): Int {
        if (apn == null) {
            emit(err("data APN tidak valid"))
            return 1
        }
        val normalized = apn.normalized()
        val errors = normalized.validate()
        if (errors.isNotEmpty()) {
            emit(err(errors.joinToString("; ")))
            return 1
        }
        return try {
            val uri = r.insert(CARRIERS_URI, toValues(normalized))
            val id = uri?.lastPathSegment?.toLongOrNull() ?: -1L
            if (id <= 0) {
                emit(err("insert APN gagal (provider menolak)"))
                return 1
            }
            val saved = readById(r, id)
            if (saved == null || !saved.name.equals(normalized.name, true) || !saved.apn.equals(normalized.apn, true)) {
                emit(err("verifikasi readback APN gagal (id=$id)"))
                return 1
            }
            emit(JSONObject().put("ok", true).put("id", id))
            0
        } catch (t: Throwable) {
            emit(err("${t.javaClass.simpleName}: ${t.message}"))
            1
        }
    }

    private fun update(r: Provider, apn: Apn?): Int {
        if (apn == null || apn.id <= 0) {
            emit(err("data/id APN tidak valid"))
            return 1
        }
        val normalized = apn.normalized()
        val errors = normalized.validate()
        if (errors.isNotEmpty()) {
            emit(err(errors.joinToString("; ")))
            return 1
        }
        return try {
            val uri = ContentUris.withAppendedId(CARRIERS_URI, normalized.id)
            val rows = r.update(uri, toValues(normalized), null, null)
            if (rows <= 0) {
                emit(err("update APN gagal (id=${normalized.id})"))
                return 1
            }
            val saved = readById(r, normalized.id)
            if (saved == null || !saved.name.equals(normalized.name, true) || !saved.apn.equals(normalized.apn, true)) {
                emit(err("verifikasi readback APN gagal (id=${normalized.id})"))
                return 1
            }
            emit(JSONObject().put("ok", true).put("id", normalized.id))
            0
        } catch (t: Throwable) {
            emit(err("${t.javaClass.simpleName}: ${t.message}"))
            1
        }
    }

    private fun delete(r: Provider, id: Long): Int {
        if (id <= 0) {
            emit(err("id APN tidak valid"))
            return 1
        }
        return try {
            val rows = r.delete(ContentUris.withAppendedId(CARRIERS_URI, id), null, null)
            if (rows <= 0) {
                emit(err("hapus APN gagal (id=$id)"))
                return 1
            }
            if (readById(r, id) != null) {
                emit(err("verifikasi hapus gagal: APN masih ada (id=$id)"))
                return 1
            }
            emit(JSONObject().put("ok", true).put("id", id))
            0
        } catch (t: Throwable) {
            emit(err("${t.javaClass.simpleName}: ${t.message}"))
            1
        }
    }

    private fun select(r: Provider, id: Long): Int {
        if (id <= 0) {
            emit(err("id APN tidak valid"))
            return 1
        }
        if (readById(r, id) == null) {
            emit(err("APN id=$id tidak ditemukan"))
            return 1
        }
        val values = ContentValues().apply { put("apn_id", id) }
        var method = ""
        var ok = false
        try {
            val rows = r.update(PREFERRED_URI, values, null, null)
            method = "update rows=$rows"
            ok = queryPreferredId(r) == id
        } catch (t: Throwable) {
            method = "update error: ${t.message}"
        }
        if (!ok) {
            try {
                r.insert(PREFERRED_URI, values)
                method += ",insert"
                ok = queryPreferredId(r) == id
            } catch (t: Throwable) {
                method += ",insert error: ${t.message}"
            }
        }
        if (!ok) {
            emit(JSONObject().put("ok", false).put("error", "gagal set preferred APN ($method)").put("id", id))
            return 1
        }
        emit(JSONObject().put("ok", true).put("id", id).put("preferredId", id))
        return 0
    }

    private fun toValues(a: Apn): ContentValues = ContentValues().apply {
        put("name", a.name)
        put("apn", a.apn)
        put("numeric", a.numeric)
        put("mcc", a.mcc)
        put("mnc", a.mnc)
        put("type", a.type)
        put("protocol", a.protocol)
        put("roaming_protocol", a.roamingProtocol)
        put("authtype", a.authtype)
        put("user", a.user)
        put("password", a.password)
        put("server", a.server)
        put("proxy", a.proxy)
        put("port", a.port)
        put("mmsc", a.mmsc)
        put("mmsproxy", a.mmsproxy)
        put("mmsport", a.mmsport)
        put("carrier_enabled", if (a.carrierEnabled) 1 else 0)
        put("bearer", a.bearer)
    }

    // ------------------------------------------------------------ cursor mapper

    fun readAll(c: Cursor): List<Apn> {
        val out = ArrayList<Apn>(c.count.coerceAtLeast(0))
        if (c.moveToFirst()) {
            do {
                apnFromRow(c)?.let { out.add(it) }
            } while (c.moveToNext())
        }
        return out
    }

    fun apnFromRow(c: Cursor): Apn? {
        fun s(name: String, def: String = ""): String {
            val i = try {
                c.getColumnIndex(name)
            } catch (_: Throwable) {
                -1
            }
            if (i < 0 || c.isNull(i)) return def
            return try {
                c.getString(i) ?: def
            } catch (_: Throwable) {
                def
            }
        }

        fun n(name: String, def: Int = 0): Int {
            val i = try {
                c.getColumnIndex(name)
            } catch (_: Throwable) {
                -1
            }
            if (i < 0 || c.isNull(i)) return def
            return try {
                c.getInt(i)
            } catch (_: Throwable) {
                def
            }
        }

        val name = s("name")
        val apn = s("apn")
        if (name.isBlank() && apn.isBlank()) return null
        val id = try {
            val i = c.getColumnIndex("_id")
            if (i >= 0 && !c.isNull(i)) c.getLong(i) else -1L
        } catch (_: Throwable) {
            -1L
        }
        return Apn(
            id = id,
            name = name,
            apn = apn,
            numeric = s("numeric"),
            mcc = s("mcc"),
            mnc = s("mnc"),
            type = s("type", Apn.DEFAULT_TYPE),
            protocol = s("protocol", Apn.DEFAULT_PROTOCOL).ifBlank { Apn.DEFAULT_PROTOCOL },
            roamingProtocol = s("roaming_protocol", Apn.DEFAULT_PROTOCOL).ifBlank { Apn.DEFAULT_PROTOCOL },
            authtype = n("authtype", 0),
            user = s("user"),
            password = s("password"),
            server = s("server"),
            proxy = s("proxy"),
            port = s("port"),
            mmsc = s("mmsc"),
            mmsproxy = s("mmsproxy"),
            mmsport = s("mmsport"),
            carrierEnabled = n("carrier_enabled", 1) != 0,
            bearer = n("bearer", 0)
        )
    }
}
