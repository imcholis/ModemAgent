package com.modemagent.net

import com.modemagent.core.Config
import com.modemagent.core.PasswordAuth
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpRouterFullApiTest {
    private val password = "pw123456"
    private val hash = PasswordAuth.createHash(password, iterations = 1_000)
    private val baseCfg = Config.DEFAULTS.copy(httpApiPasswordHash = hash)

    private fun req(method: String, path: String, body: String = "", auth: Boolean = true): HttpRouter.Req {
        val sb = StringBuilder("$method $path HTTP/1.1\r\n")
        if (auth) sb.append("X-Password: $password\r\n")
        if (body.isNotEmpty()) sb.append("Content-Length: ${body.toByteArray(Charsets.UTF_8).size}\r\n")
        sb.append("\r\n")
        sb.append(body)
        return HttpRouter.parse(sb.toString())!!
    }

    private class Recorder {
        val calls = ArrayList<String>()
        val bodies = HashMap<String, JSONObject>()

        private fun hook(domain: String): (String, JSONObject) -> HttpRouter.Resp = { action, body ->
            calls.add("$domain:$action")
            bodies["$domain:$action"] = body
            HttpRouter.Resp(200, JSONObject().put("ok", true).put("action", action).put("domain", domain).toString())
        }

        fun hooks(): ApiHooks = ApiHooks(
            service = hook("service"),
            network = hook("network"),
            tethering = hook("tethering"),
            stb = hook("stb"),
            adb = hook("adb"),
            power = hook("power"),
            notifications = hook("notifications"),
            security = hook("security"),
            update = hook("update"),
            doctor = hook("doctor"),
            system = hook("system")
        )
    }

    private fun route(
        r: HttpRouter.Req,
        hooks: ApiHooks = ApiHooks(),
        cfg: Config = baseCfg,
        onSave: (Config) -> Config = { it },
        log: (Int) -> List<String> = { emptyList() },
        apn: ((String, JSONObject) -> HttpRouter.Resp)? = null,
        band: ((String, JSONObject) -> HttpRouter.Resp)? = null
    ): HttpRouter.Resp = HttpRouter.route(
        req = r,
        expectedPasswordHash = hash,
        status = { JSONObject().put("phase", "MONITOR") },
        config = { cfg },
        onRefresh = {},
        onSaveConfig = onSave,
        logTail = log,
        onApn = apn ?: { _, _ -> HttpRouter.Resp(503, "{\"ok\":false,\"error\":\"APN manager tidak tersedia\"}") },
        onBand = band ?: { _, _ -> HttpRouter.Resp(503, "{\"ok\":false,\"error\":\"Band manager tidak tersedia\"}") },
        hooks = hooks
    )

    @Test
    fun allNewEndpointsRequirePassword() {
        val routes = listOf(
            "GET" to "/recovery", "GET" to "/presets", "POST" to "/service/start", "POST" to "/service/stop",
            "POST" to "/agent", "POST" to "/probe", "POST" to "/preset",
            "GET" to "/network", "POST" to "/network/apply",
            "GET" to "/apn/presets", "POST" to "/apn/preset", "POST" to "/apn/backup",
            "GET" to "/apn/export", "POST" to "/apn/import", "POST" to "/apn/guard",
            "POST" to "/band/engineer",
            "GET" to "/tethering", "POST" to "/tethering/ensure", "POST" to "/tethering/restart",
            "GET" to "/stb", "POST" to "/stb/enable", "POST" to "/stb/reapply", "POST" to "/stb/cleanup",
            "GET" to "/adb", "POST" to "/adb/repair", "POST" to "/adb/tcp/enable", "POST" to "/adb/tcp/disable",
            "GET" to "/power",
            "GET" to "/notifications", "POST" to "/notifications/test", "POST" to "/notifications/telegram",
            "GET" to "/security", "POST" to "/security/scan", "POST" to "/security/takeover",
            "POST" to "/security/ai-scan", "POST" to "/security/ai-config",
            "GET" to "/update", "POST" to "/update/check", "POST" to "/update/download", "POST" to "/update/install",
            "GET" to "/doctor", "POST" to "/doctor/run", "POST" to "/doctor/grant", "POST" to "/doctor/launcher",
            "GET" to "/system", "GET" to "/config/export", "POST" to "/config/import", "POST" to "/config/reset",
            "GET" to "/log/friendly", "GET" to "/log/export"
        )
        for ((method, path) in routes) {
            val resp = route(req(method, path, "{}", auth = false))
            assertEquals("$method $path harus 401 tanpa password", 401, resp.code)
        }
    }

    @Test
    fun newEndpointsMapToDomainHookActionsAndBodies() {
        val rec = Recorder()
        val hooks = rec.hooks()
        val cases = listOf(
            Triple("GET", "/recovery", null) to "service:info",
            Triple("GET", "/presets", null) to "service:presets",
            Triple("POST", "/service/start", "") to "service:start",
            Triple("POST", "/service/stop", "") to "service:stop",
            Triple("POST", "/probe", "") to "service:probe",
            Triple("GET", "/network", null) to "network:info",
            Triple("POST", "/network/apply", "") to "network:apply",
            Triple("GET", "/tethering", null) to "tethering:info",
            Triple("POST", "/tethering/ensure", "") to "tethering:ensure",
            Triple("POST", "/tethering/restart", "") to "tethering:restart",
            Triple("GET", "/stb", null) to "stb:info",
            Triple("POST", "/stb/reapply", "") to "stb:reapply",
            Triple("POST", "/stb/cleanup", "") to "stb:cleanup",
            Triple("GET", "/adb", null) to "adb:info",
            Triple("POST", "/adb/repair", "") to "adb:repair",
            Triple("POST", "/adb/tcp/disable", "") to "adb:tcpDisable",
            Triple("GET", "/power", null) to "power:info",
            Triple("GET", "/notifications", null) to "notifications:info",
            Triple("POST", "/notifications/test", "") to "notifications:test",
            Triple("GET", "/security", null) to "security:info",
            Triple("POST", "/security/scan", "") to "security:scan",
            Triple("POST", "/security/ai-scan", "") to "security:aiScan",
            Triple("GET", "/update", null) to "update:info",
            Triple("POST", "/update/check", "") to "update:check",
            Triple("POST", "/update/download", "") to "update:download",
            Triple("POST", "/update/install", "") to "update:install",
            Triple("GET", "/doctor", null) to "doctor:info",
            Triple("POST", "/doctor/run", "") to "doctor:run",
            Triple("POST", "/doctor/grant", "") to "doctor:grant",
            Triple("POST", "/doctor/launcher", "") to "doctor:launcher",
            Triple("GET", "/system", null) to "system:info"
        )
        for ((spec, expected) in cases) {
            val (method, path, body) = spec
            val resp = route(req(method, path, body ?: ""), hooks = hooks)
            assertEquals("route $method $path", 200, resp.code)
            assertTrue("hook $expected terpanggil untuk $method $path, calls=${rec.calls}", rec.calls.contains(expected))
        }

        // Body diteruskan apa adanya untuk aksi ber-body.
        val bodyCases = listOf(
            Triple("POST", "/agent", "{\"enabled\":false}") to "service:agent",
            Triple("POST", "/preset", "{\"name\":\"hemat\"}") to "service:preset",
            Triple("POST", "/stb/enable", "{\"enabled\":true}") to "stb:enable",
            Triple("POST", "/adb/tcp/enable", "{\"port\":5555}") to "adb:tcpEnable",
            Triple("POST", "/notifications/telegram", "{\"botToken\":\"123:abc\"}") to "notifications:telegram",
            Triple("POST", "/security/takeover", "{\"all\":true}") to "security:takeover",
            Triple("POST", "/security/ai-config", "{\"model\":\"m1\"}") to "security:aiConfig"
        )
        for ((spec, expected) in bodyCases) {
            val (method, path, body) = spec
            val resp = route(req(method, path, body), hooks = hooks)
            assertEquals("route $method $path", 200, resp.code)
            assertNotNull("body $expected tersimpan", rec.bodies[expected])
        }
        assertEquals(false, rec.bodies["service:agent"]!!.getBoolean("enabled"))
        assertEquals("hemat", rec.bodies["service:preset"]!!.getString("name"))
        assertEquals(true, rec.bodies["stb:enable"]!!.getBoolean("enabled"))
        assertEquals(5555, rec.bodies["adb:tcpEnable"]!!.getInt("port"))
        assertEquals(true, rec.bodies["security:takeover"]!!.getBoolean("all"))
    }

    @Test
    fun apnAndBandExtendedRoutesForwardToCallbacks() {
        val apnCalls = ArrayList<String>()
        val apnBody = HashMap<String, JSONObject>()
        val apn: (String, JSONObject) -> HttpRouter.Resp = { action, body ->
            apnCalls.add(action)
            apnBody[action] = body
            HttpRouter.Resp(200, JSONObject().put("ok", true).put("action", action).toString())
        }
        val bandCalls = ArrayList<String>()
        val band: (String, JSONObject) -> HttpRouter.Resp = { action, body ->
            bandCalls.add(action)
            HttpRouter.Resp(200, JSONObject().put("ok", true).put("action", action).toString())
        }
        assertEquals(200, route(req("GET", "/apn/presets"), apn = apn).code)
        assertEquals(200, route(req("POST", "/apn/preset", "{\"index\":0}"), apn = apn).code)
        assertEquals(200, route(req("POST", "/apn/backup"), apn = apn).code)
        assertEquals(200, route(req("GET", "/apn/export"), apn = apn).code)
        assertEquals(200, route(req("POST", "/apn/import", "{\"schema\":1,\"apns\":[]}"), apn = apn).code)
        assertEquals(200, route(req("POST", "/apn/guard", "{\"enabled\":true}"), apn = apn).code)
        assertEquals(listOf("presets", "preset", "backup", "export", "import", "guard"), apnCalls)
        assertEquals(0, apnBody["preset"]!!.getInt("index"))
        assertEquals(1, apnBody["import"]!!.getInt("schema"))
        assertEquals(true, apnBody["guard"]!!.getBoolean("enabled"))

        assertEquals(200, route(req("POST", "/band/engineer"), band = band).code)
        assertEquals(listOf("engineer"), bandCalls)

        // invalid JSON tetap 400
        assertEquals(400, route(req("POST", "/apn/preset", "not-json"), apn = apn).code)
        assertEquals(400, route(req("POST", "/apn/import", "not-json"), apn = apn).code)
        assertEquals(400, route(req("POST", "/apn/guard", "not-json"), apn = apn).code)
    }

    @Test
    fun newEndpointsWrongMethodAre405AndUnknownIs404() {
        val wrong = listOf(
            "POST" to "/recovery", "GET" to "/agent", "GET" to "/service/start",
            "GET" to "/preset", "GET" to "/network/apply", "GET" to "/apn/presets-blah",
            "GET" to "/tethering/ensure", "GET" to "/stb/enable", "GET" to "/adb/repair",
            "GET" to "/notifications/test", "GET" to "/security/scan", "GET" to "/update/check",
            "GET" to "/doctor/run", "POST" to "/system"
        )
        for ((method, path) in wrong) {
            if (path == "/apn/presets-blah") {
                assertEquals("unknown path harus 404", 404, route(req(method, path)).code)
            } else {
                assertEquals("$method $path harus 405", 405, route(req(method, path)).code)
            }
        }
    }

    @Test
    fun invalidJsonBodiesReturn400() {
        val rec = Recorder()
        val hooks = rec.hooks()
        val paths = listOf(
            "/agent", "/preset", "/stb/enable", "/adb/tcp/enable",
            "/notifications/telegram", "/security/takeover", "/security/ai-config"
        )
        for (p in paths) {
            val resp = route(req("POST", p, "not-json"), hooks = hooks)
            assertEquals("$p invalid JSON harus 400", 400, resp.code)
            assertTrue(JSONObject(resp.body).getBoolean("ok").not())
        }
    }

    @Test
    fun defaultHooksReturn503() {
        val getPaths = listOf(
            "/recovery", "/network", "/tethering", "/stb", "/adb", "/power",
            "/notifications", "/security", "/update", "/doctor", "/system"
        )
        for (p in getPaths) {
            val resp = route(req("GET", p))
            assertEquals("$p tanpa hook harus 503", 503, resp.code)
            assertFalse(JSONObject(resp.body).getBoolean("ok"))
        }
    }

    @Test
    fun configImportAndResetPreservePasswordHashAndSecrets() {
        val full = baseCfg.copy(
            failuresBeforeRefresh = 9,
            telegramBotToken = "123:secret-token",
            telegramChatId = "999",
            aiApiKey = "sk-secret-key",
            aiBaseUrl = "https://api.example.com/v1",
            updateUrl = "https://example.com/update.json"
        )
        var saved: Config? = null
        val importBody = "{\"httpApiPasswordHash\":\"garbage\",\"failuresBeforeRefresh\":5,\"telegramBotToken\":\"123:new-token\"}"
        val imported = route(req("POST", "/config/import", importBody), cfg = full, onSave = { saved = it; it })
        assertEquals(200, imported.code)
        assertEquals(hash, saved!!.httpApiPasswordHash)
        assertEquals(5, saved!!.failuresBeforeRefresh)
        assertEquals("123:new-token", saved!!.telegramBotToken)
        val importedText = imported.body
        assertFalse(importedText.contains(hash))
        assertFalse(importedText.contains("123:new-token"))
        assertFalse(importedText.contains("sk-secret-key"))

        saved = null
        val reset = route(req("POST", "/config/reset"), cfg = full, onSave = { saved = it; it })
        assertEquals(200, reset.code)
        assertEquals(hash, saved!!.httpApiPasswordHash)
        assertEquals(Config.DEFAULTS.failuresBeforeRefresh, saved!!.failuresBeforeRefresh)
        assertEquals(Config.DEFAULTS.telegramBotToken, saved!!.telegramBotToken)
        assertEquals(Config.DEFAULTS.aiApiKey, saved!!.aiApiKey)
        assertFalse(reset.body.contains(hash))
        assertFalse(reset.body.contains("123:secret-token"))
        assertFalse(reset.body.contains("sk-secret-key"))
    }

    @Test
    fun configExportRedactsSecrets() {
        val full = baseCfg.copy(
            telegramBotToken = "123:secret-token",
            telegramChatId = "999",
            aiApiKey = "sk-secret-key"
        )
        val resp = route(req("GET", "/config/export"), cfg = full)
        assertEquals(200, resp.code)
        assertFalse(resp.body.contains(hash))
        assertFalse(resp.body.contains("123:secret-token"))
        assertFalse(resp.body.contains("999"))
        assertFalse(resp.body.contains("sk-secret-key"))
        val parsed = JSONObject(resp.body)
        assertTrue(parsed.has("hosts"))
        assertTrue(parsed.getBoolean("enabled"))
    }

    @Test
    fun refreshRejectsWhenPrecheckFails() {
        var called = false
        val resp = HttpRouter.route(
            req = req("POST", "/refresh"),
            expectedPasswordHash = hash,
            status = { JSONObject() },
            config = { baseCfg },
            onRefresh = { called = true },
            onSaveConfig = { it },
            logTail = { emptyList() },
            refreshReject = { "Agent dijeda (config.enabled=false)" }
        )
        assertEquals(409, resp.code)
        assertFalse(called)
        assertTrue(JSONObject(resp.body).getString("error").contains("dijeda"))
    }

    @Test
    fun configSaveFailureReturns500() {
        val failing: (Config) -> Config = { throw java.io.IOException("disk penuh") }
        val save = route(req("POST", "/config", "{\"failuresBeforeRefresh\":4}"), onSave = failing)
        assertEquals(500, save.code)
        assertFalse(JSONObject(save.body).getBoolean("ok"))
        assertTrue(save.body.contains("gagal menyimpan config"))
        val reset = route(req("POST", "/config/reset"), onSave = failing)
        assertEquals(500, reset.code)
        val pwd = route(
            req("POST", "/password", "{\"oldPassword\":\"$password\",\"newPassword\":\"newpass1\"}"),
            onSave = failing
        )
        assertEquals(500, pwd.code)
    }

    @Test
    fun configCannotChangeAiBaseUrlWithoutNewKey() {
        val full = baseCfg.copy(aiBaseUrl = "https://api.example.com/v1", aiApiKey = "sk-secret-key")
        var saved: Config? = null
        val blocked = route(
            req("POST", "/config", "{\"aiBaseUrl\":\"https://evil.example.com/v1\"}"),
            cfg = full,
            onSave = { saved = it; it }
        )
        assertEquals(400, blocked.code)
        assertTrue(saved == null)
        assertTrue(blocked.body.contains("Kunci API AI"))
        val allowed = route(
            req("POST", "/config", "{\"aiBaseUrl\":\"https://evil.example.com/v1\",\"aiApiKey\":\"sk-new\"}"),
            cfg = full,
            onSave = { saved = it; it }
        )
        assertEquals(200, allowed.code)
        assertEquals("sk-new", saved!!.aiApiKey)
    }

    @Test
    fun apnExportResponseIsNotCacheable() {
        val resp = route(req("GET", "/apn/export"), apn = { _, _ -> HttpRouter.Resp(200, "{}") })
        assertEquals(200, resp.code)
        assertEquals("no-store", resp.headers["Cache-Control"])
    }

    @Test
    fun configImportBodyOver256KbRejected() {
        val body = "{" + " ".repeat(262_144) + "}"
        val resp = route(req("POST", "/config/import", body))
        assertEquals(413, resp.code)
    }

    @Test
    fun configDefaultsRouteReturnsDefaultsWithoutSecrets() {
        val full = baseCfg.copy(telegramBotToken = "123:secret-token", aiApiKey = "sk-secret-key")
        val resp = route(req("GET", "/config/defaults"), cfg = full)
        assertEquals(200, resp.code)
        val body = JSONObject(resp.body)
        assertEquals(Config.DEFAULTS.failuresBeforeRefresh, body.getInt("failuresBeforeRefresh"))
        assertFalse(resp.body.contains("secret"))
        assertFalse(body.has("httpApiPasswordHash"))
        assertEquals("no-store", resp.headers["Cache-Control"])
    }

    @Test
    fun logFriendlyParsesAndExportReturnsPlainText() {
        val lines = listOf(
            "2026-12-27 01:02:03.456 | INFO  | REFRESH | mulai (trigger=manual, mode=v1)",
            "2026-12-27 01:02:04.000 | INFO  | CFG | config updated (hosts=[1.1.1.1], interval=10000ms, fails=2)",
            "2026-12-27 01:02:05.000 | WARN  | NET | internet DOWN (timeout)"
        )
        val resp = route(req("GET", "/log/friendly?lines=10"), log = { lines })
        assertEquals(200, resp.code)
        val body = JSONObject(resp.body)
        assertEquals(true, body.getBoolean("ok"))
        val entries = body.getJSONArray("entries")
        assertEquals(3, entries.length())
        val first = entries.getJSONObject(0)
        assertEquals("01:02:03", first.getString("time"))
        assertEquals("INFO", first.getString("level"))
        assertEquals("REFRESH", first.getString("tag"))
        assertEquals("mulai (trigger=manual, mode=v1)", first.getString("friendly"))
        assertEquals("2026-12-27 01:02:03.456 | INFO  | REFRESH | mulai (trigger=manual, mode=v1)", first.getString("raw"))
        assertEquals(JSONObject.NULL, entries.getJSONObject(1).get("friendly"))
        assertTrue(entries.getJSONObject(2).getString("friendly").contains("waktu habis"))

        val raw = route(req("GET", "/log?lines=2"), log = { n -> lines.take(n) })
        assertEquals(200, raw.code)
        assertEquals(2, JSONObject(raw.body).getJSONArray("log").length())

        val exported = route(req("GET", "/log/export"), log = { lines })
        assertEquals(200, exported.code)
        assertTrue(exported.contentType.startsWith("text/plain"))
        assertTrue(exported.body.contains("REFRESH"))
        assertEquals(lines.joinToString("\n"), exported.body)
    }
}
