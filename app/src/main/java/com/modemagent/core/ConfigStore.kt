package com.modemagent.core

import android.content.Context
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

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
        val withPassword = ensurePassword(loaded)
        synchronized(lock) {
            current = withPassword
            if (!f.exists() || withPassword != loaded) saveLocked()
        }
        AgentLog.setMaxBytes(withPassword.logMaxBytes)
        return withPassword
    }

    fun update(newConfig: Config): Config {
        val sanitized = ensurePassword(newConfig.sanitized())
        synchronized(lock) {
            current = sanitized
            saveLocked()
        }
        AgentLog.setMaxBytes(sanitized.logMaxBytes)
        AgentLog.i("CFG", "config updated (hosts=${sanitized.hosts}, interval=${sanitized.probeIntervalMs}ms, fails=${sanitized.failuresBeforeRefresh})")
        return sanitized
    }

    /**
     * Seperti [update], tetapi melempar IOException bila penulisan file config gagal
     * sehingga pemanggil API bisa melaporkan kegagalan jujur dan `current` tidak berubah.
     */
    fun updateChecked(newConfig: Config): Config = mutateChecked { newConfig }

    /**
     * Baca-ubah-tulis atomik di bawah [lock]: [transform] menerima config terkini dan
     * hanya disimpan bila tidak melempar exception. Mencegah update paralel antar worker
     * HTTP saling menimpa. Melempar IOException bila penulisan file gagal.
     */
    fun mutateChecked(transform: (Config) -> Config): Config {
        val saved: Config
        synchronized(lock) {
            val next = ensurePassword(transform(current).sanitized())
            val ctx = appContext
            if (ctx != null) {
                try {
                    writeTextAtomic(configFile(ctx), next.toJson().toString(2))
                } catch (t: Throwable) {
                    AgentLog.w("CFG", "save failed: ${t.message}")
                    throw IOException("gagal menyimpan config: ${t.message ?: t.javaClass.simpleName}", t)
                }
            }
            current = next
            saved = next
        }
        AgentLog.setMaxBytes(saved.logMaxBytes)
        AgentLog.i("CFG", "config updated (hosts=${saved.hosts}, interval=${saved.probeIntervalMs}ms, fails=${saved.failuresBeforeRefresh})")
        return saved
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

    private fun ensurePassword(c: Config): Config =
        if (c.httpApiPasswordHash.isNotEmpty() && PasswordAuth.isValidHash(c.httpApiPasswordHash)) c
        else c.copy(httpApiPasswordHash = PasswordAuth.createHash(PasswordAuth.DEFAULT_PASSWORD))
}
