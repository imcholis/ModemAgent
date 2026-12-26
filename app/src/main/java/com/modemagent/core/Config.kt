package com.modemagent.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * Full agent configuration. Every value has a sensible default derived from the
 * default recommended settings (10 s ping interval, 2 failures, ICMP to
 * 104.18.1.198, 3 s airplane hold, battery 85/50).
 */
data class Config(
    val enabled: Boolean = true,
    val hosts: List<String> = listOf("104.18.1.198", "1.1.1.1"),
    val probeIntervalMs: Long = 10_000L,
    val probeTimeoutMs: Int = 3_000,
    val failuresBeforeRefresh: Int = 2,
    val airplaneMode: String = "v1",
    val airplaneHoldMs: Long = 3_000L,
    val dataWaitMs: Long = 15_000L,
    val tetherWaitMs: Long = 10_000L,
    val refreshAttempts: Int = 2,
    val postRefreshBackoffMs: Long = 15_000L,
    val escalateReboot: Boolean = true,
    val rebootCooldownMs: Long = 30 * 60_000L,
    val rebootHour: Int = 4,
    val batteryLimitEnabled: Boolean = true,
    val batteryHighPct: Int = 85,
    val batteryLowPct: Int = 50,
    val batteryCheckIntervalMs: Long = 60_000L,
    val batteryAlertEnabled: Boolean = true,
    val batteryAlertLowPct: Int = 20,
    val thermalAlertEnabled: Boolean = true,
    val thermalLimitC: Int = 65,
    val thermalPause: Boolean = true,
    val rejectCalls: Boolean = true,
    val powerSaverOnBoot: Boolean = true,
    val adbWatchdog: Boolean = true,
    val adbTcpPort: Int = 5555,
    val autoTether: Boolean = true,
    val autoReboot: Boolean = true,
    val tetherStallRecover: Boolean = false,
    val tetherStallMin: Int = 10,
    val dataQuotaMb: Int = 0,
    val dataAlertPct: Int = 80,
    val updateUrl: String = "https://raw.githubusercontent.com/imcholis/ModemAgent/main/update.json",
    val aiBaseUrl: String = "https://api.openai.com/v1",
    val aiApiKey: String = "",
    val aiModel: String = "gpt-4o-mini",
    val smsForwardEnabled: Boolean = false,
    val telegramBotToken: String = "",
    val telegramChatId: String = "",
    val telegramNotifyEnabled: Boolean = true,
    val signalAlertEnabled: Boolean = true,
    val lteGuardEnabled: Boolean = false,
    val ltePreferredMode: Int = 9,
    val dataSimIndex: Int = -1,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 0,
    val quietEndHour: Int = 5,
    val httpApiEnabled: Boolean = true,
    val httpApiPort: Int = 8080,
    val httpApiPasswordHash: String = "",
    val bootDelayMs: Long = 20_000L,
    val logMaxBytes: Long = 512L * 1024L,
    val apnGuardEnabled: Boolean = false,
    val apnGuardName: String = "",
    val apnGuardApn: String = "",
    val apnGuardType: String = "default,supl",
    val apnGuardNumeric: String = "",
    val bandLockEnabled: Boolean = false,
    val bandLockBands: String = "",
    val bandLockBackend: String = "auto",
    val bandLockReapply: Boolean = true,
    val bandLockFailSafeMs: Long = 30_000L,
    val bandAtLockCmd: String = "",
    val bandAtResetCmd: String = "",
    val dataAlertEnabled: Boolean = true,
    val techMode: Boolean = false,
    val stbRoutingEnabled: Boolean = false
) {
    /** Returns a list of human-readable problems; empty means valid. */
    fun validate(): List<String> {
        val errors = ArrayList<String>()
        if (hosts.isEmpty()) errors.add("hosts kosong")
        for (h in hosts) {
            if (!HOST_REGEX.matches(h)) errors.add("host tidak valid: '$h'")
        }
        if (probeIntervalMs !in 1_000L..3_600_000L) errors.add("probeIntervalMs harus 1000..3600000")
        if (probeTimeoutMs !in 500..30_000) errors.add("probeTimeoutMs harus 500..30000")
        if (failuresBeforeRefresh !in 1..20) errors.add("failuresBeforeRefresh harus 1..20")
        if (airplaneMode != "v1" && airplaneMode != "v2") errors.add("airplaneMode harus v1 atau v2")
        if (airplaneHoldMs !in 500L..60_000L) errors.add("airplaneHoldMs harus 500..60000")
        if (dataWaitMs !in 1_000L..120_000L) errors.add("dataWaitMs harus 1000..120000")
        if (tetherWaitMs !in 1_000L..60_000L) errors.add("tetherWaitMs harus 1000..60000")
        if (refreshAttempts !in 1..10) errors.add("refreshAttempts harus 1..10")
        if (postRefreshBackoffMs !in 1_000L..300_000L) errors.add("postRefreshBackoffMs harus 1000..300000")
        if (rebootCooldownMs !in 60_000L..86_400_000L) errors.add("rebootCooldownMs harus 60000..86400000")
        if (rebootHour !in -1..23) errors.add("rebootHour harus -1..23")
        if (batteryHighPct !in 20..100) errors.add("batteryHighPct harus 20..100")
        if (batteryLowPct !in 5..95) errors.add("batteryLowPct harus 5..95")
        if (batteryLowPct >= batteryHighPct) errors.add("batteryLowPct harus < batteryHighPct")
        if (batteryCheckIntervalMs !in 5_000L..3_600_000L) errors.add("batteryCheckIntervalMs harus 5000..3600000")
        if (batteryAlertLowPct !in 5..95) errors.add("batteryAlertLowPct harus 5..95")
        if (thermalLimitC !in 40..95) errors.add("thermalLimitC harus 40..95")
        if (tetherStallMin !in 1..120) errors.add("tetherStallMin harus 1..120")
        if (dataQuotaMb !in 0..1_000_000) errors.add("dataQuotaMb harus 0..1000000")
        if (dataAlertPct !in 10..95) errors.add("dataAlertPct harus 10..95")
        if (ltePreferredMode !in 0..22) errors.add("ltePreferredMode harus 0..22")
        if (dataSimIndex !in -1..1) errors.add("dataSimIndex harus -1..1 (-1=off, 0/1=slot SIM)")
        if (httpApiPort !in 1024..65_535) errors.add("httpApiPort harus 1024..65535")
        if (httpApiPasswordHash.isNotEmpty() && !PasswordAuth.isValidHash(httpApiPasswordHash)) {
            errors.add("httpApiPasswordHash tidak valid")
        }
        if (bootDelayMs !in 0L..300_000L) errors.add("bootDelayMs harus 0..300000")
        if (logMaxBytes !in 16L * 1024L..10L * 1024L * 1024L) errors.add("logMaxBytes harus 16KB..10MB")
        if (adbTcpPort != 0 && adbTcpPort !in 1024..65_535) errors.add("adbTcpPort harus 0 (off) atau 1024..65535")
        if (updateUrl.isNotBlank() && !isValidHttpUrl(updateUrl)) errors.add("updateUrl harus URL http(s) yang valid atau kosong")
        if (aiBaseUrl.isNotBlank() && !isValidHttpUrl(aiBaseUrl)) errors.add("aiBaseUrl harus URL http(s) yang valid atau kosong")
        if (quietStartHour !in 0..23) errors.add("quietStartHour harus 0..23")
        if (quietEndHour !in 0..24) errors.add("quietEndHour harus 0..24")
        if (smsForwardEnabled) {
            if (telegramBotToken.isBlank()) errors.add("smsForwardEnabled but telegramBotToken kosong")
            if (telegramChatId.isBlank()) errors.add("smsForwardEnabled but telegramChatId kosong")
        }
        if (apnGuardEnabled) {
            if (apnGuardName.isBlank()) errors.add("apnGuardEnabled but apnGuardName kosong")
            if (apnGuardApn.isBlank()) errors.add("apnGuardEnabled but apnGuardApn kosong")
        }
        if (apnGuardNumeric.isNotBlank() && !Regex("^\\d{5,6}$").matches(apnGuardNumeric.trim())) {
            errors.add("apnGuardNumeric harus 5-6 digit atau kosong")
        }
        if (bandLockEnabled && BandLock.parseCsv(bandLockBands).isEmpty()) {
            errors.add("bandLockEnabled but bandLockBands kosong")
        }
        for (tok in bandLockBands.split(',', ' ', ';')) {
            val t = tok.trim()
            if (t.isEmpty()) continue
            val n = t.toIntOrNull()
            if (n == null || n !in BandLock.MIN_BAND..BandLock.MAX_BAND) {
                errors.add("bandLockBands tidak valid: $t (harus 1..71)")
            }
        }
        if (bandLockBackend !in BandLock.BACKENDS) errors.add("bandLockBackend harus auto|engineer|at|settings")
        if (bandLockFailSafeMs !in 5_000L..300_000L) errors.add("bandLockFailSafeMs harus 5000..300000")
        for ((label, cmd) in listOf("bandAtLockCmd" to bandAtLockCmd, "bandAtResetCmd" to bandAtResetCmd)) {
            if (cmd.length > 200 || cmd.any { it.isISOControl() }) errors.add("$label terlalu panjang / karakter tidak valid")
        }
        return errors
    }

    /** Returns a copy with out-of-range values clamped and invalid hosts dropped. */
    fun sanitized(): Config {
        val cleanHosts = hosts.map { it.trim() }.filter { HOST_REGEX.matches(it) }.distinct()
            .ifEmpty { DEFAULTS.hosts }
        val high = batteryHighPct.coerceIn(20, 100)
        val low = batteryLowPct.coerceIn(5, 95).coerceAtMost(high - 5).coerceAtLeast(5)
        return copy(
            hosts = cleanHosts,
            probeIntervalMs = probeIntervalMs.coerceIn(1_000L, 3_600_000L),
            probeTimeoutMs = probeTimeoutMs.coerceIn(500, 30_000),
            failuresBeforeRefresh = failuresBeforeRefresh.coerceIn(1, 20),
            airplaneMode = if (airplaneMode == "v2") "v2" else "v1",
            airplaneHoldMs = airplaneHoldMs.coerceIn(500L, 60_000L),
            dataWaitMs = dataWaitMs.coerceIn(1_000L, 120_000L),
            tetherWaitMs = tetherWaitMs.coerceIn(1_000L, 60_000L),
            refreshAttempts = refreshAttempts.coerceIn(1, 10),
            postRefreshBackoffMs = postRefreshBackoffMs.coerceIn(1_000L, 300_000L),
            rebootCooldownMs = rebootCooldownMs.coerceIn(60_000L, 86_400_000L),
            rebootHour = rebootHour.coerceIn(-1, 23),
            batteryHighPct = high,
            batteryLowPct = low,
            batteryCheckIntervalMs = batteryCheckIntervalMs.coerceIn(5_000L, 3_600_000L),
            batteryAlertLowPct = batteryAlertLowPct.coerceIn(5, 95),
            thermalLimitC = thermalLimitC.coerceIn(40, 95),
            tetherStallMin = tetherStallMin.coerceIn(1, 120),
            dataQuotaMb = dataQuotaMb.coerceIn(0, 1_000_000),
            dataAlertPct = dataAlertPct.coerceIn(10, 95),
            ltePreferredMode = ltePreferredMode.coerceIn(0, 22),
            dataSimIndex = dataSimIndex.coerceIn(-1, 1),
            telegramBotToken = telegramBotToken.trim(),
            telegramChatId = telegramChatId.trim(),
            updateUrl = updateUrl.trim(),
            aiBaseUrl = aiBaseUrl.trim(),
            aiApiKey = aiApiKey.trim(),
            aiModel = aiModel.trim(),
            quietStartHour = quietStartHour.coerceIn(0, 23),
            quietEndHour = quietEndHour.coerceIn(0, 24),
            httpApiPort = httpApiPort.coerceIn(1024, 65_535),
            adbTcpPort = if (adbTcpPort == 0) 0 else adbTcpPort.coerceIn(1024, 65_535),
            bootDelayMs = bootDelayMs.coerceIn(0L, 300_000L),
            logMaxBytes = logMaxBytes.coerceIn(16L * 1024L, 10L * 1024L * 1024L),
            apnGuardName = apnGuardName.trim(),
            apnGuardApn = apnGuardApn.trim(),
            apnGuardType = apnGuardType.trim().ifEmpty { "default,supl" },
            apnGuardNumeric = apnGuardNumeric.trim(),
            bandLockBands = BandLock.normalizeCsv(bandLockBands),
            bandLockBackend = bandLockBackend.trim().lowercase().let { if (it in BandLock.BACKENDS) it else "auto" },
            bandLockFailSafeMs = bandLockFailSafeMs.coerceIn(5_000L, 300_000L),
            bandAtLockCmd = bandAtLockCmd.trim(),
            bandAtResetCmd = bandAtResetCmd.trim()
        )
    }

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("enabled", enabled)
        o.put("hosts", JSONArray(hosts))
        o.put("probeIntervalMs", probeIntervalMs)
        o.put("probeTimeoutMs", probeTimeoutMs)
        o.put("failuresBeforeRefresh", failuresBeforeRefresh)
        o.put("airplaneMode", airplaneMode)
        o.put("airplaneHoldMs", airplaneHoldMs)
        o.put("dataWaitMs", dataWaitMs)
        o.put("tetherWaitMs", tetherWaitMs)
        o.put("refreshAttempts", refreshAttempts)
        o.put("postRefreshBackoffMs", postRefreshBackoffMs)
        o.put("escalateReboot", escalateReboot)
        o.put("rebootCooldownMs", rebootCooldownMs)
        o.put("rebootHour", rebootHour)
        o.put("batteryLimitEnabled", batteryLimitEnabled)
        o.put("batteryHighPct", batteryHighPct)
        o.put("batteryLowPct", batteryLowPct)
        o.put("batteryCheckIntervalMs", batteryCheckIntervalMs)
        o.put("batteryAlertEnabled", batteryAlertEnabled)
        o.put("batteryAlertLowPct", batteryAlertLowPct)
        o.put("thermalAlertEnabled", thermalAlertEnabled)
        o.put("thermalLimitC", thermalLimitC)
        o.put("thermalPause", thermalPause)
        o.put("rejectCalls", rejectCalls)
        o.put("powerSaverOnBoot", powerSaverOnBoot)
        o.put("adbWatchdog", adbWatchdog)
        o.put("adbTcpPort", adbTcpPort)
        o.put("autoTether", autoTether)
        o.put("autoReboot", autoReboot)
        o.put("tetherStallRecover", tetherStallRecover)
        o.put("tetherStallMin", tetherStallMin)
        o.put("dataQuotaMb", dataQuotaMb)
        o.put("dataAlertPct", dataAlertPct)
        o.put("updateUrl", updateUrl)
        o.put("aiBaseUrl", aiBaseUrl)
        o.put("aiApiKey", aiApiKey)
        o.put("aiModel", aiModel)
        o.put("smsForwardEnabled", smsForwardEnabled)
        o.put("telegramBotToken", telegramBotToken)
        o.put("telegramChatId", telegramChatId)
        o.put("telegramNotifyEnabled", telegramNotifyEnabled)
        o.put("signalAlertEnabled", signalAlertEnabled)
        o.put("lteGuardEnabled", lteGuardEnabled)
        o.put("ltePreferredMode", ltePreferredMode)
        o.put("dataSimIndex", dataSimIndex)
        o.put("quietHoursEnabled", quietHoursEnabled)
        o.put("quietStartHour", quietStartHour)
        o.put("quietEndHour", quietEndHour)
        o.put("httpApiEnabled", httpApiEnabled)
        o.put("httpApiPort", httpApiPort)
        o.put("httpApiPasswordHash", httpApiPasswordHash)
        o.put("bootDelayMs", bootDelayMs)
        o.put("logMaxBytes", logMaxBytes)
        o.put("apnGuardEnabled", apnGuardEnabled)
        o.put("apnGuardName", apnGuardName)
        o.put("apnGuardApn", apnGuardApn)
        o.put("apnGuardType", apnGuardType)
        o.put("apnGuardNumeric", apnGuardNumeric)
        o.put("bandLockEnabled", bandLockEnabled)
        o.put("bandLockBands", bandLockBands)
        o.put("bandLockBackend", bandLockBackend)
        o.put("bandLockReapply", bandLockReapply)
        o.put("bandLockFailSafeMs", bandLockFailSafeMs)
        o.put("bandAtLockCmd", bandAtLockCmd)
        o.put("bandAtResetCmd", bandAtResetCmd)
        o.put("dataAlertEnabled", dataAlertEnabled)
        o.put("techMode", techMode)
        o.put("stbRoutingEnabled", stbRoutingEnabled)
        return o
    }

    /** Config without secrets, for /status. */
    fun toPublicJson(): JSONObject {
        val o = toJson()
        o.remove("httpApiPasswordHash")
        o.remove("telegramBotToken")
        o.remove("telegramChatId")
        o.remove("aiApiKey")
        return o
    }

    companion object {
        val DEFAULTS = Config()
        val HOST_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9.\\-:]{0,252}$")

        fun isValidHttpUrl(raw: String): Boolean {
            val u = raw.trim()
            if (u.isEmpty() || u.any { it.isWhitespace() || it.isISOControl() }) return false
            return try {
                val uri = URI(u)
                val scheme = uri.scheme?.lowercase()
                val port = uri.port
                (scheme == "http" || scheme == "https") &&
                    !uri.host.isNullOrBlank() &&
                    (port == -1 || port in 1..65_535)
            } catch (_: Throwable) {
                false
            }
        }

        fun fromJson(o: JSONObject, base: Config = DEFAULTS): Config {
            val hosts = ArrayList<String>()
            val arr = o.optJSONArray("hosts")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val h = arr.optString(i, "").trim()
                    if (h.isNotEmpty()) hosts.add(h)
                }
            }
            return Config(
                enabled = o.optBoolean("enabled", base.enabled),
                hosts = if (arr != null) hosts else base.hosts,
                probeIntervalMs = o.optLong("probeIntervalMs", base.probeIntervalMs),
                probeTimeoutMs = o.optInt("probeTimeoutMs", base.probeTimeoutMs),
                failuresBeforeRefresh = o.optInt("failuresBeforeRefresh", base.failuresBeforeRefresh),
                airplaneMode = o.optString("airplaneMode", base.airplaneMode),
                airplaneHoldMs = o.optLong("airplaneHoldMs", base.airplaneHoldMs),
                dataWaitMs = o.optLong("dataWaitMs", base.dataWaitMs),
                tetherWaitMs = o.optLong("tetherWaitMs", base.tetherWaitMs),
                refreshAttempts = o.optInt("refreshAttempts", base.refreshAttempts),
                postRefreshBackoffMs = o.optLong("postRefreshBackoffMs", base.postRefreshBackoffMs),
                escalateReboot = o.optBoolean("escalateReboot", base.escalateReboot),
                rebootCooldownMs = o.optLong("rebootCooldownMs", base.rebootCooldownMs),
                rebootHour = o.optInt("rebootHour", base.rebootHour),
                batteryLimitEnabled = o.optBoolean("batteryLimitEnabled", base.batteryLimitEnabled),
                batteryHighPct = o.optInt("batteryHighPct", base.batteryHighPct),
                batteryLowPct = o.optInt("batteryLowPct", base.batteryLowPct),
                batteryCheckIntervalMs = o.optLong("batteryCheckIntervalMs", base.batteryCheckIntervalMs),
                batteryAlertEnabled = o.optBoolean("batteryAlertEnabled", base.batteryAlertEnabled),
                batteryAlertLowPct = o.optInt("batteryAlertLowPct", base.batteryAlertLowPct),
                thermalAlertEnabled = o.optBoolean("thermalAlertEnabled", base.thermalAlertEnabled),
                thermalLimitC = o.optInt("thermalLimitC", base.thermalLimitC),
                thermalPause = o.optBoolean("thermalPause", base.thermalPause),
                rejectCalls = o.optBoolean("rejectCalls", base.rejectCalls),
                powerSaverOnBoot = o.optBoolean("powerSaverOnBoot", base.powerSaverOnBoot),
                adbWatchdog = o.optBoolean("adbWatchdog", base.adbWatchdog),
                adbTcpPort = o.optInt("adbTcpPort", base.adbTcpPort),
                autoTether = o.optBoolean("autoTether", base.autoTether),
                autoReboot = o.optBoolean("autoReboot", base.autoReboot),
                tetherStallRecover = o.optBoolean("tetherStallRecover", base.tetherStallRecover),
                tetherStallMin = o.optInt("tetherStallMin", base.tetherStallMin),
                dataQuotaMb = o.optInt("dataQuotaMb", base.dataQuotaMb),
                dataAlertPct = o.optInt("dataAlertPct", base.dataAlertPct),
                updateUrl = o.optString("updateUrl", base.updateUrl),
                aiBaseUrl = o.optString("aiBaseUrl", base.aiBaseUrl),
                aiApiKey = o.optString("aiApiKey", base.aiApiKey),
                aiModel = o.optString("aiModel", base.aiModel),
                smsForwardEnabled = o.optBoolean("smsForwardEnabled", base.smsForwardEnabled),
                telegramBotToken = o.optString("telegramBotToken", base.telegramBotToken),
                telegramChatId = o.optString("telegramChatId", base.telegramChatId),
                telegramNotifyEnabled = o.optBoolean("telegramNotifyEnabled", base.telegramNotifyEnabled),
                signalAlertEnabled = o.optBoolean("signalAlertEnabled", base.signalAlertEnabled),
                lteGuardEnabled = o.optBoolean("lteGuardEnabled", base.lteGuardEnabled),
                ltePreferredMode = o.optInt("ltePreferredMode", base.ltePreferredMode),
                dataSimIndex = o.optInt("dataSimIndex", base.dataSimIndex),
                quietHoursEnabled = o.optBoolean("quietHoursEnabled", base.quietHoursEnabled),
                quietStartHour = o.optInt("quietStartHour", base.quietStartHour),
                quietEndHour = o.optInt("quietEndHour", base.quietEndHour),
                httpApiEnabled = o.optBoolean("httpApiEnabled", base.httpApiEnabled),
                httpApiPort = o.optInt("httpApiPort", base.httpApiPort),
                httpApiPasswordHash = o.optString("httpApiPasswordHash", base.httpApiPasswordHash),
                bootDelayMs = o.optLong("bootDelayMs", base.bootDelayMs),
                logMaxBytes = o.optLong("logMaxBytes", base.logMaxBytes),
                apnGuardEnabled = o.optBoolean("apnGuardEnabled", base.apnGuardEnabled),
                apnGuardName = o.optString("apnGuardName", base.apnGuardName),
                apnGuardApn = o.optString("apnGuardApn", base.apnGuardApn),
                apnGuardType = o.optString("apnGuardType", base.apnGuardType),
                apnGuardNumeric = o.optString("apnGuardNumeric", base.apnGuardNumeric),
                bandLockEnabled = o.optBoolean("bandLockEnabled", base.bandLockEnabled),
                bandLockBands = o.optString("bandLockBands", base.bandLockBands),
                bandLockBackend = o.optString("bandLockBackend", base.bandLockBackend),
                bandLockReapply = o.optBoolean("bandLockReapply", base.bandLockReapply),
                bandLockFailSafeMs = o.optLong("bandLockFailSafeMs", base.bandLockFailSafeMs),
                bandAtLockCmd = o.optString("bandAtLockCmd", base.bandAtLockCmd),
                bandAtResetCmd = o.optString("bandAtResetCmd", base.bandAtResetCmd),
                dataAlertEnabled = o.optBoolean("dataAlertEnabled", base.dataAlertEnabled),
                techMode = o.optBoolean("techMode", base.techMode),
                stbRoutingEnabled = o.optBoolean("stbRoutingEnabled", base.stbRoutingEnabled)
            )
        }
    }
}
