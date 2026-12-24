package com.modemagent.sys

import android.util.Base64
import com.modemagent.core.BandAt
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Root CLI for experimental MediaTek AT access (run via app_process):
 *
 *   CLASSPATH=<apk> app_process /system/bin com.modemagent.sys.BandCli at <base64-cmd> [/dev/ttyC0]
 *
 * Opens the AT device node, writes the command (base64 so user input never touches
 * shell quoting), reads for up to 1.5 s and prints one JSON line:
 *   {"ok":true,"response":"..."} or {"ok":false,"error":"..."}
 * No NVRAM writes and no other device nodes are ever touched.
 */
object BandCli {
    private const val READ_TIMEOUT_MS = 1500L

    @JvmStatic
    fun main(args: Array<String>) {
        val code = try {
            run(args)
        } catch (t: Throwable) {
            emit(JSONObject().put("ok", false).put("error", "${t.javaClass.simpleName}: ${t.message}"))
            1
        }
        System.exit(code)
    }

    private fun run(args: Array<String>): Int {
        val cmd = args.firstOrNull()?.lowercase() ?: ""
        if (cmd != "at") {
            emit(JSONObject().put("ok", false).put("error", "command tidak dikenal: $cmd"))
            return 2
        }
        val b64 = args.getOrNull(1)
        if (b64.isNullOrBlank()) {
            emit(JSONObject().put("ok", false).put("error", "AT command kosong"))
            return 2
        }
        val at = try {
            String(Base64.decode(b64, Base64.NO_WRAP), Charsets.UTF_8).trim()
        } catch (_: Throwable) {
            emit(JSONObject().put("ok", false).put("error", "payload base64 tidak valid"))
            return 2
        }
        if (at.isEmpty() || at.length > 200 || at.any { it.isISOControl() }) {
            emit(JSONObject().put("ok", false).put("error", "AT command tidak valid"))
            return 2
        }
        val node = args.getOrNull(2)?.trim().takeUnless { it.isNullOrEmpty() } ?: "/dev/ttyC0"
        if (!BandAt.isAllowedDeviceNode(node)) {
            emit(JSONObject().put("ok", false).put("error", "node tidak diizinkan: $node"))
            return 2
        }
        val file = File(node)
        if (!file.exists() || !file.canRead() || !file.canWrite()) {
            emit(JSONObject().put("ok", false).put("error", "node $node tidak bisa diakses (root/SELinux?)"))
            return 1
        }
        return try {
            val response = send(at, file)
            emit(JSONObject().put("ok", response.isNotBlank()).put("response", response).put("node", node))
            if (response.isNotBlank()) 0 else 1
        } catch (t: Throwable) {
            emit(JSONObject().put("ok", false).put("error", "${t.javaClass.simpleName}: ${t.message}"))
            1
        }
    }

    private fun send(at: String, file: File): String {
        val out = FileOutputStream(file)
        val input = FileInputStream(file)
        try {
            out.write((at + "\r\n").toByteArray(Charsets.US_ASCII))
            out.flush()
            val sb = StringBuilder()
            val buf = ByteArray(512)
            val deadline = System.currentTimeMillis() + READ_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline) {
                val avail = try {
                    input.available()
                } catch (_: Throwable) {
                    0
                }
                if (avail > 0) {
                    val n = input.read(buf, 0, minOf(buf.size, avail))
                    if (n > 0) {
                        sb.append(String(buf, 0, n, Charsets.US_ASCII))
                        val up = sb.toString().uppercase()
                        if ("OK\r\n" in up || up.endsWith("OK") || "ERROR" in up) break
                    }
                } else {
                    Thread.sleep(50L)
                }
            }
            return sb.toString().trim()
        } finally {
            try {
                input.close()
            } catch (_: Throwable) {
            }
            try {
                out.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun emit(o: JSONObject) {
        println(o.toString())
    }
}
