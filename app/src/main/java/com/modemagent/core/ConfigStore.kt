package com.modemagent.core

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.SecureRandom

/** Loads, saves and validates [Config]. Single source of truth for the whole app. */
object ConfigStore {
    const val MAX_IMPORT_BYTES = 256 * 1024
    private val lock = Any()
    @Volatile private var current: Config = Config.DEFAULTS
    @Volatile private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        reload()
    }

    fun get(): Config = current

    fun reload(): Config {
        val ctx = appContext ?: return current
        val f = configFile(ctx)
        val loaded = try {
            if (f.exists()) {
                val parsed = Config.fromJson(JSONObject(f.readText(Charsets.UTF_8)))
                parsed.sanitized()
            } else {
                Config.DEFAULTS
            }
        } catch (t: Throwable) {
            AgentLog.w("CFG", "config rusak, pakai default: ${t.message}")
            Config.DEFAULTS
        }
        val withToken = ensureToken(loaded)
        synchronized(lock) {
            current = withToken
            if (!f.exists() || withToken != loaded) saveLocked()
        }
        AgentLog.setMaxBytes(withToken.logMaxBytes)
        return withToken
    }

    fun update(newConfig: Config): Config {
        val sanitized = ensureToken(newConfig.sanitized())
        synchronized(lock) {
            current = sanitized
            saveLocked()
        }
        AgentLog.setMaxBytes(sanitized.logMaxBytes)
        AgentLog.i("CFG", "config updated (hosts=${sanitized.hosts}, interval=${sanitized.probeIntervalMs}ms, fails=${sanitized.failuresBeforeRefresh})")
        return sanitized
    }

    fun configFile(ctx: Context = appContext!!): File = File(ctx.filesDir, "config.json")

    fun configPath(ctx: Context = appContext!!): String = configFile(ctx).absolutePath

    fun exportTo(path: String): Boolean {
        return try {
            val f = File(path)
            f.parentFile?.mkdirs()
            writeTextAtomic(f, current.toJson().toString(2))
            AgentLog.i("CFG", "config exported to $path")
            true
        } catch (t: Throwable) {
            AgentLog.w("CFG", "export failed: ${t.message}")
            false
        }
    }

    /** Tulis atomik: file sementara di direktori yang sama lalu rename, agar config tidak korup saat crash. */
    internal fun writeTextAtomic(file: File, text: String) {
        val dir = file.parentFile
        if (dir != null && !dir.exists() && !dir.mkdirs()) {
            throw IOException("gagal membuat direktori ${dir.absolutePath}")
        }
        val tmp = File(dir, file.name + ".tmp")
        FileOutputStream(tmp, false).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            try {
                out.fd.sync()
            } catch (_: Throwable) {
            }
        }
        if (tmp.renameTo(file)) return
        // Filesystem yang menolak rename menimpa file (mis. Windows) perlu hapus target dulu.
        if (file.exists() && !file.delete()) {
            tmp.delete()
            throw IOException("gagal mengganti ${file.absolutePath}")
        }
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw IOException("gagal menyimpan ${file.absolutePath}")
        }
    }

    /** Baca stream teks dengan batas ukuran agar import file raksasa tidak menghabiskan memori. */
    fun readTextBounded(input: InputStream, maxBytes: Int = MAX_IMPORT_BYTES): String? {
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

    fun importFrom(path: String): Config? {
        return try {
            val f = File(path)
            if (f.length() > MAX_IMPORT_BYTES) throw IOException("file konfigurasi terlalu besar")
            val text = f.inputStream().use { readTextBounded(it) } ?: throw IOException("file konfigurasi terlalu besar")
            val parsed = Config.fromJson(JSONObject(text)).sanitized()
            val errors = parsed.validate()
            if (errors.isNotEmpty()) throw IOException("config tidak valid: ${errors.joinToString("; ")}")
            update(parsed)
        } catch (t: Throwable) {
            AgentLog.w("CFG", "import failed: ${t.message}")
            null
        }
    }

    private fun saveLocked() {
        val ctx = appContext ?: return
        try {
            val f = configFile(ctx)
            writeTextAtomic(f, current.toJson().toString(2))
        } catch (t: Throwable) {
            AgentLog.w("CFG", "save failed: ${t.message}")
        }
    }

    private fun ensureToken(c: Config): Config =
        if (c.httpApiToken.length < Config.MIN_TOKEN_LEN) c.copy(httpApiToken = randomToken()) else c

    fun randomToken(len: Int = 24): String {
        val alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val rnd = SecureRandom()
        val sb = StringBuilder(len)
        repeat(len) { sb.append(alphabet[rnd.nextInt(alphabet.length)]) }
        return sb.toString()
    }
}
