package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiScannerTest {
    @Test
    fun chatUrlAppendsCompletions() {
        assertEquals("https://api.openai.com/v1/chat/completions", AiScanner.chatUrl("https://api.openai.com/v1"))
        assertEquals("https://api.openai.com/v1/chat/completions", AiScanner.chatUrl("https://api.openai.com/v1/"))
        assertEquals("https://x/v1/chat/completions", AiScanner.chatUrl("https://x/v1/chat/completions"))
    }

    @Test
    fun extractContentFromOpenAiShape() {
        val resp = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"conflicts\\\":[]}\"}}]}"
        assertEquals("{\"conflicts\":[]}", AiScanner.extractContent(resp))
    }

    @Test
    fun parsesAndWhitelistsConflicts() {
        val model = "```json\n" +
            "{\"conflicts\":[" +
            "{\"kind\":\"file\",\"target\":\"/data/adb/post-fs-data.d/auto_airplane.sh\",\"title\":\"Auto airplane script\",\"reason\":\"toggles airplane\",\"risk\":\"high\"}," +
            "{\"kind\":\"package\",\"target\":\"com.example.tether\",\"title\":\"Tether app\",\"reason\":\"duplicate\",\"risk\":\"medium\"}," +
            "{\"kind\":\"setting\",\"target\":\"airplane_mode_radios\",\"title\":\"radios\",\"reason\":\"modified\",\"risk\":\"low\"}," +
            "{\"kind\":\"file\",\"target\":\"/data/adb/service.d/../../etc/passwd\",\"title\":\"bad\",\"reason\":\"traversal\",\"risk\":\"high\"}," +
            "{\"kind\":\"package\",\"target\":\"com.modemagent\",\"title\":\"self\",\"reason\":\"x\",\"risk\":\"low\"}," +
            "{\"kind\":\"setting\",\"target\":\"some_unknown_key\",\"title\":\"x\",\"reason\":\"y\",\"risk\":\"low\"}," +
            "{\"kind\":\"folder\",\"target\":\"/data/adb/service.d/x\",\"title\":\"x\",\"reason\":\"y\",\"risk\":\"low\"}" +
            "]}\n```"
        val list = AiScanner.parseConflicts(model)
        assertEquals(3, list.size)
        val targets = list.map { it.path }.toSet()
        assertTrue(targets.contains("/data/adb/post-fs-data.d/auto_airplane.sh"))
        assertTrue(targets.contains("com.example.tether"))
        assertTrue(targets.contains("airplane_mode_radios"))
    }

    @Test
    fun garbageReturnsEmpty() {
        assertTrue(AiScanner.parseConflicts("no json here").isEmpty())
        assertTrue(AiScanner.parseConflicts("{\"conflicts\":[]}").isEmpty())
        assertTrue(AiScanner.parseConflicts("{\"other\":1}").isEmpty())
    }

    @Test
    fun scanResponseRejectsEmptyOrInvalidContent() {
        assertFalse(AiScanner.parseScanResponse(200, "").ok)
        assertFalse(AiScanner.parseScanResponse(200, "not json").ok)
        assertFalse(AiScanner.parseScanResponse(200, """{"choices":[]}""").ok)
        assertFalse(AiScanner.parseScanResponse(200, """{"choices":[{"message":{"content":"hi"}}]}""").ok)
        assertFalse(AiScanner.parseScanResponse(200, """{"choices":[{"message":{"content":"{\"other\":1}"}}]}""").ok)
        assertFalse(AiScanner.parseScanResponse(200, """{"choices":[{"message":{"content":"{\"conflicts\":null}"}}]}""").ok)
        assertFalse(AiScanner.parseScanResponse(200, """{"choices":[{"message":{"content":"{\"conflicts\":\"none\"}"}}]}""").ok)
        val empty = AiScanner.parseScanResponse(200, """{"choices":[{"message":{"content":"{\"conflicts\":[]}"}}]}""")
        assertTrue(empty.ok)
        assertTrue(empty.conflicts.isEmpty())
        val one = AiScanner.parseScanResponse(
            200,
            """{"choices":[{"message":{"content":"{\"conflicts\":[{\"kind\":\"setting\",\"target\":\"airplane_mode_on\",\"title\":\"x\",\"reason\":\"y\"}]}"}}]}"""
        )
        assertTrue(one.ok)
        assertEquals(1, one.conflicts.size)
    }

    @Test
    fun scanResponseRedactsKeyInErrors() {
        val out = AiScanner.parseScanResponse(401, "bad key sk-secret-xyz", "sk-secret-xyz")
        assertFalse(out.ok)
        assertFalse(out.error.contains("sk-secret-xyz"))
        assertTrue(out.error.contains("***"))
    }

    @Test
    fun allowlistRejectsDangerousTargets() {
        assertTrue(Takeover.isAllowedTarget("file", "/data/adb/service.d/modpes.sh"))
        assertFalse(Takeover.isAllowedTarget("file", "/data/adb/service.d/01-modem-agent.sh"))
        assertFalse(Takeover.isAllowedTarget("file", "/system/bin/sh"))
        assertFalse(Takeover.isAllowedTarget("file", "/data/adb/service.d/../x"))
        assertTrue(Takeover.isAllowedTarget("module", "/data/adb/modules/acc"))
        assertFalse(Takeover.isAllowedTarget("module", "/data/adb/modules/"))
        assertTrue(Takeover.isAllowedTarget("package", "com.example.tether"))
        assertFalse(Takeover.isAllowedTarget("package", "com.modemagent"))
        assertFalse(Takeover.isAllowedTarget("package", "bad package"))
        assertTrue(Takeover.isAllowedTarget("setting", "airplane_mode_on"))
        assertFalse(Takeover.isAllowedTarget("setting", "foo"))
    }
}
