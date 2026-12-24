package com.modemagent.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApnTest {
    private fun valid() = Apn(name = "Telkomsel Internet", apn = "internet", numeric = "51010")

    @Test
    fun validApnPassesNormalizedValidation() {
        val a = valid().normalized("51010")
        assertTrue(a.validate().isEmpty())
        assertEquals("510", a.mcc)
        assertEquals("10", a.mnc)
        assertEquals("default,supl", a.type)
        assertEquals("IPV4V6", a.protocol)
    }

    @Test
    fun validationCatchesBadFields() {
        assertTrue(Apn().validate().isNotEmpty())
        assertTrue(valid().copy(name = "").validate().isNotEmpty())
        assertTrue(valid().copy(apn = "").validate().isNotEmpty())
        assertTrue(valid().copy(apn = "bad apn!").validate().isNotEmpty())
        assertTrue(valid().copy(numeric = "123").validate().isNotEmpty())
        assertTrue(valid().copy(numeric = "").validate().isNotEmpty())
        assertTrue(valid().copy(mcc = "51").validate().isNotEmpty())
        assertTrue(valid().copy(mnc = "1234").validate().isNotEmpty())
        assertTrue(valid().copy(type = "default,unknown").validate().isNotEmpty())
        assertTrue(valid().copy(protocol = "IPX").validate().isNotEmpty())
        assertTrue(valid().copy(roamingProtocol = "IPX").validate().isNotEmpty())
        assertTrue(valid().copy(authtype = 9).validate().isNotEmpty())
        assertTrue(valid().copy(bearer = 300).validate().isNotEmpty())
        assertTrue(valid().copy(port = "0").validate().isNotEmpty())
        assertTrue(valid().copy(port = "70000").validate().isNotEmpty())
        assertTrue(valid().copy(mmsport = "abc").validate().isNotEmpty())
        assertTrue(valid().copy(user = "line1\nline2").validate().isNotEmpty())
        assertTrue(valid().copy(server = "x".repeat(256)).validate().isNotEmpty())
    }

    @Test
    fun normalizedCleansTypesAndLimits() {
        val a = valid().copy(
            name = "  Test  ",
            apn = " internet ",
            type = " default , SUPL , default ",
            protocol = " ipv4v6 ",
            numeric = ""
        ).normalized("51010")
        assertEquals("Test", a.name)
        assertEquals("internet", a.apn)
        assertEquals("default,supl", a.type)
        assertEquals("IPV4V6", a.protocol)
        assertEquals("51010", a.numeric)
        assertEquals("510", a.mcc)
        assertEquals("10", a.mnc)
        assertTrue(a.validate().isEmpty())
    }

    @Test
    fun jsonRoundTripAndPasswordHandling() {
        val a = valid().copy(
            id = 7,
            user = "u",
            password = "secret",
            proxy = "10.0.0.1",
            port = "8080",
            carrierEnabled = false,
            bearer = 14,
            preferred = true
        )
        assertEquals(a, Apn.fromJson(a.toJson()))
        val pub = a.toPublicJson()
        assertFalse(pub.has("password"))
        assertTrue(a.toJson().has("password"))
        val list = Apn.parseList(JSONArray().put(a.toJson()))
        assertEquals(listOf(a), list)
    }

    @Test
    fun matchesTargetNameApnAndType() {
        val a = valid()
        assertTrue(a.matchesTarget(ApnTarget("telkomsel internet", "INTERNET", "supl,default", "")))
        assertFalse(a.matchesTarget(ApnTarget("Telkomsel Internet", "internet", "mms", "")))
        assertTrue(a.matchesTarget(ApnTarget("Telkomsel Internet", "internet", "", "")))
        assertFalse(a.matchesTarget(ApnTarget("Other", "internet", "default,supl", "")))
    }

    @Test
    fun parseCliResponseFindsLastJsonLine() {
        val resp = Apn.parseCliResponse(
            "some noise\n" +
                "{\"ok\":true,\"apns\":[{\"id\":3,\"name\":\"XL\",\"apn\":\"internet\",\"numeric\":\"51011\"}],\"preferredId\":3}\n"
        )
        assertTrue(resp.ok)
        assertEquals(3L, resp.preferredId)
        assertEquals(1, resp.apns.size)
        assertEquals("XL", resp.apns[0].name)
        assertEquals(3L, resp.apns[0].id)
    }

    @Test
    fun parseCliResponseHandlesErrorsAndGarbage() {
        val err = Apn.parseCliResponse("{\"ok\":false,\"error\":\"butuh root\"}")
        assertFalse(err.ok)
        assertEquals("butuh root", err.error)
        val bad = Apn.parseCliResponse("not json at all")
        assertFalse(bad.ok)
        assertTrue(bad.error.contains("tidak valid"))
        val multi = Apn.parseCliResponse("{broken}\n{\"ok\":true,\"id\":9}")
        assertTrue(multi.ok)
        assertEquals(9L, multi.id)
    }

    @Test
    fun jsonFieldDefaultsTolerateMissingKeys() {
        val a = Apn.fromJson(JSONObject("{\"name\":\"A\",\"apn\":\"a\"}"))
        assertEquals(0, a.authtype)
        assertEquals("default,supl", a.type)
        assertTrue(a.carrierEnabled)
        assertEquals(-1L, a.id)
    }
}
