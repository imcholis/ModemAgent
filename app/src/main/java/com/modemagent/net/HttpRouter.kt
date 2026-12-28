package com.modemagent.net

import android.content.Context
import com.modemagent.core.AgentLog
import com.modemagent.core.AgentState
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.core.LogFormatter
import com.modemagent.core.PasswordAuth
import com.modemagent.core.Stats
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Semaphore

/**
 * Tiny HTTP JSON API so the OpenWrt STB (or a PC on the USB subnet) can read the
 * agent status and trigger a refresh without ADB:
 *
 *   GET  /status   -> AgentState + public config + last 20 log lines
 *   POST /refresh  -> queue a manual refresh (202)
 *   GET  /config   -> config tanpa secret (auth)
 *   POST /config   -> merge + validate + save config (tanpa password hash)
 *   POST /password -> ubah password API (wajib password lama)
 *   GET  /log?lines=100
 *   GET  /health   -> {"ok":true} (no auth)
 *
 * Setiap route selain /health memerlukan password via header `X-Password` (password
 * lewat query tidak didukung agar tidak tercatat di URL/log/proxy).
 */
object HttpRouter {
    data class Req(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val body: String
    )

    data class Resp(
        val code: Int,
        val body: String,
        val contentType: String = "application/json; charset=utf-8",
        val headers: Map<String, String> = emptyMap()
    )

    fun parse(raw: String): Req? {
        val idx = raw.indexOf("\r\n\r\n")
        val head = if (idx >= 0) raw.substring(0, idx) else raw
        val body = if (idx >= 0) raw.substring(idx + 4) else ""
        val lines = head.split("\r\n")
        if (lines.isEmpty()) return null
        val parts = lines[0].split(" ")
        if (parts.size < 2) return null
        val method = parts[0].uppercase()
        val target = parts[1]
        val qIdx = target.indexOf('?')
        val path = if (qIdx >= 0) target.substring(0, qIdx) else target
        val query = HashMap<String, String>()
        if (qIdx >= 0) {
            for (kv in target.substring(qIdx + 1).split('&')) {
                val eq = kv.indexOf('=')
                if (eq > 0) {
                    val k = decode(kv.substring(0, eq))
                    val v = decode(kv.substring(eq + 1))
                    query[k] = v
                }
            }
        }
        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val c = lines[i].indexOf(':')
            if (c > 0) headers[lines[i].substring(0, c).trim().lowercase()] = lines[i].substring(c + 1).trim()
        }
        return Req(method, path, query, headers, body)
    }

    private fun decode(s: String): String = try {
        URLDecoder.decode(s, "UTF-8")
    } catch (_: Throwable) {
        s
    }

    /** Verifikasi password terhadap hash tersimpan (constant-time di dalam PasswordAuth). */
    fun passwordMatches(expectedHash: String, provided: String): Boolean =
        PasswordAuth.verifyHash(expectedHash, provided)

    private const val PUBKEY_PATTERN =
        "^(ssh-(rsa|dss|ed25519)|ecdsa-sha2-nistp(256|384|521))\\s+[A-Za-z0-9+/=]{32,}\\s*[^\\r\\n]{0,120}$"
    private val pubkeyRegex = Regex(PUBKEY_PATTERN)

    fun isValidPubkey(line: String): Boolean {
        if (line.length < 40 || line.length > 2048) return false
        return pubkeyRegex.matches(line.trim())
    }

    fun route(
        req: Req,
        expectedPasswordHash: String,
        status: () -> JSONObject,
        config: () -> Config,
        onRefresh: () -> Unit,
        onSaveConfig: (Config) -> Config,
        logTail: (Int) -> List<String>,
        onMutateConfig: (((Config) -> Config) -> Config) = { transform -> onSaveConfig(transform(config())) },
        onAdbKey: (String) -> Boolean = { false },
        versionInfo: () -> JSONObject = { JSONObject() },
        statsInfo: () -> JSONObject = { JSONObject() },
        onReboot: () -> Boolean = { false },
        onAirplaneTest: () -> Boolean = { false },
        onApn: (String, JSONObject) -> Resp = { _, _ ->
            Resp(503, JSONObject().put("ok", false).put("error", "APN manager tidak tersedia").toString())
        },
        onBand: (String, JSONObject) -> Resp = { _, _ ->
            Resp(503, JSONObject().put("ok", false).put("error", "Band manager tidak tersedia").toString())
        },
        hooks: ApiHooks = ApiHooks(),
        refreshReject: () -> String? = { null }
    ): Resp {
        // The dashboard is a static HTML page; it asks the user for the password client-side.
        if (req.method == "GET" && (req.path == "/" || req.path == "/dashboard")) {
            return Resp(200, dashboardHtml(), "text/html; charset=utf-8")
        }
        if (req.path == "/health") return Resp(200, "{\"ok\":true}")
        val password = req.headers["x-password"] ?: ""
        if (!passwordMatches(expectedPasswordHash, password)) return Resp(401, err("unauthorized"))
        return when {
            req.method == "GET" && req.path == "/status" -> {
                val o = status()
                o.put("config", config().toPublicJson())
                val arr = JSONArray()
                for (l in logTail(20)) arr.put(l)
                o.put("log", arr)
                Resp(200, o.toString())
            }
            req.method == "POST" && req.path == "/refresh" -> {
                val reason = refreshReject()
                if (reason != null) {
                    Resp(409, err(reason))
                } else {
                    onRefresh()
                    Resp(202, "{\"ok\":true,\"queued\":true}")
                }
            }
            req.method == "GET" && req.path == "/config" -> Resp(200, config().toPublicJson().toString())
            req.method == "GET" && req.path == "/config/export" ->
                Resp(200, config().toPublicJson().toString(2), headers = mapOf("Cache-Control" to "no-store"))
            req.method == "GET" && req.path == "/config/defaults" ->
                Resp(200, Config.DEFAULTS.toPublicJson().toString(2), headers = mapOf("Cache-Control" to "no-store"))
            req.method == "POST" && req.path == "/config" -> applyConfigBody(req.body, onMutateConfig)
            req.method == "POST" && req.path == "/config/import" -> {
                if (req.body.toByteArray(Charsets.UTF_8).size > ConfigStore.MAX_IMPORT_BYTES) {
                    Resp(413, err("body too large"))
                } else {
                    applyConfigBody(req.body, onMutateConfig)
                }
            }
            req.method == "POST" && req.path == "/config/reset" -> {
                try {
                    val saved = onMutateConfig { live ->
                        val next = Config.DEFAULTS.copy(httpApiPasswordHash = live.httpApiPasswordHash).sanitized()
                        val errors = next.validate()
                        if (errors.isNotEmpty()) {
                            throw ConfigEditException(400, "invalid config: ${errors.joinToString("; ")}")
                        }
                        next
                    }
                    Resp(200, JSONObject().put("ok", true).put("config", saved.toPublicJson()).toString())
                } catch (e: ConfigEditException) {
                    Resp(e.code, err(e.message ?: "invalid config"))
                } catch (t: Throwable) {
                    Resp(500, err("gagal menyimpan config: ${t.message ?: t.javaClass.simpleName}"))
                }
            }
            req.method == "POST" && req.path == "/password" -> {
                val body = try {
                    JSONObject(req.body)
                } catch (t: Throwable) {
                    return Resp(400, err("invalid json: ${t.message}"))
                }
                val oldPassword = body.optString("oldPassword", "")
                val newPassword = body.optString("newPassword", "")
                try {
                    onMutateConfig { live ->
                        if (!passwordMatches(live.httpApiPasswordHash, oldPassword)) {
                            throw ConfigEditException(403, "password lama salah")
                        }
                        val invalid = PasswordAuth.validateNewPassword(newPassword)
                        if (invalid != null) throw ConfigEditException(400, invalid)
                        if (newPassword == oldPassword) {
                            throw ConfigEditException(400, "password baru tidak boleh sama dengan password lama")
                        }
                        live.copy(httpApiPasswordHash = PasswordAuth.createHash(newPassword))
                    }
                    Resp(200, "{\"ok\":true}")
                } catch (e: ConfigEditException) {
                    Resp(e.code, err(e.message ?: "invalid"))
                } catch (t: Throwable) {
                    Resp(500, err("gagal menyimpan password: ${t.message ?: t.javaClass.simpleName}"))
                }
            }
            req.method == "GET" && req.path == "/log" -> {
                val n = (req.query["lines"]?.toIntOrNull() ?: 100).coerceIn(1, 500)
                val arr = JSONArray()
                for (l in logTail(n)) arr.put(l)
                Resp(200, JSONObject().put("log", arr).toString())
            }
            req.method == "GET" && req.path == "/log/friendly" -> {
                val n = (req.query["lines"]?.toIntOrNull() ?: 100).coerceIn(1, 500)
                Resp(200, friendlyLogJson(logTail(n)))
            }
            req.method == "GET" && req.path == "/log/export" -> {
                val n = (req.query["lines"]?.toIntOrNull() ?: 600).coerceIn(1, 600)
                Resp(200, logTail(n).joinToString("\n"), "text/plain; charset=utf-8")
            }
            req.method == "POST" && req.path == "/adbkey" -> {
                val key = req.body.trim()
                if (!isValidPubkey(key)) {
                    Resp(400, err("invalid adb public key"))
                } else if (onAdbKey(key)) {
                    Resp(200, "{\"ok\":true}")
                } else {
                    Resp(500, err("failed to install key"))
                }
            }
            req.method == "GET" && req.path == "/version" -> {
                val o = versionInfo()
                o.put("ok", true)
                Resp(200, o.toString())
            }
            req.method == "GET" && req.path == "/stats" -> Resp(200, statsInfo().toString())
            req.method == "POST" && req.path == "/reboot" -> {
                if (onReboot()) Resp(202, "{\"ok\":true,\"queued\":true}")
                else Resp(403, err("reboot tidak tersedia (butuh root)"))
            }
            req.method == "POST" && req.path == "/airplane-test" -> {
                if (onAirplaneTest()) Resp(202, "{\"ok\":true,\"queued\":true}")
                else Resp(403, err("airplane-test tidak tersedia (butuh root / sedang berjalan)"))
            }
            req.method == "GET" && req.path == "/apn" -> onApn("list", JSONObject())
            req.method == "POST" && req.path == "/apn/save" -> parseApnBody(req.body)?.let { onApn("save", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/apn/delete" -> parseApnBody(req.body)?.let { onApn("delete", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/apn/select" -> parseApnBody(req.body)?.let { onApn("select", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/apn/restore" -> {
                val body = if (req.body.isBlank()) JSONObject() else parseApnBody(req.body)
                if (body == null) Resp(400, err("invalid json")) else onApn("restore", body)
            }
            req.method == "GET" && req.path == "/band" -> onBand("info", JSONObject())
            req.method == "POST" && req.path == "/band/lock" -> parseApnBody(req.body)?.let { onBand("lock", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/band/rat" -> parseApnBody(req.body)?.let { onBand("rat", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/band/reset" -> {
                val body = if (req.body.isBlank()) JSONObject() else parseApnBody(req.body)
                if (body == null) Resp(400, err("invalid json")) else onBand("reset", body)
            }
            req.method == "POST" && req.path == "/band/engineer" -> parseBodyOrEmpty(req.body)?.let { onBand("engineer", it) } ?: Resp(400, err("invalid json"))

            // ---- full-remote API (dashboard) ----
            req.method == "GET" && req.path == "/recovery" -> hooks.service("info", JSONObject())
            req.method == "GET" && req.path == "/presets" -> hooks.service("presets", JSONObject())
            req.method == "POST" && req.path == "/service/start" -> hooks.service("start", JSONObject())
            req.method == "POST" && req.path == "/service/stop" -> hooks.service("stop", JSONObject())
            req.method == "POST" && req.path == "/probe" -> hooks.service("probe", JSONObject())
            req.method == "POST" && req.path == "/agent" -> parseBodyOrEmpty(req.body)?.let { hooks.service("agent", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/preset" -> parseBodyOrEmpty(req.body)?.let { hooks.service("preset", it) } ?: Resp(400, err("invalid json"))

            req.method == "GET" && req.path == "/network" -> hooks.network("info", JSONObject())
            req.method == "POST" && req.path == "/network/apply" -> hooks.network("apply", JSONObject())

            req.method == "GET" && req.path == "/apn/presets" -> onApn("presets", JSONObject())
            req.method == "POST" && req.path == "/apn/preset" -> parseApnBody(req.body)?.let { onApn("preset", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/apn/backup" -> parseBodyOrEmpty(req.body)?.let { onApn("backup", it) } ?: Resp(400, err("invalid json"))
            req.method == "GET" && req.path == "/apn/export" -> {
                val resp = onApn("export", JSONObject())
                if (resp.code == 200) resp.copy(headers = resp.headers + mapOf("Cache-Control" to "no-store")) else resp
            }
            req.method == "POST" && req.path == "/apn/import" -> parseApnBody(req.body)?.let { onApn("import", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/apn/guard" -> parseApnBody(req.body)?.let { onApn("guard", it) } ?: Resp(400, err("invalid json"))

            req.method == "GET" && req.path == "/tethering" -> hooks.tethering("info", JSONObject())
            req.method == "POST" && req.path == "/tethering/ensure" -> hooks.tethering("ensure", JSONObject())
            req.method == "POST" && req.path == "/tethering/restart" -> hooks.tethering("restart", JSONObject())
            req.method == "GET" && req.path == "/stb" -> hooks.stb("info", JSONObject())
            req.method == "POST" && req.path == "/stb/enable" -> parseBodyOrEmpty(req.body)?.let { hooks.stb("enable", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/stb/reapply" -> hooks.stb("reapply", JSONObject())
            req.method == "POST" && req.path == "/stb/cleanup" -> hooks.stb("cleanup", JSONObject())

            req.method == "GET" && req.path == "/adb" -> hooks.adb("info", JSONObject())
            req.method == "POST" && req.path == "/adb/repair" -> hooks.adb("repair", JSONObject())
            req.method == "POST" && req.path == "/adb/tcp/enable" -> parseBodyOrEmpty(req.body)?.let { hooks.adb("tcpEnable", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/adb/tcp/disable" -> hooks.adb("tcpDisable", JSONObject())

            req.method == "GET" && req.path == "/power" -> hooks.power("info", JSONObject())

            req.method == "GET" && req.path == "/notifications" -> hooks.notifications("info", JSONObject())
            req.method == "POST" && req.path == "/notifications/test" -> hooks.notifications("test", JSONObject())
            req.method == "POST" && req.path == "/notifications/telegram" -> parseBodyOrEmpty(req.body)?.let { hooks.notifications("telegram", it) } ?: Resp(400, err("invalid json"))

            req.method == "GET" && req.path == "/security" -> hooks.security("info", JSONObject())
            req.method == "POST" && req.path == "/security/scan" -> hooks.security("scan", JSONObject())
            req.method == "POST" && req.path == "/security/takeover" -> parseBodyOrEmpty(req.body)?.let { hooks.security("takeover", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/security/ai-scan" -> hooks.security("aiScan", JSONObject())
            req.method == "POST" && req.path == "/security/ai-config" -> parseBodyOrEmpty(req.body)?.let { hooks.security("aiConfig", it) } ?: Resp(400, err("invalid json"))

            req.method == "GET" && req.path == "/update" -> hooks.update("info", JSONObject())
            req.method == "POST" && req.path == "/update/check" -> hooks.update("check", JSONObject())
            req.method == "POST" && req.path == "/update/download" -> hooks.update("download", JSONObject())
            req.method == "POST" && req.path == "/update/install" -> hooks.update("install", JSONObject())

            req.method == "GET" && req.path == "/doctor" -> hooks.doctor("info", JSONObject())
            req.method == "POST" && req.path == "/doctor/run" -> hooks.doctor("run", JSONObject())
            req.method == "POST" && req.path == "/doctor/grant" -> hooks.doctor("grant", JSONObject())
            req.method == "POST" && req.path == "/doctor/launcher" -> hooks.doctor("launcher", JSONObject())

            req.method == "GET" && req.path == "/system" -> hooks.system("info", JSONObject())

            req.path in KNOWN_PATHS -> Resp(405, err("method not allowed"))
            else -> Resp(404, err("not found"))
        }
    }

    private fun parseApnBody(text: String): JSONObject? {
        return try {
            JSONObject(text)
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseBodyOrEmpty(text: String): JSONObject? =
        if (text.isBlank()) JSONObject() else parseApnBody(text)

    private class ConfigEditException(val code: Int, message: String) : RuntimeException(message)

    private fun applyConfigBody(text: String, onMutateConfig: (((Config) -> Config) -> Config)): Resp {
        val body = try {
            JSONObject(text)
        } catch (t: Throwable) {
            return Resp(400, err("invalid json: ${t.message}"))
        }
        // Password hanya bisa diubah lewat POST /password (dengan konfirmasi password lama).
        body.remove("httpApiPasswordHash")
        val newAiBase = body.optString("aiBaseUrl", "").trim()
        return try {
            val saved = onMutateConfig { live ->
                // Jangan izinkan apiKey tersimpan dikirim ke host AI baru tanpa diisi ulang.
                if (live.aiApiKey.isNotBlank() && body.has("aiBaseUrl") && !body.has("aiApiKey") &&
                    newAiBase != live.aiBaseUrl.trim()
                ) {
                    throw ConfigEditException(400, "Alamat Layanan AI berubah: isi ulang Kunci API AI")
                }
                val merged = try {
                    Config.fromJson(body, live).sanitized()
                } catch (t: Throwable) {
                    throw ConfigEditException(400, "invalid config: ${t.message ?: t.javaClass.simpleName}")
                }
                val errors = merged.validate()
                if (errors.isNotEmpty()) {
                    throw ConfigEditException(400, "invalid config: ${errors.joinToString("; ")}")
                }
                merged
            }
            Resp(200, JSONObject().put("ok", true).put("config", saved.toPublicJson()).toString())
        } catch (e: ConfigEditException) {
            Resp(e.code, err(e.message ?: "invalid config"))
        } catch (t: Throwable) {
            Resp(500, err("gagal menyimpan config: ${t.message ?: t.javaClass.simpleName}"))
        }
    }

    private fun friendlyLogJson(lines: List<String>): String {
        val arr = JSONArray()
        for (raw in lines) {
            val parts = raw.split(" | ", limit = 4)
            val stamp: String
            val level: String
            val tag: String
            val message: String
            if (parts.size == 4) {
                stamp = parts[0].trim()
                level = parts[1].trim()
                tag = parts[2].trim()
                message = parts[3]
            } else {
                stamp = ""
                level = "INFO"
                tag = ""
                message = raw
            }
            val time = when {
                stamp.length >= 19 -> stamp.substring(11, 19)
                stamp.length >= 8 -> stamp
                else -> ""
            }
            val friendly = if (tag.isNotEmpty()) LogFormatter.friendly(tag, message) else null
            arr.put(
                JSONObject()
                    .put("time", time)
                    .put("timeFull", stamp)
                    .put("level", level)
                    .put("tag", tag)
                    .put("message", message)
                    .put("friendly", friendly ?: JSONObject.NULL)
                    .put("raw", raw)
            )
        }
        return JSONObject().put("ok", true).put("count", arr.length()).put("entries", arr).toString()
    }

    /** Dashboard web self-contained (multi-tab, tema gelap) dari [DashboardHtml]. */
    private fun dashboardHtml(): String = DashboardHtml.content()

    private fun err(msg: String): String =
        JSONObject().put("ok", false).put("error", msg).toString()

    /** Daftar endpoint publik (dipakai GET /system dan dokumentasi). */
    val ENDPOINTS: List<String> = listOf(
        "GET /", "GET /dashboard", "GET /health",
        "GET /status", "POST /refresh", "GET /stats", "GET /version",
        "GET /config", "POST /config", "GET /config/export", "GET /config/defaults", "POST /config/import", "POST /config/reset",
        "POST /password", "GET /log", "GET /log/friendly", "GET /log/export",
        "POST /adbkey", "POST /reboot", "POST /airplane-test",
        "GET /recovery", "POST /service/start", "POST /service/stop", "POST /agent",
        "POST /probe", "GET /presets", "POST /preset",
        "GET /network", "POST /network/apply",
        "GET /apn", "POST /apn/save", "POST /apn/delete", "POST /apn/select", "POST /apn/restore",
        "GET /apn/presets", "POST /apn/preset", "POST /apn/backup", "GET /apn/export",
        "POST /apn/import", "POST /apn/guard",
        "GET /band", "POST /band/lock", "POST /band/rat", "POST /band/reset", "POST /band/engineer",
        "GET /tethering", "POST /tethering/ensure", "POST /tethering/restart",
        "GET /stb", "POST /stb/enable", "POST /stb/reapply", "POST /stb/cleanup",
        "GET /adb", "POST /adb/repair", "POST /adb/tcp/enable", "POST /adb/tcp/disable",
        "GET /power",
        "GET /notifications", "POST /notifications/test", "POST /notifications/telegram",
        "GET /security", "POST /security/scan", "POST /security/takeover",
        "POST /security/ai-scan", "POST /security/ai-config",
        "GET /update", "POST /update/check", "POST /update/download", "POST /update/install",
        "GET /doctor", "POST /doctor/run", "POST /doctor/grant", "POST /doctor/launcher",
        "GET /system"
    )

    private val KNOWN_PATHS: Set<String> = ENDPOINTS.map { it.substringAfter(' ') }.toSet()
}

class HttpApi(
    private val context: Context,
    private val onRefresh: () -> Unit,
    private val onAdbKey: (String) -> Boolean = { false },
    private val onReboot: () -> Boolean = { false },
    private val onAirplaneTest: () -> Boolean = { false },
    private val versionInfo: () -> JSONObject = { JSONObject() },
    private val statsInfo: () -> JSONObject = { JSONObject() },
    private val onApn: ((String, JSONObject) -> HttpRouter.Resp)? = null,
    private val onBand: ((String, JSONObject) -> HttpRouter.Resp)? = null,
    private val headerTimeoutMs: Int = 10_000,
    maxClients: Int = 8,
    rateLimitPerMinute: Int = 240,
    rateLimitWindowMs: Long = 60_000L,
    private val hooks: ApiHooks? = null,
    private val refreshReject: (() -> String?)? = null
) {
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var thread: Thread? = null
    @Volatile private var running = false
    private val lifecycleLock = Any()
    private val clientSlots = Semaphore(maxClients.coerceAtLeast(1))
    private val rateLimiter = IpRateLimiter(rateLimitPerMinute, rateLimitWindowMs)

    fun isRunning(): Boolean = running

    fun start(port: Int): Boolean {
        synchronized(lifecycleLock) {
            stopLocked()
            return try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress("0.0.0.0", port), 8)
                serverSocket = ss
                running = true
                val t = Thread { acceptLoop(ss) }
                t.isDaemon = true
                t.start()
                thread = t
                AgentLog.i("HTTP", "listening 0.0.0.0:$port")
                true
            } catch (t: Throwable) {
                running = false
                AgentLog.w("HTTP", "bind port $port gagal: ${t.message}")
                false
            }
        }
    }

    fun stop() {
        synchronized(lifecycleLock) {
            stopLocked()
        }
    }

    private fun stopLocked() {
        running = false
        val ss = serverSocket
        serverSocket = null
        try {
            ss?.close()
        } catch (_: Throwable) {
        }
        val t = thread
        thread = null
        if (t != null && t !== Thread.currentThread()) {
            try {
                t.join(1_500L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
    }

    private fun acceptLoop(ss: ServerSocket) {
        // Loop terikat pada socket generasi sendiri; restart port tidak boleh
        // menghidupkan kembali accept() atas socket lama yang sudah ditutup.
        while (running && serverSocket === ss && !ss.isClosed) {
            try {
                val c = ss.accept()
                if (!running || serverSocket !== ss) {
                    try {
                        c.close()
                    } catch (_: Throwable) {
                    }
                    break
                }
                if (!clientSlots.tryAcquire()) {
                    try {
                        c.close()
                    } catch (_: Throwable) {
                    }
                    continue
                }
                val worker = Thread {
                    try {
                        handleClient(c)
                    } finally {
                        clientSlots.release()
                    }
                }
                worker.isDaemon = true
                try {
                    c.soTimeout = headerTimeoutMs.coerceIn(100, 60_000)
                    worker.start()
                } catch (t: Throwable) {
                    clientSlots.release()
                    try {
                        c.close()
                    } catch (_: Throwable) {
                    }
                    throw t
                }
            } catch (t: Throwable) {
                if (!running || serverSocket !== ss || ss.isClosed) break
                AgentLog.w("HTTP", "accept: ${t.message}")
            }
        }
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            try {
                val input = sock.getInputStream()
                val out = sock.getOutputStream()
                val ip = try {
                    sock.inetAddress?.hostAddress ?: "unknown"
                } catch (_: Throwable) {
                    "unknown"
                }
                if (!rateLimiter.allow(ip)) {
                    writeResponse(out, 429, "{\"ok\":false,\"error\":\"rate limit\"}")
                    return
                }
                val timeoutMs = headerTimeoutMs.coerceIn(100, 60_000).toLong()
                val headerDeadline = System.nanoTime() + timeoutMs * 1_000_000L
                val raw = readRaw(input, MAX_HEADER, headerDeadline)
                val sep = findHeaderEnd(raw)
                if (sep < 0) {
                    writeResponse(out, 400, "{\"ok\":false,\"error\":\"bad request\"}")
                    return
                }
                val headStr = String(raw, 0, sep, Charsets.ISO_8859_1)
                val already = raw.copyOfRange(sep + 4, raw.size)
                val probeReq = HttpRouter.parse(headStr + "\r\n\r\n")
                if (probeReq == null) {
                    writeResponse(out, 400, "{\"ok\":false,\"error\":\"bad request\"}")
                    return
                }
                val len = probeReq.headers["content-length"]?.toIntOrNull() ?: 0
                val maxBody = maxBodyFor(probeReq.path)
                if (len < 0 || len > maxBody) {
                    writeResponse(out, 413, "{\"ok\":false,\"error\":\"body too large\"}")
                    return
                }
                val bodyBytes = ByteArray(len)
                val fromAlready = minOf(already.size, bodyBytes.size)
                if (fromAlready > 0) System.arraycopy(already, 0, bodyBytes, 0, fromAlready)
                var read = fromAlready
                val bodyDeadline = System.nanoTime() + timeoutMs * 1_000_000L
                while (read < bodyBytes.size) {
                    if (System.nanoTime() > bodyDeadline) {
                        writeResponse(out, 400, "{\"ok\":false,\"error\":\"body timeout\"}")
                        return
                    }
                    val n = input.read(bodyBytes, read, bodyBytes.size - read)
                    if (n < 0) break
                    read += n
                }
                if (read < bodyBytes.size) {
                    writeResponse(out, 400, "{\"ok\":false,\"error\":\"incomplete body\"}")
                    return
                }
                val req = HttpRouter.parse(headStr + "\r\n\r\n" + String(bodyBytes, 0, read, Charsets.UTF_8))
                if (req == null) {
                    writeResponse(out, 400, "{\"ok\":false,\"error\":\"bad request\"}")
                    return
                }
                val resp = try {
                    HttpRouter.route(
                        req = req,
                        expectedPasswordHash = ConfigStore.get().httpApiPasswordHash,
                        status = { AgentState.snapshot().put("stats", Stats.snapshot()) },
                        config = { ConfigStore.get() },
                        onRefresh = { onRefresh() },
                        onSaveConfig = { ConfigStore.updateChecked(it) },
                        onMutateConfig = { transform -> ConfigStore.mutateChecked(transform) },
                        logTail = { n -> AgentLog.tail(n) },
                        onAdbKey = { key -> onAdbKey(key) },
                        versionInfo = { versionInfo() },
                        statsInfo = { statsInfo() },
                        onReboot = { onReboot() },
                        onAirplaneTest = { onAirplaneTest() },
                        onApn = { action, body ->
                            onApn?.invoke(action, body)
                                ?: HttpRouter.Resp(
                                    503,
                                    JSONObject().put("ok", false).put("error", "APN manager tidak tersedia").toString()
                                )
                        },
                        onBand = { action, body ->
                            onBand?.invoke(action, body)
                                ?: HttpRouter.Resp(
                                    503,
                                    JSONObject().put("ok", false).put("error", "Band manager tidak tersedia").toString()
                                )
                        },
                        hooks = hooks ?: ApiHooks(),
                        refreshReject = { refreshReject?.invoke() }
                    )
                } catch (t: Throwable) {
                    AgentLog.e(
                        "HTTP",
                        "route error: ${t.javaClass.name}: ${t.message}\n" +
                            t.stackTrace.take(8).joinToString("\n") { "  at $it" }
                    )
                    HttpRouter.Resp(500, "{\"ok\":false,\"error\":\"internal error\"}")
                }
                writeResponse(out, resp.code, resp.body, resp.contentType, resp.headers)
            } catch (t: Throwable) {
                AgentLog.w("HTTP", "client error: ${t.javaClass.simpleName}: ${t.message}")
                try {
                    writeResponse(sock.getOutputStream(), 500, "{\"ok\":false,\"error\":\"internal error\"}")
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun readRaw(input: InputStream, max: Int, deadlineNanos: Long): ByteArray {
        val buf = ByteArrayOutputStream()
        var last4 = 0
        while (buf.size() < max) {
            if (System.nanoTime() > deadlineNanos) break
            val b = input.read()
            if (b < 0) break
            buf.write(b)
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break
        }
        return buf.toByteArray()
    }

    private fun findHeaderEnd(b: ByteArray): Int {
        for (i in 0..b.size - 4) {
            if (b[i] == 13.toByte() && b[i + 1] == 10.toByte() && b[i + 2] == 13.toByte() && b[i + 3] == 10.toByte()) return i
        }
        return -1
    }

    private fun writeResponse(
        out: OutputStream,
        code: Int,
        body: String,
        contentType: String = "application/json; charset=utf-8",
        headers: Map<String, String> = emptyMap()
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val status = when (code) {
            200 -> "OK"
            202 -> "Accepted"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            409 -> "Conflict"
            413 -> "Payload Too Large"
            429 -> "Too Many Requests"
            502 -> "Bad Gateway"
            else -> "Error"
        }
        val head = StringBuilder()
        head.append("HTTP/1.1 $code $status\r\n")
        head.append("Content-Type: $contentType\r\n")
        head.append("Content-Length: ${bytes.size}\r\n")
        head.append("Connection: close\r\n")
        for ((k, v) in headers) {
            if (k.none { it == '\r' || it == '\n' } && v.none { it == '\r' || it == '\n' }) {
                head.append("$k: $v\r\n")
            }
        }
        head.append("\r\n")
        try {
            out.write(head.toString().toByteArray(Charsets.US_ASCII))
            out.write(bytes)
            out.flush()
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val MAX_BODY = 8 * 1024
        private const val MAX_BODY_LARGE = 300 * 1024
        private const val MAX_HEADER = 16 * 1024

        /** Impor config/APN dibatasi 256 KB oleh modul; 300 KB memberi ruang amplop JSON. */
        private fun maxBodyFor(path: String): Int = when (path) {
            "/config", "/config/import", "/apn/import" -> MAX_BODY_LARGE
            else -> MAX_BODY
        }
    }
}
