package com.modemagent.net

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.modemagent.core.AgentState
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.core.PasswordAuth
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RoboConfig

@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [25])
class AgentApiLogicTest {
    private lateinit var app: Context
    private lateinit var host: FakeHost
    private lateinit var api: AgentApi

    private class FakeHost : AgentApi.Host {
        var root = false
        var started = 0
        var stopped = 0
        var refreshed = 0
        var posts = 0
        override fun startService() {
            started++
        }
        override fun stopService() {
            stopped++
        }
        override fun requestRefresh() {
            refreshed++
        }
        override fun reboot(): Boolean = true
        override fun airplaneTest(): Boolean = true
        override fun post(block: () -> Unit) {
            posts++
            block()
        }
        override fun refreshApnState() {
            posts++
        }
        override fun refreshBandState() {
            posts++
        }
        override fun rootAvailable(): Boolean = root
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        ConfigStore.init(app)
        ConfigStore.update(Config.DEFAULTS)
        host = FakeHost()
        api = AgentApi(app, host)
        AgentState.tetheringOn = null
        AgentState.stbRouteActive = null
        AgentState.stbRouteError = ""
    }

    @Test
    fun agentActionValidatesBooleanAndControlsService() {
        val missing = api.hooks().service("agent", JSONObject())
        assertEquals(400, missing.code)
        val wrong = api.hooks().service("agent", JSONObject().put("enabled", "yes"))
        assertEquals(400, wrong.code)

        ConfigStore.update(ConfigStore.get().copy(enabled = false))
        val on = api.hooks().service("agent", JSONObject().put("enabled", true))
        assertEquals(200, on.code)
        assertTrue(JSONObject(on.body).getBoolean("enabled"))
        assertEquals(1, host.started)
        assertTrue(ConfigStore.get().enabled)

        val off = api.hooks().service("agent", JSONObject().put("enabled", false))
        assertEquals(200, off.code)
        assertEquals(1, host.stopped)
        assertFalse(ConfigStore.get().enabled)
    }

    @Test
    fun presetActionAppliesAndRejectsUnknown() {
        val bad = api.hooks().service("preset", JSONObject().put("name", "nope"))
        assertEquals(400, bad.code)
        val ok = api.hooks().service("preset", JSONObject().put("name", "hemat"))
        assertEquals(200, ok.code)
        val body = JSONObject(ok.body)
        assertEquals("hemat", body.getString("preset"))
        val cfg = ConfigStore.get()
        assertEquals(30_000L, cfg.probeIntervalMs)
        assertEquals(3, cfg.failuresBeforeRefresh)
        assertEquals(1, cfg.refreshAttempts)
        assertFalse(cfg.escalateReboot)
        // label Indonesia juga diterima
        val byLabel = api.hooks().service("preset", JSONObject().put("name", "Seimbang"))
        assertEquals(200, byLabel.code)
        assertEquals("stabil", JSONObject(byLabel.body).getString("preset"))
        assertEquals(15_000L, ConfigStore.get().probeIntervalMs)
    }

    @Test
    fun notificationsTelegramSavesSecretWithoutEcho() {
        val response = api.hooks().notifications(
            "telegram",
            JSONObject().put("botToken", "123456:secret-token").put("chatId", "987654")
        )
        assertEquals(200, response.code)
        assertFalse("token tidak boleh dipantulkan", response.body.contains("secret-token"))
        assertFalse("chat id tidak boleh dipantulkan", response.body.contains("987654"))
        val body = JSONObject(response.body)
        assertTrue(body.getBoolean("telegramConfigured"))
        assertTrue(body.getBoolean("tokenSet"))
        assertTrue(body.getBoolean("chatIdSet"))
        assertEquals("123456:secret-token", ConfigStore.get().telegramBotToken)
        assertEquals("987654", ConfigStore.get().telegramChatId)

        // smsForwardEnabled mewajibkan chat id; validasi menolak tanpa menyimpan
        ConfigStore.update(ConfigStore.get().copy(smsForwardEnabled = true))
        val failed = api.hooks().notifications("telegram", JSONObject().put("chatId", ""))
        assertEquals(400, failed.code)
        assertEquals("987654", ConfigStore.get().telegramChatId)

        val empty = api.hooks().notifications("telegram", JSONObject())
        assertEquals(400, empty.code)
    }

    @Test
    fun notificationsInfoOnlyExposesFlags() {
        ConfigStore.update(
            ConfigStore.get().copy(
                telegramBotToken = "123456:secret-token",
                telegramChatId = "987654",
                telegramNotifyEnabled = true
            )
        )
        val resp = api.hooks().notifications("info", JSONObject())
        assertEquals(200, resp.code)
        assertFalse(resp.body.contains("secret-token"))
        assertFalse(resp.body.contains("987654"))
        val body = JSONObject(resp.body)
        assertTrue(body.getBoolean("telegramConfigured"))
        assertTrue(body.getBoolean("telegramTokenSet"))
        assertTrue(body.getBoolean("telegramChatIdSet"))
        assertTrue(body.getJSONArray("events").length() > 0)
    }

    @Test
    fun aiConfigValidatesAndRedactsKey() {
        val badUrl = api.hooks().security("aiConfig", JSONObject().put("baseUrl", "ftp://bad"))
        assertEquals(400, badUrl.code)
        val ok = api.hooks().security(
            "aiConfig",
            JSONObject()
                .put("baseUrl", "https://api.example.com/v1")
                .put("apiKey", "sk-secret-123")
                .put("model", "model-a")
        )
        assertEquals(200, ok.code)
        assertFalse("API key AI tidak boleh dipantulkan", ok.body.contains("sk-secret-123"))
        val saved = ConfigStore.get()
        assertEquals("https://api.example.com/v1", saved.aiBaseUrl)
        assertEquals("sk-secret-123", saved.aiApiKey)
        assertEquals("model-a", saved.aiModel)
        val info = api.hooks().security("info", JSONObject())
        assertEquals(200, info.code)
        assertFalse(info.body.contains("sk-secret-123"))
        assertTrue(JSONObject(info.body).getBoolean("aiKeySet"))
    }

    @Test
    fun apnGuardConfigValidationAndSave() {
        val bad = api.apn(
            "guard",
            JSONObject().put("enabled", true).put("name", "").put("apn", "")
        )
        assertEquals(400, bad.code)
        assertFalse(ConfigStore.get().apnGuardEnabled)

        val ok = api.apn(
            "guard",
            JSONObject()
                .put("enabled", true)
                .put("name", "Internet")
                .put("apn", "internet")
                .put("type", "default,supl")
                .put("numeric", "51010")
        )
        assertEquals(200, ok.code)
        val cfg = ConfigStore.get()
        assertTrue(cfg.apnGuardEnabled)
        assertEquals("Internet", cfg.apnGuardName)
        assertEquals("internet", cfg.apnGuardApn)
        assertEquals("51010", cfg.apnGuardNumeric)
        assertTrue(host.posts > 0)
    }

    @Test
    fun stbEnableValidatesBooleanAndRootRequirement() {
        val bad = api.hooks().stb("enable", JSONObject().put("enabled", "yes"))
        assertEquals(400, bad.code)

        AgentState.tetheringOn = false
        host.root = false
        val off = api.hooks().stb("enable", JSONObject().put("enabled", false))
        assertEquals(403, off.code)
        assertFalse(JSONObject(off.body).getBoolean("ok"))
        assertFalse(ConfigStore.get().stbRoutingEnabled)
        assertEquals("Butuh root — rule mungkin masih aktif", AgentState.stbRouteError)

        val onNoRoot = api.hooks().stb("enable", JSONObject().put("enabled", true))
        assertEquals(403, onNoRoot.code)
        assertFalse(JSONObject(onNoRoot.body).getBoolean("ok"))
        assertFalse(ConfigStore.get().stbRoutingEnabled)

        host.root = true
        val onWaiting = api.hooks().stb("enable", JSONObject().put("enabled", true))
        assertEquals(200, onWaiting.code)
        assertEquals(true, JSONObject(onWaiting.body).getBoolean("enabled"))
        assertEquals(false, JSONObject(onWaiting.body).getBoolean("active"))
        assertTrue(JSONObject(onWaiting.body).getString("message").contains("Menunggu Sharing USB"))
        assertTrue(ConfigStore.get().stbRoutingEnabled)
    }

    @Test
    fun aiBaseUrlChangeRequiresReenteringKey() {
        val first = api.hooks().security(
            "aiConfig",
            JSONObject().put("baseUrl", "https://api.example.com/v1").put("apiKey", "sk-secret-123").put("model", "m1")
        )
        assertEquals(200, first.code)
        val blocked = api.hooks().security("aiConfig", JSONObject().put("baseUrl", "https://evil.example.com/v1"))
        assertEquals(400, blocked.code)
        assertEquals("https://api.example.com/v1", ConfigStore.get().aiBaseUrl)
        assertEquals("sk-secret-123", ConfigStore.get().aiApiKey)

        val allowed = api.hooks().security(
            "aiConfig",
            JSONObject().put("baseUrl", "https://evil.example.com/v1").put("apiKey", "sk-new-key")
        )
        assertEquals(200, allowed.code)
        assertEquals("sk-new-key", ConfigStore.get().aiApiKey)
    }

    @Test
    fun apnAndBandRootErrorsMapTo403() {
        val save = api.apn("save", JSONObject().put("name", "Internet").put("apn", "internet"))
        assertEquals(403, save.code)
        val del = api.apn("delete", JSONObject().put("id", 5))
        assertEquals(403, del.code)
        val select = api.apn("select", JSONObject().put("id", 5))
        assertEquals(403, select.code)

        host.root = true
        val lock = api.band("lock", JSONObject().put("bands", org.json.JSONArray().put(3)))
        assertEquals(403, lock.code)
        val rat = api.band("rat", JSONObject().put("mode", 11))
        assertEquals(403, rat.code)
        val reset = api.band("reset", JSONObject())
        assertEquals(403, reset.code)
    }

    @Test
    fun apnUpdateWithoutPasswordRequiresReadableSnapshot() {
        // Tanpa root, snapshot gagal dibaca -> jangan lanjut menyimpan (bisa mengosongkan password APN).
        val res = api.apn(
            "save",
            JSONObject().put("id", 5).put("name", "Internet").put("apn", "internet").put("numeric", "51010")
        )
        assertEquals(403, res.code)
    }

    @Test
    fun notificationsTestReportsMissingConfig() {
        val resp = api.hooks().notifications("test", JSONObject())
        assertEquals(400, resp.code)
        assertTrue(resp.body.contains("belum diisi"))
    }

    @Test
    fun takeoverFailureLinesDetected() {
        assertTrue(isTakeoverFailureLine("GAGAL backup /x"))
        assertTrue(isTakeoverFailureLine("SKIP (tidak diizinkan): [file] /x"))
        assertFalse(isTakeoverFailureLine("DIPINDAH x"))
        assertFalse(isTakeoverFailureLine("DISABLE modul x"))
        assertFalse(isTakeoverFailureLine("Backup: /data/local/tmp/x"))
    }

    @Test
    fun adbTcpEnableValidatesPortAndRoot() {
        val bad = api.hooks().adb("tcpEnable", JSONObject().put("port", 80))
        assertEquals(400, bad.code)
        val badText = api.hooks().adb("tcpEnable", JSONObject().put("port", "abc"))
        assertEquals(400, badText.code)

        host.root = false
        val noRoot = api.hooks().adb("tcpEnable", JSONObject().put("port", 5555))
        assertEquals(403, noRoot.code)
        assertEquals(5555, ConfigStore.get().adbTcpPort)
        val noPort = api.hooks().adb("tcpEnable", JSONObject())
        assertEquals(403, noPort.code)
    }

    @Test
    fun powerInfoWorksWithoutRoot() {
        host.root = false
        AgentState.batteryPct = 75
        AgentState.batteryTempTenthsC = 310
        AgentState.cpuTempC = 42.5
        AgentState.thermalHot = false
        val resp = api.hooks().power("info", JSONObject())
        assertEquals(200, resp.code)
        val body = JSONObject(resp.body)
        assertEquals(75, body.getInt("batteryPct"))
        assertEquals(31.0, body.getDouble("batteryTempC"), 0.001)
        assertEquals(42.5, body.getDouble("cpuTempC"), 0.001)
        assertEquals(JSONObject.NULL, body.get("chargingNode"))
        assertTrue(body.getJSONObject("config").has("batteryHighPct"))
    }

    @Test
    fun systemInfoRedactsSecretsAndListsEndpoints() {
        val hash = PasswordAuth.createHash("pw123456", iterations = 1_000)
        ConfigStore.update(
            Config.DEFAULTS.copy(
                httpApiPasswordHash = hash,
                telegramBotToken = "123456:secret-token",
                telegramChatId = "999",
                aiApiKey = "sk-secret-key"
            )
        )
        val resp = api.hooks().system("info", JSONObject())
        assertEquals(200, resp.code)
        assertFalse(resp.body.contains(hash))
        assertFalse(resp.body.contains("secret-token"))
        assertFalse(resp.body.contains("sk-secret-key"))
        assertFalse(resp.body.contains("999"))
        val body = JSONObject(resp.body)
        assertTrue(body.getBoolean("passwordSet"))
        assertTrue(body.getString("dashboardUrl").startsWith("http://"))
        val endpoints = body.getJSONArray("endpoints")
        val list = (0 until endpoints.length()).map { endpoints.getString(it) }
        assertTrue(list.contains("GET /status"))
        assertTrue(list.contains("POST /agent"))
        assertTrue(list.contains("POST /apn/guard"))
        assertTrue(list.contains("GET /doctor"))
    }

    @Test
    fun networkInfoReportsStateAndQuota() {
        AgentState.operatorName = "Telkomsel"
        AgentState.networkType = "LTE"
        AgentState.lteBand = "B3"
        AgentState.mobileIp = "10.1.2.3"
        ConfigStore.update(
            ConfigStore.get().copy(
                dataQuotaMb = 1024,
                lteGuardEnabled = true,
                ltePreferredMode = 11,
                dataSimIndex = 0
            )
        )
        val resp = api.hooks().network("info", JSONObject())
        assertEquals(200, resp.code)
        val body = JSONObject(resp.body)
        assertEquals("Telkomsel", body.getString("operator"))
        assertEquals("LTE", body.getString("networkType"))
        assertEquals("B3", body.getString("band"))
        assertEquals("10.1.2.3", body.getString("mobileIp"))
        assertEquals(1024, body.getInt("dataQuotaMb"))
        assertEquals(11, body.getInt("ltePreferredMode"))
        assertTrue(body.getBoolean("lteGuardEnabled"))
        assertNotNull(body.getJSONArray("ipHistory"))
    }
}
