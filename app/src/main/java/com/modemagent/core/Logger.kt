package com.modemagent.core

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * Structured, persistent log shared by every component. One line per event:
 *
 *   2026-12-19 07:00:00.123 | INFO  | TAG | message
 *
 * Keeps the last [MAX_BUFFER] lines in memory (for the UI / HTTP API) and appends to a
 * rotated file so failures can be audited after the fact — the thing the old
 * MacroDroid / modpes.sh setup never had.
 */
object AgentLog {
    private const val MAX_BUFFER = 600
    private const val LOGCAT_TAG = "ModemAgent"

    private val buffer = ArrayDeque<String>()
    private val lock = Any()
    private val fmt: ThreadLocal<SimpleDateFormat> = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }

    @Volatile private var logFile: File? = null
    @Volatile private var maxBytes: Long = 512L * 1024L
    @Volatile private var ready = false

    fun init(context: Context) {
        synchronized(lock) {
            if (ready) return
            val candidates = ArrayList<File>()
            // Penyimpanan privat app lebih dulu; /sdcard publik hanya fallback terakhir.
            candidates.add(File(context.filesDir, "ModemAgent"))
            val ext = context.getExternalFilesDir(null)
            if (ext != null) candidates.add(File(ext, "ModemAgent"))
            candidates.add(File("/sdcard/ModemAgent"))

            for (dir in candidates) {
                try {
                    if (!dir.exists() && !dir.mkdirs()) continue
                    val probe = File(dir, "agent.log")
                    if (!probe.exists()) probe.createNewFile()
                    if (probe.canWrite()) {
                        logFile = probe
                        break
                    }
                } catch (_: Throwable) {
                    // try next candidate
                }
            }
            ready = true
        }
        i("LOG", "logger initialised file=${logFile?.absolutePath ?: "memory-only"}")
    }

    fun setMaxBytes(bytes: Long) {
        maxBytes = if (bytes < 16 * 1024L) 16 * 1024L else bytes
    }

    fun logFile(): File? = logFile

    fun i(tag: String, msg: String) = write("INFO ", tag, msg, Log.INFO)
    fun w(tag: String, msg: String) = write("WARN ", tag, msg, Log.WARN)
    fun e(tag: String, msg: String) = write("ERROR", tag, msg, Log.ERROR)

    /** Logs an action result uniformly: name, detail, exit code. */
    fun event(name: String, detail: String, rc: Int) {
        write("EVENT", name, "$detail rc=$rc", Log.INFO)
    }

    private fun write(level: String, tag: String, msg: String, priority: Int) {
        val line = "${fmt.get()!!.format(Date())} | $level | $tag | $msg"
        synchronized(lock) {
            buffer.addLast(line)
            while (buffer.size > MAX_BUFFER) buffer.removeFirst()
            val file = logFile
            if (file != null) {
                try {
                    if (file.length() > maxBytes) rotate(file)
                    FileOutputStream(file, true).use { it.write((line + "\n").toByteArray(Charsets.UTF_8)) }
                } catch (_: Throwable) {
                    // never let logging break the agent
                }
            }
        }
        try {
            Log.println(priority, LOGCAT_TAG, "$tag: $msg")
        } catch (_: Throwable) {
        }
    }

    private fun rotate(file: File) {
        try {
            val backup = File(file.parentFile, file.name + ".1")
            if (backup.exists()) backup.delete()
            file.renameTo(backup)
            file.createNewFile()
        } catch (_: Throwable) {
        }
    }

    fun tail(count: Int): List<String> = synchronized(lock) {
        val n = count.coerceIn(1, MAX_BUFFER)
        val out = ArrayList<String>(n)
        val skip = (buffer.size - n).coerceAtLeast(0)
        var idx = 0
        for (line in buffer) {
            if (idx++ >= skip) out.add(line)
        }
        out
    }

    fun exportTo(dest: File): Boolean {
        return try {
            dest.parentFile?.mkdirs()
            FileOutputStream(dest, false).use { out ->
                synchronized(lock) {
                    for (line in buffer) out.write((line + "\n").toByteArray(Charsets.UTF_8))
                }
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** Test helper: reset state agar urutan test tidak memengaruhi pilihan direktori log. */
    internal fun resetForTest() {
        synchronized(lock) {
            buffer.clear()
            logFile = null
            maxBytes = 512L * 1024L
            ready = false
        }
    }
}
