package com.modemagent.net

import com.modemagent.core.Config
import com.modemagent.core.PasswordAuth
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpRouterConfigValidationTest {
    private val password = "pw123456"
    private val hash = PasswordAuth.createHash(password, iterations = 1_000)
    private val cfg = Config.DEFAULTS.copy(httpApiPasswordHash = hash)

    @Test
    fun rejectsInvalidConfigValues() {
        var saved = false
        val req = HttpRouter.parse(
            "POST /config HTTP/1.1\r\nX-Password: $password\r\n\r\n{\"updateUrl\":\"httpfoo\"}"
        )!!
        val resp = HttpRouter.route(
            req, hash, { JSONObject() }, { cfg }, {}, { c -> saved = true; c }, { emptyList() }
        )
        assertEquals("config invalid harus 400: ${resp.body}", 400, resp.code)
        assertFalse("config invalid tidak boleh disimpan", saved)
    }

    @Test
    fun acceptsValidConfigValues() {
        var saved: Config? = null
        val req = HttpRouter.parse(
            "POST /config HTTP/1.1\r\nX-Password: $password\r\n\r\n{\"failuresBeforeRefresh\":5}"
        )!!
        val resp = HttpRouter.route(
            req, hash, { JSONObject() }, { cfg }, {}, { c -> saved = c; c }, { emptyList() }
        )
        assertEquals(200, resp.code)
        assertTrue(saved!!.failuresBeforeRefresh == 5)
        assertTrue(resp.body.contains("\"ok\":true"))
    }
}
