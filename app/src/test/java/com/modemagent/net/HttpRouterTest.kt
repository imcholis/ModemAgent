package com.modemagent.net

import com.modemagent.core.Config
import com.modemagent.core.PasswordAuth
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpRouterTest {
    private val password = "pw123456"
    private val passwordHash = PasswordAuth.createHash(password, iterations = 1_000)
    private val cfg = Config.DEFAULTS.copy(httpApiPasswordHash = passwordHash, httpApiPort = 8080)

    private fun status() = JSONObject().put("internetOk", true).put("phase", "MONITOR")

    @Test
    fun parsesRequestLineHeadersAndQuery() {
        val raw = "GET /status?token=abc&lines=5 HTTP/1.1\r\nHost: 192.168.42.129\r\nX-Password: zzz\r\n\r\n"
        val req = HttpRouter.parse(raw)
        assertNotNull(req)
        assertEquals("GET", req!!.method)
        assertEquals("/status", req.path)
        assertEquals("abc", req.query["token"])
        assertEquals("5", req.query["lines"])
        assertEquals("zzz", req.headers["x-password"])
    }

    @Test
    fun parsesBody() {
        val raw = "POST /config HTTP/1.1\r\nContent-Length: 11\r\n\r\n{\"enabled\":1}"
        val req = HttpRouter.parse(raw)!!
        assertEquals("POST", req.method)
        assertEquals("{\"enabled\":1}", req.body)
    }

    @Test
    fun passwordComparisonVerifiesHash() {
        assertTrue(HttpRouter.passwordMatches(passwordHash, password))
        assertFalse(HttpRouter.passwordMatches(passwordHash, "wrong"))
        assertFalse(HttpRouter.passwordMatches(passwordHash, ""))
        assertFalse(HttpRouter.passwordMatches("", password))
    }

    @Test
    fun unauthorizedWithoutToken() {
        val req = HttpRouter.parse("GET /status HTTP/1.1\r\n\r\n")!!
        val resp = route(req)
        assertEquals(401, resp.code)
    }

    @Test
    fun healthNeedsNoToken() {
        val resp = route(HttpRouter.parse("GET /health HTTP/1.1\r\n\r\n")!!)
        assertEquals(200, resp.code)
        assertTrue(resp.body.contains("\"ok\":true"))
    }

    @Test
    fun statusReturnsStateAndPublicConfig() {
        val resp = route(HttpRouter.parse("GET /status HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!)
        assertEquals(200, resp.code)
        val body = JSONObject(resp.body)
        assertEquals(true, body.getBoolean("internetOk"))
        assertTrue(body.has("config"))
        assertFalse(body.getJSONObject("config").has("httpApiPasswordHash"))
        assertTrue(body.getJSONArray("log").length() >= 0)
    }

    @Test
    fun refreshInvokesCallback() {
        var called = false
        val resp = HttpRouter.route(
            HttpRouter.parse("POST /refresh HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { cfg }, { called = true }, { it }, { emptyList() }
        )
        assertEquals(202, resp.code)
        assertTrue(called)
    }

    @Test
    fun configPostMergesAndSaves() {
        var saved: Config? = null
        val body = "{\"failuresBeforeRefresh\":4}"
        val req = HttpRouter.parse("POST /config HTTP/1.1\r\nX-Password: pw123456\r\n\r\n$body")!!
        val resp = HttpRouter.route(req, passwordHash, { status() }, { cfg }, {}, { c -> saved = c; c }, { emptyList() })
        assertEquals(200, resp.code)
        assertEquals(4, saved!!.failuresBeforeRefresh)
        assertEquals(cfg.hosts, saved!!.hosts)
    }

    @Test
    fun invalidConfigBodyIs400() {
        val req = HttpRouter.parse("POST /config HTTP/1.1\r\nX-Password: pw123456\r\n\r\nnot-json")!!
        val resp = HttpRouter.route(req, passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() })
        assertEquals(400, resp.code)
    }

    @Test
    fun wrongMethodAndUnknownPath() {
        val wrong = route(HttpRouter.parse("PUT /status HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!)
        assertEquals(405, wrong.code)
        val missing = route(HttpRouter.parse("GET /nope HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!)
        assertEquals(404, missing.code)
    }

    @Test
    fun adbKeyRouteValidatesAndInstalls() {
        val key = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIGxj+1x7Q0lFvJ2y3j0m0dH2k8bq6oQe3V0mYy8kqWc0 test@laptop"
        var installed = ""
        val ok = HttpRouter.route(
            HttpRouter.parse("POST /adbkey HTTP/1.1\r\nX-Password: pw123456\r\n\r\n$key")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            onAdbKey = { k -> installed = k; true }
        )
        assertEquals(200, ok.code)
        assertEquals(key, installed)

        val bad = HttpRouter.route(
            HttpRouter.parse("POST /adbkey HTTP/1.1\r\nX-Password: pw123456\r\n\r\nnot a key")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() }
        )
        assertEquals(400, bad.code)

        val noAuth = HttpRouter.route(
            HttpRouter.parse("POST /adbkey HTTP/1.1\r\n\r\n$key")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() }
        )
        assertEquals(401, noAuth.code)
    }

    @Test
    fun dashboardNeedsNoToken() {
        val resp = route(HttpRouter.parse("GET / HTTP/1.1\r\n\r\n")!!)
        assertEquals(200, resp.code)
        assertTrue(resp.contentType.startsWith("text/html"))
        assertTrue(resp.body.contains("Modem Agent"))
        assertTrue(resp.body.contains("Password API"))
        assertTrue(resp.body.contains("Ubah Password API"))
        assertTrue(resp.body.contains("X-Password"))
        assertTrue(resp.body.contains("changePwd()"))
        assertFalse("web UI tidak boleh punya tombol reset", resp.body.contains("/password/reset"))
        assertFalse("dashboard tidak boleh memakai X-Token lagi", resp.body.contains("X-Token"))
    }

    @Test
    fun versionAndStatsRoutes() {
        assertEquals(401, route(HttpRouter.parse("GET /version HTTP/1.1\r\n\r\n")!!).code)
        assertEquals(401, route(HttpRouter.parse("GET /stats HTTP/1.1\r\n\r\n")!!).code)

        val version = HttpRouter.route(
            HttpRouter.parse("GET /version HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            versionInfo = { JSONObject().put("versionName", "1.1.0").put("versionCode", 5) }
        )
        assertEquals(200, version.code)
        val v = JSONObject(version.body)
        assertEquals("1.1.0", v.getString("versionName"))
        assertEquals(5, v.getInt("versionCode"))
        assertEquals(true, v.getBoolean("ok"))

        val stats = HttpRouter.route(
            HttpRouter.parse("GET /stats HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            statsInfo = { JSONObject().put("refreshTotal", 3) }
        )
        assertEquals(3, JSONObject(stats.body).getInt("refreshTotal"))
    }

    @Test
    fun rebootAndAirplaneTestRoutes() {
        var rebooted = false
        val ok = HttpRouter.route(
            HttpRouter.parse("POST /reboot HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            onReboot = { rebooted = true; true }
        )
        assertEquals(202, ok.code)
        assertTrue(rebooted)

        val denied = HttpRouter.route(
            HttpRouter.parse("POST /reboot HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            onReboot = { false }
        )
        assertEquals(403, denied.code)

        val ap = HttpRouter.route(
            HttpRouter.parse("POST /airplane-test HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            onAirplaneTest = { true }
        )
        assertEquals(202, ap.code)

        assertEquals(405, route(HttpRouter.parse("GET /reboot HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!).code)
        assertEquals(405, route(HttpRouter.parse("GET /airplane-test HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!).code)
    }

    @Test
    fun apnRoutesAuthMethodAndCallbacks() {
        // no token
        assertEquals(401, route(HttpRouter.parse("GET /apn HTTP/1.1\r\n\r\n")!!).code)
        assertEquals(401, route(HttpRouter.parse("POST /apn/select HTTP/1.1\r\n\r\n{}")!!).code)

        // default handler is 503 without APN wiring
        assertEquals(503, route(HttpRouter.parse("GET /apn HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!).code)

        var action = ""
        var bodySeen: JSONObject? = null
        val handler: (String, JSONObject) -> HttpRouter.Resp = { act, body ->
            action = act
            bodySeen = body
            HttpRouter.Resp(200, JSONObject().put("ok", true).put("action", act).toString())
        }
        val list = HttpRouter.route(
            HttpRouter.parse("GET /apn HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            onApn = handler
        )
        assertEquals(200, list.code)
        assertEquals("list", action)

        val save = HttpRouter.route(
            HttpRouter.parse("POST /apn/save HTTP/1.1\r\nX-Password: pw123456\r\n\r\n{\"name\":\"Telkomsel\",\"apn\":\"internet\"}")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            onApn = handler
        )
        assertEquals(200, save.code)
        assertEquals("save", action)
        assertEquals("Telkomsel", bodySeen!!.getString("name"))

        val select = HttpRouter.route(
            HttpRouter.parse("POST /apn/select HTTP/1.1\r\nX-Password: pw123456\r\n\r\n{\"id\":7,\"apply\":false}")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            onApn = handler
        )
        assertEquals(200, select.code)
        assertEquals("select", action)
        assertEquals(7L, bodySeen!!.getLong("id"))
        assertFalse(bodySeen!!.getBoolean("apply"))

        val restore = HttpRouter.route(
            HttpRouter.parse("POST /apn/restore HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            onApn = handler
        )
        assertEquals(200, restore.code)
        assertEquals("restore", action)

        // invalid JSON body
        val badBody = HttpRouter.route(
            HttpRouter.parse("POST /apn/save HTTP/1.1\r\nX-Password: pw123456\r\n\r\nnot-json")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() },
            onApn = handler
        )
        assertEquals(400, badBody.code)

        // wrong method / 405
        assertEquals(405, route(HttpRouter.parse("POST /apn HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!).code)
        assertEquals(405, route(HttpRouter.parse("GET /apn/save HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!).code)
        assertEquals(405, route(HttpRouter.parse("GET /apn/select HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!).code)

        // dashboard mentions APN panel
        val dash = route(HttpRouter.parse("GET / HTTP/1.1\r\n\r\n")!!)
        assertTrue(dash.body.contains("APN"))
        assertTrue(dash.body.contains("/apn"))
    }

    @Test
    fun bandRoutesAuthMethodAndCallbacks() {
        assertEquals(401, route(HttpRouter.parse("GET /band HTTP/1.1\r\n\r\n")!!).code)
        assertEquals(401, route(HttpRouter.parse("POST /band/lock HTTP/1.1\r\n\r\n{}")!!).code)
        assertEquals(503, route(HttpRouter.parse("GET /band HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!).code)

        var action = ""
        var bodySeen: JSONObject? = null
        val handler: (String, JSONObject) -> HttpRouter.Resp = { act, body ->
            action = act
            bodySeen = body
            HttpRouter.Resp(200, JSONObject().put("ok", true).put("action", act).toString())
        }
        val info = HttpRouter.route(
            HttpRouter.parse("GET /band HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() }, onBand = handler
        )
        assertEquals(200, info.code)
        assertEquals("info", action)

        val lock = HttpRouter.route(
            HttpRouter.parse("POST /band/lock HTTP/1.1\r\nX-Password: pw123456\r\n\r\n{\"bands\":[3,8,40]}")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() }, onBand = handler
        )
        assertEquals(200, lock.code)
        assertEquals("lock", action)
        assertEquals(3, bodySeen!!.getJSONArray("bands").length())

        val rat = HttpRouter.route(
            HttpRouter.parse("POST /band/rat HTTP/1.1\r\nX-Password: pw123456\r\n\r\n{\"mode\":11}")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() }, onBand = handler
        )
        assertEquals(200, rat.code)
        assertEquals("rat", action)
        assertEquals(11, bodySeen!!.getInt("mode"))

        val reset = HttpRouter.route(
            HttpRouter.parse("POST /band/reset HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() }, onBand = handler
        )
        assertEquals(200, reset.code)
        assertEquals("reset", action)

        val bad = HttpRouter.route(
            HttpRouter.parse("POST /band/lock HTTP/1.1\r\nX-Password: pw123456\r\n\r\nxxx")!!,
            passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() }, onBand = handler
        )
        assertEquals(400, bad.code)
        assertEquals(405, route(HttpRouter.parse("POST /band HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!).code)
        assertEquals(405, route(HttpRouter.parse("GET /band/lock HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!).code)
    }

    @Test
    fun queryTokenIsRejectedAndConfigRedacted() {
        val viaQuery = route(HttpRouter.parse("GET /status?token=tok1234567890abc HTTP/1.1\r\n\r\n")!!)
        assertEquals(401, viaQuery.code)

        val full = cfg.copy(telegramBotToken = "123:secret", telegramChatId = "999", aiApiKey = "sk-secret")
        val resp = HttpRouter.route(
            HttpRouter.parse("GET /config HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            passwordHash, { status() }, { full }, {}, { it }, { emptyList() }
        )
        assertEquals(200, resp.code)
        val body = JSONObject(resp.body)
        assertFalse(body.has("httpApiPasswordHash"))
        assertFalse(body.has("telegramBotToken"))
        assertFalse(body.has("telegramChatId"))
        assertFalse(body.has("aiApiKey"))
        assertEquals(true, body.getBoolean("enabled"))
    }

    @Test
    fun xTokenHeaderAndQueryPasswordAreRejected() {
        val oldHeader = route(HttpRouter.parse("GET /status HTTP/1.1\r\nX-Token: pw123456\r\n\r\n")!!)
        assertEquals(401, oldHeader.code)
        val query = route(HttpRouter.parse("GET /status?password=pw123456 HTTP/1.1\r\n\r\n")!!)
        assertEquals(401, query.code)
    }

    @Test
    fun changePasswordRequiresOldPasswordAndValidNewPassword() {
        var saved: Config? = null
        val handler: (Config) -> Config = { c -> saved = c; c }
        val wrongOld = HttpRouter.parse(
            "POST /password HTTP/1.1\r\nX-Password: pw123456\r\n\r\n{\"oldPassword\":\"wrong\",\"newPassword\":\"newpass1\"}"
        )!!
        val r1 = HttpRouter.route(wrongOld, passwordHash, { status() }, { cfg }, {}, handler, { emptyList() })
        assertEquals(403, r1.code)
        assertTrue(saved == null)

        val shortNew = HttpRouter.parse(
            "POST /password HTTP/1.1\r\nX-Password: pw123456\r\n\r\n{\"oldPassword\":\"pw123456\",\"newPassword\":\"123\"}"
        )!!
        val r2 = HttpRouter.route(shortNew, passwordHash, { status() }, { cfg }, {}, handler, { emptyList() })
        assertEquals(400, r2.code)
        assertTrue(saved == null)

        val sameNew = HttpRouter.parse(
            "POST /password HTTP/1.1\r\nX-Password: pw123456\r\n\r\n{\"oldPassword\":\"pw123456\",\"newPassword\":\"pw123456\"}"
        )!!
        val r3 = HttpRouter.route(sameNew, passwordHash, { status() }, { cfg }, {}, handler, { emptyList() })
        assertEquals(400, r3.code)
        assertTrue(saved == null)

        val ok = HttpRouter.parse(
            "POST /password HTTP/1.1\r\nX-Password: pw123456\r\n\r\n{\"oldPassword\":\"pw123456\",\"newPassword\":\"newpass1\"}"
        )!!
        val r4 = HttpRouter.route(ok, passwordHash, { status() }, { cfg }, {}, handler, { emptyList() })
        assertEquals(200, r4.code)
        val newHash = saved!!.httpApiPasswordHash
        assertTrue(PasswordAuth.verifyHash(newHash, "newpass1"))
        assertFalse(PasswordAuth.verifyHash(newHash, "pw123456"))

        val oldFails = HttpRouter.route(
            HttpRouter.parse("GET /status HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!,
            newHash, { status() }, { cfg }, {}, { it }, { emptyList() }
        )
        assertEquals(401, oldFails.code)
        val newWorks = HttpRouter.route(
            HttpRouter.parse("GET /status HTTP/1.1\r\nX-Password: newpass1\r\n\r\n")!!,
            newHash, { status() }, { cfg }, {}, { it }, { emptyList() }
        )
        assertEquals(200, newWorks.code)
    }

    @Test
    fun configPostCannotOverwritePasswordHashOrExposeSecrets() {
        var saved: Config? = null
        val body = "{\"httpApiPasswordHash\":\"garbage\",\"failuresBeforeRefresh\":4}"
        val req = HttpRouter.parse("POST /config HTTP/1.1\r\nX-Password: pw123456\r\n\r\n$body")!!
        val resp = HttpRouter.route(
            req, passwordHash, { status() },
            { cfg.copy(aiApiKey = "sk-secret", telegramBotToken = "123:secret") },
            {}, { c -> saved = c; c }, { emptyList() }
        )
        assertEquals(200, resp.code)
        assertEquals(passwordHash, saved!!.httpApiPasswordHash)
        assertEquals(4, saved!!.failuresBeforeRefresh)
        val outCfg = JSONObject(resp.body).getJSONObject("config")
        assertFalse(outCfg.has("httpApiPasswordHash"))
        assertFalse(outCfg.has("aiApiKey"))
        assertFalse(outCfg.has("telegramBotToken"))
    }

    @Test
    fun resetPasswordRouteDoesNotExist() {
        val resp = route(
            HttpRouter.parse("POST /password/reset HTTP/1.1\r\nX-Password: pw123456\r\n\r\n")!!
        )
        assertEquals(404, resp.code)
    }

    private fun route(req: HttpRouter.Req): HttpRouter.Resp = HttpRouter.route(
        req, passwordHash, { status() }, { cfg }, {}, { it }, { emptyList() }
    )
}
