package com.modemagent.net

import com.modemagent.core.Config
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpRouterConfigValidationTest {
    private val cfg = Config.DEFAULTS.copy(httpApiToken = "tok1234567890abc")

    @Test
    fun rejectsInvalidConfigValues() {
        var saved = false
        val req = HttpRouter.parse(
            "POST /config HTTP/1.1\r\nX-Token: tok1234567890abc\r\n\r\n{\"updateUrl\":\"httpfoo\"}"
        )!!
        val resp = HttpRouter.route(
            req, "tok1234567890abc", { JSONObject() }, { cfg }, {}, { c -> saved = true; c }, { emptyList() }
        )
        assertEquals("config invalid harus 400: ${resp.body}", 400, resp.code)
        assertFalse("config invalid tidak boleh disimpan", saved)
    }

    @Test
    fun acceptsValidConfigValues() {
        var saved: Config? = null
        val req = HttpRouter.parse(
            "POST /config HTTP/1.1\r\nX-Token: tok1234567890abc\r\n\r\n{\"failuresBeforeRefresh\":5}"
        )!!
        val resp = HttpRouter.route(
            req, "tok1234567890abc", { JSONObject() }, { cfg }, {}, { c -> saved = c; c }, { emptyList() }
        )
        assertEquals(200, resp.code)
        assertTrue(saved!!.failuresBeforeRefresh == 5)
        assertTrue(resp.body.contains("\"ok\":true"))
    }
}
