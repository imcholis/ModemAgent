package com.modemagent.sys

import com.modemagent.core.AgentLog
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Runs shell commands, by default through Magisk's `su -c`. Never throws: a
 * failed or timed-out command comes back as [Result] with a non-zero rc so every
 * caller can log and decide.
 */
object Shell {
    data class Result(val rc: Int, val out: String) {
        val ok: Boolean get() = rc == 0
        val firstLine: String get() = out.lineSequence().firstOrNull()?.trim() ?: ""
    }

    fun run(cmd: String, timeoutMs: Long = 10_000L, root: Boolean = true): Result {
        val pb = if (root) ProcessBuilder("su", "-c", cmd) else ProcessBuilder("sh", "-c", cmd)
        pb.redirectErrorStream(true)
        val process = try {
            pb.start()
        } catch (t: Throwable) {
            return Result(-1, "start failed: ${t.javaClass.simpleName}: ${t.message}")
        }

        val sb = StringBuilder()
        val reader = Thread {
            try {
                BufferedReader(InputStreamReader(process.inputStream)).use { r ->
                    var line = r.readLine()
                    while (line != null) {
                        if (!isNoiseLine(line) && sb.length < 64 * 1024) sb.append(line).append('\n')
                        line = r.readLine()
                    }
                }
            } catch (_: Throwable) {
            }
        }
        reader.isDaemon = true
        reader.start()

        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            try {
                val rc = process.exitValue()
                reader.join(300L)
                return Result(rc, sb.toString().trim())
            } catch (_: IllegalThreadStateException) {
                // still running
            }
            if (System.currentTimeMillis() > deadline) break
            try {
                Thread.sleep(50L)
            } catch (_: InterruptedException) {
                break
            }
        }
        try {
            process.destroy()
        } catch (_: Throwable) {
        }
        reader.join(300L)
        return Result(-2, sb.toString().trim() + (if (sb.isNotEmpty()) " | " else "") + "timeout after ${timeoutMs}ms")
    }

    fun quote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    fun isRoot(): Boolean = try {
        val r = run("id -u", 5_000L, true)
        r.ok && isUidZero(r.out)
    } catch (_: Throwable) {
        false
    }

    /**
     * Android 7.1's bionic linker prints a warning when Magisk's `su` execs magisk32
     * ("WARNING: linker: /sbin/magisk32: unsupported flags DT_FLAGS_1=..."). Because
     * stderr is merged into stdout, drop those lines before callers parse output.
     */
    internal fun isNoiseLine(line: String): Boolean =
        line.trimStart().startsWith("WARNING: linker:")

    /** True when `id -u` output contains the root uid, ignoring any remaining noise. */
    internal fun isUidZero(out: String): Boolean =
        out.lineSequence().any { it.trim() == "0" }

    fun exists(path: String, root: Boolean = true): Boolean =
        run("test -e ${quote(path)}", 4_000L, root).rc == 0

    fun readFile(path: String, root: Boolean = true): String? {
        val r = run("cat ${quote(path)}", 4_000L, root)
        return if (r.rc == 0) r.out.trim() else null
    }

    fun writeFile(path: String, value: String, root: Boolean = true): Boolean {
        val r = run("echo ${quote(value)} > ${quote(path)}", 4_000L, root)
        if (r.rc != 0) return false
        return readFile(path, root)?.trim() == value.trim()
    }

    fun prop(name: String): String = run("getprop ${quote(name)}", 3_000L, false).out.trim()

    fun which(bin: String): Boolean = run("command -v ${quote(bin)}", 3_000L, false).ok
}
