package com.modemagent.net

import android.Manifest
import android.os.Build
import com.modemagent.core.AgentState
import com.modemagent.core.AiScanner
import com.modemagent.core.ApkInstall
import com.modemagent.core.Check
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.core.DeviceReadiness
import com.modemagent.core.Doctor
import com.modemagent.core.Notifier
import com.modemagent.core.Takeover
import com.modemagent.core.Telegram
import com.modemagent.core.Updater
import com.modemagent.sys.AdbHealth
import com.modemagent.sys.BatteryLimiter
import com.modemagent.sys.DeviceProvisioner
import com.modemagent.sys.RadioInfo
import com.modemagent.sys.StbRouting
import com.modemagent.sys.Tethering
import org.json.JSONArray
import org.json.JSONObject

// Handler domain remote: tethering/STB, ADB, baterai, notifikasi, keamanan, OTA, doctor, sistem.

private fun AgentApi.firstString(body: JSONObject, vararg keys: String): String? {
    for (k in keys) if (body.has(k) && !body.isNull(k)) return body.optString(k, "")
    return null
}

/** Baris hasil Takeover yang menandai kegagalan/partial (GAGAL ... / SKIP ...). */
internal fun isTakeoverFailureLine(line: String): Boolean =
    line.startsWith("GAGAL") || line.startsWith("SKIP")

private fun AgentApi.stbError(res: StbRouting.Result): String =
    res.error.ifBlank { res.status.error }.ifBlank { "kesalahan tidak diketahui" }

private fun AgentApi.applyStbResult(res: StbRouting.Result) {
    val st = res.status
    setStbState(st.active, st.peerIp, st.iface, if (res.ok) "" else res.error.ifBlank { st.error })
}

private fun AgentApi.setStbState(active: Boolean, peer: String, iface: String, error: String) {
    AgentState.stbRouteActive = active
    AgentState.stbRoutePeerIp = peer
    AgentState.stbRouteInterface = iface
    AgentState.stbRouteError = error
}

// ------------------------------------------------------------------ tethering

private fun AgentApi.stbInfoJson(): JSONObject {
    val cfg = ConfigStore.get()
    val st = AgentState
    return JSONObject()
        .put("enabled", cfg.stbRoutingEnabled)
        .put("active", st.stbRouteActive ?: JSONObject.NULL)
        .put("peerIp", st.stbRoutePeerIp)
        .put("interface", st.stbRouteInterface)
        .put("error", st.stbRouteError)
        .put("tetheringOn", st.tetheringOn ?: JSONObject.NULL)
        .put("rootAvailable", root())
        .put(
            "requirements",
            JSONObject()
                .put("root", root())
                .put("tethering", st.tetheringOn == true)
                .put("tailscale", "Wajib OFF di STB (route 192.168.42.0/24)")
        )
}

private fun AgentApi.tetheringInfoJson(): JSONObject {
    val cfg = ConfigStore.get()
    val st = AgentState
    return JSONObject()
        .put("tetheringOn", st.tetheringOn ?: JSONObject.NULL)
        .put("tetherRxBytes", st.tetherRxBytes)
        .put("tetherTxBytes", st.tetherTxBytes)
        .put("autoTether", cfg.autoTether)
        .put("tetherWaitMs", cfg.tetherWaitMs)
        .put("tetherStallRecover", cfg.tetherStallRecover)
        .put("tetherStallMin", cfg.tetherStallMin)
        .put("rootAvailable", root())
        .put("stb", stbInfoJson())
}

internal fun AgentApi.tetheringAction(action: String, body: JSONObject): HttpRouter.Resp {
    return when (action) {
    "info" -> ApiResp.ok(tetheringInfoJson())
    "ensure" -> {
        if (!root()) return ApiResp.error(403, "Butuh root")
        val cfg = ConfigStore.get()
        val ok = Tethering.ensure(context, cfg.tetherWaitMs)
        AgentState.tetheringOn = ok
        if (!ok) return ApiResp.error(400, "Gagal menyalakan sharing USB")
        if (cfg.stbRoutingEnabled) {
            val stbRes = StbRouting.reapply(context)
            applyStbResult(stbRes)
            if (!stbRes.ok) {
                val err = stbError(stbRes)
                return ApiResp.fail(
                    400,
                    "Sharing USB aktif, Internet via STB gagal: $err",
                    JSONObject().put("tetheringOn", true).put("stbFailed", true).put("stbError", err)
                )
            }
        }
        ApiResp.ok(JSONObject().put("tetheringOn", true).put("message", "Sharing USB aktif"))
    }
    "restart" -> {
        if (!root()) return ApiResp.error(403, "Butuh root")
        val cfg = ConfigStore.get()
        val ok = Tethering.restart(context, cfg.tetherWaitMs)
        AgentState.tetheringOn = ok
        if (!ok) return ApiResp.error(400, "Gagal memulai ulang sharing USB")
        if (cfg.stbRoutingEnabled) {
            val stbRes = StbRouting.reapply(context)
            applyStbResult(stbRes)
            if (!stbRes.ok) {
                val err = stbError(stbRes)
                return ApiResp.fail(
                    400,
                    "Sharing USB dimulai ulang, Internet via STB gagal: $err",
                    JSONObject().put("tetheringOn", true).put("stbFailed", true).put("stbError", err)
                )
            }
        }
        ApiResp.ok(JSONObject().put("tetheringOn", true).put("message", "Sharing USB dimulai ulang"))
    }
    else -> ApiResp.error(400, "aksi tethering tidak dikenal: $action")
    }
}

internal fun AgentApi.stbAction(action: String, body: JSONObject): HttpRouter.Resp {
    return when (action) {
    "info" -> ApiResp.ok(stbInfoJson())
    "enable" -> {
        if (!body.has("enabled") || body.isNull("enabled")) {
            return ApiResp.error(400, "enabled wajib diisi (true/false)")
        }
        val raw = body.opt("enabled")
        if (raw !is Boolean) return ApiResp.error(400, "enabled harus boolean")
        val cfg = ConfigStore.get()
        if (!raw) {
            if (cfg.stbRoutingEnabled) {
                ConfigStore.mutateChecked { live -> live.copy(stbRoutingEnabled = false).sanitized() }
            }
            if (!root()) {
                setStbState(false, "", "", "Butuh root — rule mungkin masih aktif")
                return ApiResp.fail(403, "Butuh root — rule mungkin masih aktif", JSONObject().put("enabled", false))
            }
            val res = StbRouting.cleanup()
            applyStbResult(res)
            val msg = if (res.ok) "Internet via STB dinonaktifkan" else "Gagal membersihkan: ${stbError(res)}"
            return if (res.ok) ApiResp.ok(JSONObject().put("enabled", false).put("message", msg))
            else ApiResp.fail(400, msg, JSONObject().put("enabled", false))
        }
        if (!root()) {
            return ApiResp.fail(
                403,
                "Butuh root untuk Internet via STB",
                JSONObject().put("enabled", cfg.stbRoutingEnabled)
            )
        }
        if (!cfg.stbRoutingEnabled) {
            ConfigStore.mutateChecked { live ->
                if (live.stbRoutingEnabled) live else live.copy(stbRoutingEnabled = true).sanitized()
            }
        }
        if (AgentState.tetheringOn != true) {
            setStbState(false, "", "", "")
            return ApiResp.ok(
                JSONObject()
                    .put("enabled", true)
                    .put("active", false)
                    .put("message", "Menunggu Sharing USB aktif — rule belum dipasang")
            )
        }
        val res = StbRouting.reapply(context)
        applyStbResult(res)
        if (res.ok) {
            ApiResp.ok(
                JSONObject()
                    .put("enabled", true)
                    .put("active", res.status.active)
                    .put("peerIp", res.status.peerIp)
                    .put("message", "Internet via STB aktif via ${res.status.peerIp.ifBlank { "STB" }}")
            )
        } else {
            ApiResp.fail(400, "Internet via STB gagal: ${stbError(res)}", JSONObject().put("enabled", true))
        }
    }
    "reapply" -> {
        if (!ConfigStore.get().stbRoutingEnabled) {
            return ApiResp.error(400, "Aktifkan sakelar Internet via STB terlebih dahulu")
        }
        if (AgentState.tetheringOn != true) {
            return ApiResp.error(400, "Menunggu Sharing USB aktif — rule tidak diterapkan")
        }
        if (!root()) return ApiResp.error(403, "Butuh root")
        val res = StbRouting.reapply(context)
        applyStbResult(res)
        if (res.ok) {
            ApiResp.ok(
                JSONObject()
                    .put("active", res.status.active)
                    .put("peerIp", res.status.peerIp)
                    .put("message", "Internet via STB diterapkan ulang via ${res.status.peerIp.ifBlank { "STB" }}")
            )
        } else {
            ApiResp.error(400, "Gagal: ${stbError(res)}")
        }
    }
    "cleanup" -> {
        if (!root()) return ApiResp.error(403, "Butuh root")
        val willReapply = ConfigStore.get().stbRoutingEnabled
        val res = StbRouting.cleanup()
        applyStbResult(res)
        if (res.ok) {
            ApiResp.ok(
                JSONObject().put(
                    "message",
                    if (willReapply) "Rule STB dibersihkan (akan diterapkan ulang otomatis)" else "Rule STB dibersihkan"
                )
            )
        } else {
            ApiResp.error(400, "Gagal: ${stbError(res)}")
        }
    }
    else -> ApiResp.error(400, "aksi STB tidak dikenal: $action")
    }
}

// ------------------------------------------------------------------------ ADB

private fun adbStateJson(s: AdbHealth.State): JSONObject = JSONObject()
    .put("enabled", s.enabled)
    .put("adbdRunning", s.adbdRunning)
    .put("functions", s.functions)
    .put("adbInFunctions", s.adbInFunctions)
    .put("persist", s.persist)

private fun AgentApi.adbInfoJson(): JSONObject {
    val cfg = ConfigStore.get()
    val st = AgentState
    val hostIp = RadioInfo.lanIp()
    val port = cfg.adbTcpPort
    val commands = if (port > 0) {
        "adb connect $hostIp:$port\nscrcpy -s $hostIp:$port --force-adb-forward"
    } else {
        "ADB TCP nonaktif (Port 0).\nAtur port 1024–65535 untuk memakai scrcpy."
    }
    return JSONObject()
        .put("adbEnabled", st.adbEnabled ?: JSONObject.NULL)
        .put("adbdRunning", st.adbdRunning ?: JSONObject.NULL)
        .put("usbFunctions", st.usbFunctions)
        .put("adbTcpPort", st.adbTcpPort)
        .put("adbTcpListening", st.adbTcpListening ?: JSONObject.NULL)
        .put("configAdbTcpPort", port)
        .put("adbWatchdog", cfg.adbWatchdog)
        .put("rootAvailable", root())
        .put("lanIp", hostIp)
        .put("laptopCommands", commands)
}

internal fun AgentApi.adbAction(action: String, body: JSONObject): HttpRouter.Resp {
    return when (action) {
    "info" -> ApiResp.ok(adbInfoJson())
    "repair" -> {
        if (!root()) return ApiResp.error(403, "Butuh root")
        val ok = try {
            AdbHealth.ensure()
        } catch (t: Throwable) {
            false
        }
        val s = AdbHealth.state()
        AgentState.adbEnabled = s.enabled
        AgentState.adbdRunning = s.adbdRunning
        AgentState.usbFunctions = s.functions
        if (ok && s.enabled && s.adbdRunning) {
            ApiResp.ok(JSONObject().put("message", "ADB berhasil diperbaiki").put("adb", adbStateJson(s)))
        } else {
            ApiResp.fail(400, "ADB belum sehat — coba lagi atau periksa Mode Teknis", JSONObject().put("adb", adbStateJson(s)))
        }
    }
    "tcpEnable" -> {
        val cfg = ConfigStore.get()
        var port = cfg.adbTcpPort
        if (body.has("port")) {
            val raw = body.opt("port")
            val n = when (raw) {
                is Number -> raw.toInt()
                is String -> raw.trim().toIntOrNull()
                else -> null
            }
            if (n == null || n !in 1024..65535) {
                return ApiResp.error(400, "Port ADB TCP harus 1024..65535 (atau pakai /adb/tcp/disable)")
            }
            if (n != cfg.adbTcpPort) {
                ConfigStore.mutateChecked { live -> live.copy(adbTcpPort = n).sanitized() }
            }
            port = n
        }
        if (port <= 0) return ApiResp.error(400, "Port ADB TCP belum diatur (atur 1024..65535)")
        if (!root()) return ApiResp.error(403, "Butuh root untuk mengaktifkan ADB TCP")
        val ok = try {
            AdbHealth.ensureTcpAdb(port)
        } catch (t: Throwable) {
            false
        }
        AgentState.adbTcpPort = port
        AgentState.adbTcpListening = ok
        if (ok) {
            ApiResp.ok(JSONObject().put("port", port).put("listening", true).put("message", "ADB TCP aktif di port $port"))
        } else {
            ApiResp.error(400, "Gagal mengaktifkan ADB di port $port")
        }
    }
    "tcpDisable" -> {
        val cfg = ConfigStore.get()
        if (cfg.adbTcpPort != 0) {
            ConfigStore.mutateChecked { live -> live.copy(adbTcpPort = 0).sanitized() }
        }
        if (!root()) return ApiResp.error(403, "Butuh root untuk mematikan ADB TCP")
        val ok = try {
            AdbHealth.disableTcp()
        } catch (t: Throwable) {
            false
        }
        AgentState.adbTcpPort = 0
        AgentState.adbTcpListening = if (ok) false else true
        if (ok) ApiResp.ok(JSONObject().put("port", 0).put("message", "ADB TCP dimatikan"))
        else ApiResp.error(400, "Gagal mematikan ADB TCP")
    }
    else -> ApiResp.error(400, "aksi ADB tidak dikenal: $action")
    }
}

// ---------------------------------------------------------------------- power

private fun AgentApi.powerInfoJson(): JSONObject {
    val cfg = ConfigStore.get()
    val st = AgentState
    val node = if (root()) {
        try {
            BatteryLimiter.node()?.path
        } catch (_: Throwable) {
            null
        }
    } else {
        null
    }
    val temp = if (st.batteryTempTenthsC >= 0) st.batteryTempTenthsC / 10.0 else null
    return JSONObject()
        .put("batteryPct", st.batteryPct)
        .put("batteryPlugged", st.batteryPlugged ?: JSONObject.NULL)
        .put("chargingPaused", st.chargingPaused ?: JSONObject.NULL)
        .put("batteryTempC", temp ?: JSONObject.NULL)
        .put("cpuTempC", st.cpuTempC ?: JSONObject.NULL)
        .put("thermalHot", st.thermalHot)
        .put("rootAvailable", root())
        .put("chargingNode", node ?: JSONObject.NULL)
        .put(
            "config",
            JSONObject()
                .put("batteryLimitEnabled", cfg.batteryLimitEnabled)
                .put("batteryHighPct", cfg.batteryHighPct)
                .put("batteryLowPct", cfg.batteryLowPct)
                .put("batteryCheckIntervalMs", cfg.batteryCheckIntervalMs)
                .put("thermalLimitC", cfg.thermalLimitC)
                .put("thermalPause", cfg.thermalPause)
                .put("powerSaverOnBoot", cfg.powerSaverOnBoot)
                .put("batteryAlertEnabled", cfg.batteryAlertEnabled)
                .put("batteryAlertLowPct", cfg.batteryAlertLowPct)
                .put("thermalAlertEnabled", cfg.thermalAlertEnabled)
        )
}

internal fun AgentApi.powerAction(action: String, body: JSONObject): HttpRouter.Resp = when (action) {
    "info" -> ApiResp.ok(powerInfoJson())
    else -> ApiResp.error(400, "aksi baterai tidak dikenal: $action")
}

// ---------------------------------------------------------------- notifications

private fun AgentApi.notificationsInfoJson(): JSONObject {
    val cfg = ConfigStore.get()
    val smsPerm = try {
        Doctor.hasPerm(context, Manifest.permission.RECEIVE_SMS)
    } catch (_: Throwable) {
        false
    }
    return JSONObject()
        .put("telegramConfigured", Telegram.isConfigured(cfg.telegramBotToken, cfg.telegramChatId))
        .put("telegramNotifyEnabled", cfg.telegramNotifyEnabled)
        .put("telegramTokenSet", cfg.telegramBotToken.isNotBlank())
        .put("telegramChatIdSet", cfg.telegramChatId.isNotBlank())
        .put("smsForwardEnabled", cfg.smsForwardEnabled)
        .put("smsPermissionGranted", smsPerm)
        .put("batteryAlertEnabled", cfg.batteryAlertEnabled)
        .put("batteryAlertLowPct", cfg.batteryAlertLowPct)
        .put("thermalAlertEnabled", cfg.thermalAlertEnabled)
        .put("signalAlertEnabled", cfg.signalAlertEnabled)
        .put("dataAlertEnabled", cfg.dataAlertEnabled)
        .put("dataAlertPct", cfg.dataAlertPct)
        .put(
            "events",
            JSONArray()
                .put("outage")
                .put("recovered")
                .put("refresh_fail")
                .put("reboot")
                .put("ip_change")
                .put("quota_alert")
                .put("quota_full")
                .put("battery_low")
                .put("charger_unplugged")
                .put("thermal_hot")
                .put("thermal_ok")
                .put("net_fallback")
                .put("tether_stall")
                .put("apn_restored")
                .put("apn_guard_failed")
                .put("band_guard_restored")
                .put("band_error")
                .put("band_reverted")
                .put("band_revert_failed")
        )
}

internal fun AgentApi.notificationsAction(action: String, body: JSONObject): HttpRouter.Resp {
    return when (action) {
    "info" -> ApiResp.ok(notificationsInfoJson())
    "test" -> {
        val result = try {
            Notifier.testResult()
        } catch (t: Throwable) {
            Telegram.SendResult(false, t.message ?: t.javaClass.simpleName)
        }
        if (result.ok) {
            ApiResp.ok(JSONObject().put("message", "Tes notifikasi terkirim"))
        } else {
            val err = result.error.ifBlank { "kesalahan tidak diketahui" }
            val code = if (err.startsWith("http 4") || err.contains("belum diisi", ignoreCase = true)) 400 else 502
            ApiResp.error(code, "Gagal mengirim notifikasi: $err")
        }
    }
    "telegram" -> {
        val token = firstString(body, "botToken", "telegramBotToken")
        var newToken: String? = null
        if (token != null) {
            val v = token.trim()
            if (v.length > 256 || v.any { it.isISOControl() }) return ApiResp.error(400, "Token bot tidak valid")
            newToken = v
        }
        val chat = firstString(body, "chatId", "telegramChatId")
        var newChat: String? = null
        if (chat != null) {
            val v = chat.trim()
            if (v.length > 64 || v.any { it.isISOControl() || it.isWhitespace() }) {
                return ApiResp.error(400, "Chat ID tidak valid")
            }
            newChat = v
        }
        if (newToken == null && newChat == null) return ApiResp.error(400, "botToken atau chatId wajib diisi")
        val saved = try {
            ConfigStore.mutateChecked { live ->
                var next = live
                if (newToken != null) next = next.copy(telegramBotToken = newToken)
                if (newChat != null) next = next.copy(telegramChatId = newChat)
                next = next.sanitized()
                val errors = next.validate()
                if (errors.isNotEmpty()) {
                    throw ApiActionException(400, "config tidak valid: ${errors.joinToString("; ")}")
                }
                next
            }
        } catch (e: ApiActionException) {
            return ApiResp.error(e.code, e.message ?: "config tidak valid")
        }
        ApiResp.ok(
            JSONObject()
                .put("telegramConfigured", Telegram.isConfigured(saved.telegramBotToken, saved.telegramChatId))
                .put("tokenSet", saved.telegramBotToken.isNotBlank())
                .put("chatIdSet", saved.telegramChatId.isNotBlank())
        )
    }
    else -> ApiResp.error(400, "aksi notifikasi tidak dikenal: $action")
    }
}

// ------------------------------------------------------------------- security

private fun AgentApi.conflictsJson(list: List<Takeover.Conflict>): JSONArray {
    val arr = JSONArray()
    for (c in list) {
        arr.put(
            JSONObject()
                .put("id", c.id)
                .put("title", c.title)
                .put("detail", c.detail)
                .put("kind", c.kind)
                .put("path", c.path)
                .put("risk", c.risk)
        )
    }
    return arr
}

private fun AgentApi.securityInfoJson(): JSONObject = synchronized(stateLock) {
    val cfg = ConfigStore.get()
    val scan = lastSecurityScan
    val ai = lastAiScan
    JSONObject()
        .put("rejectCalls", cfg.rejectCalls)
        .put("aiConfigured", cfg.aiBaseUrl.isNotBlank() && cfg.aiModel.isNotBlank())
        .put("aiBaseUrl", cfg.aiBaseUrl)
        .put("aiModel", cfg.aiModel)
        .put("aiKeySet", cfg.aiApiKey.isNotBlank())
        .put("lastScanAt", lastSecurityScanAt)
        .put("lastScan", if (scan == null) JSONObject.NULL else conflictsJson(scan))
        .put("lastAiScanAt", lastAiScanAt)
        .put(
            "lastAiScan",
            if (ai == null) JSONObject.NULL
            else JSONObject()
                .put("ok", ai.ok)
                .put("error", ai.error)
                .put("conflicts", conflictsJson(ai.conflicts))
        )
}

internal fun AgentApi.securityAction(action: String, body: JSONObject): HttpRouter.Resp {
    return when (action) {
    "info" -> ApiResp.ok(securityInfoJson())
    "scan" -> {
        if (!root()) return ApiResp.error(403, "Butuh root")
        val outcome = try {
            Takeover.scanOutcome()
        } catch (t: Throwable) {
            return ApiResp.error(503, "Gagal memindai konflik: ${t.message ?: t.javaClass.simpleName}")
        }
        if (!outcome.ok) {
            return ApiResp.error(503, "Gagal memindai konflik: ${outcome.error}")
        }
        val list = outcome.conflicts
        synchronized(stateLock) {
            lastSecurityScan = list
            lastSecurityScanAt = System.currentTimeMillis()
        }
        ApiResp.ok(
            JSONObject()
                .put("count", list.size)
                .put("conflicts", conflictsJson(list))
                .put("message", if (list.isEmpty()) "Tidak ada konflik yang terdeteksi." else "${list.size} konflik ditemukan")
        )
    }
    "takeover" -> {
        val items: List<Takeover.Conflict>
        if (body.optBoolean("all", false)) {
            val cached = synchronized(stateLock) { lastSecurityScan }
                ?: return ApiResp.error(400, "Cari konflik terlebih dahulu")
            if (cached.isEmpty()) return ApiResp.error(400, "Tidak ada konflik untuk dinonaktifkan")
            items = cached
        } else {
            val arr = body.optJSONArray("items") ?: return ApiResp.error(400, "items wajib diisi (atau all=true)")
            if (arr.length() == 0) return ApiResp.error(400, "items kosong")
            val parsed = ArrayList<Takeover.Conflict>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: return ApiResp.error(400, "items[$i] tidak valid")
                val kind = o.optString("kind", "").trim().lowercase()
                val path = o.optString("path", o.optString("target", "")).trim()
                if (!Takeover.isAllowedTarget(kind, path)) {
                    return ApiResp.error(400, "Item tidak diizinkan: [$kind] $path")
                }
                val title = o.optString("title", path.substringAfterLast('/')).take(80)
                val detail = o.optString("detail", o.optString("reason", "")).take(300)
                val risk = o.optString("risk", "").take(16)
                parsed.add(Takeover.Conflict("$kind:$path", title, detail, kind, path, risk))
            }
            items = parsed
        }
        if (!root()) return ApiResp.error(403, "Butuh root")
        val report = try {
            Takeover.takeOverReport(context, items)
        } catch (t: Throwable) {
            return ApiResp.error(400, "Gagal menonaktifkan konflik: ${t.message ?: t.javaClass.simpleName}")
        }
        val lines = report.lines
        val out = JSONArray()
        for (l in lines) out.put(l)
        val failed = report.failed
        val succeededIds = report.succeeded.map { it.id }.toSet()
        synchronized(stateLock) {
            val base = lastSecurityScan
            if (base != null) {
                // Hanya item yang benar-benar sukses dibuang dari cache; item gagal atau
                // yang belum dipilih tetap ada agar retry all=true tidak mengulang item sukses.
                lastSecurityScan = base.filter { it.id !in succeededIds }
                lastSecurityScanAt = System.currentTimeMillis()
            }
        }
        if (failed.isNotEmpty() || report.errorLines.isNotEmpty()) {
            val firstFailure = report.errorLines.firstOrNull()?.take(160) ?: "?"
            val failureCount = report.errorLines.size
            return ApiResp.fail(
                400,
                "Pembersihan selesai dengan $failureCount kegagalan: $firstFailure",
                JSONObject().put("lines", out).put("failedCount", failureCount).put("partial", true)
            )
        }
        ApiResp.ok(JSONObject().put("lines", out).put("failedCount", 0).put("message", "Pembersihan selesai"))
    }
    "aiScan" -> {
        val cfg = ConfigStore.get()
        if (cfg.aiBaseUrl.isBlank() || cfg.aiModel.isBlank()) {
            return ApiResp.error(400, "Atur Alamat Layanan AI dan Model AI di Pengaturan terlebih dahulu")
        }
        if (!root()) return ApiResp.error(403, "Butuh root")
        val out = try {
            AiScanner.scan(cfg.aiBaseUrl, cfg.aiApiKey, cfg.aiModel)
        } catch (t: Throwable) {
            AiScanner.Outcome(false, t.message ?: t.javaClass.simpleName, emptyList())
        }
        synchronized(stateLock) {
            val now = System.currentTimeMillis()
            lastAiScan = out
            lastAiScanAt = now
            if (out.ok) {
                lastSecurityScan = out.conflicts
                lastSecurityScanAt = now
            }
        }
        if (!out.ok) return ApiResp.fail(400, "AI Scan gagal: ${out.error}")
        val msg = if (out.conflicts.isEmpty()) "AI tidak menemukan konflik yang jelas."
        else "${out.conflicts.size} konflik ditemukan"
        ApiResp.ok(JSONObject().put("count", out.conflicts.size).put("conflicts", conflictsJson(out.conflicts)).put("message", msg))
    }
    "aiConfig" -> {
        val base = firstString(body, "baseUrl", "aiBaseUrl")
        var newBase: String? = null
        if (base != null) {
            val v = base.trim()
            if (v.isNotBlank() && !Config.isValidHttpUrl(v)) {
                return ApiResp.error(400, "Alamat harus http:// atau https:// yang valid")
            }
            newBase = v
        }
        val keyRaw = firstString(body, "apiKey", "aiApiKey")
        var newKey: String? = null
        if (keyRaw != null) {
            val v = keyRaw.trim()
            if (v.length > 512 || v.any { it.isISOControl() }) return ApiResp.error(400, "Kunci API AI tidak valid")
            newKey = v
        }
        val model = firstString(body, "model", "aiModel")
        var newModel: String? = null
        if (model != null) {
            val v = model.trim()
            if (v.length > 128 || v.any { it.isISOControl() }) return ApiResp.error(400, "Model AI tidak valid")
            newModel = v
        }
        if (newBase == null && newKey == null && newModel == null) {
            return ApiResp.error(400, "baseUrl, apiKey, atau model wajib diisi")
        }
        val saved = try {
            ConfigStore.mutateChecked { live ->
                if (newBase != null && live.aiApiKey.isNotBlank() && newKey == null &&
                    newBase != live.aiBaseUrl.trim()
                ) {
                    throw ApiActionException(400, "Alamat Layanan AI berubah: isi ulang Kunci API AI")
                }
                var next = live
                if (newBase != null) next = next.copy(aiBaseUrl = newBase)
                if (newKey != null) next = next.copy(aiApiKey = newKey)
                if (newModel != null) next = next.copy(aiModel = newModel)
                next = next.sanitized()
                val errors = next.validate()
                if (errors.isNotEmpty()) {
                    throw ApiActionException(400, "config tidak valid: ${errors.joinToString("; ")}")
                }
                next
            }
        } catch (e: ApiActionException) {
            return ApiResp.error(e.code, e.message ?: "config tidak valid")
        }
        ApiResp.ok(
            JSONObject()
                .put("aiConfigured", saved.aiBaseUrl.isNotBlank() && saved.aiModel.isNotBlank())
                .put("aiBaseUrl", saved.aiBaseUrl)
                .put("aiModel", saved.aiModel)
                .put("aiKeySet", saved.aiApiKey.isNotBlank())
        )
    }
    else -> ApiResp.error(400, "aksi keamanan tidak dikenal: $action")
    }
}

// -------------------------------------------------------------------- update

private fun updateJson(info: Updater.UpdateInfo): JSONObject = JSONObject()
    .put("versionCode", info.versionCode)
    .put("versionName", info.versionName)
    .put("apkUrl", info.apkUrl)
    .put("notes", info.notes)

private fun AgentApi.updateInfoJson(): JSONObject = synchronized(updateLock) {
    val cfg = ConfigStore.get()
    val info = lastUpdate
    val id = lastDownloadId
    val state = when {
        id < 0 -> "none"
        ApkInstall.isComplete(context, id) -> "complete"
        ApkInstall.isFailed(context, id) -> "failed"
        else -> "downloading"
    }
    val newer = info != null && Updater.isNewer(Updater.currentVersionCode(), info.versionCode)
    val unknownSources = try {
        DeviceProvisioner.unknownSourcesAllowed(context)
    } catch (_: Throwable) {
        false
    }
    JSONObject()
        .put("versionName", Updater.currentVersionName())
        .put("versionCode", Updater.currentVersionCode())
        .put("updateUrl", cfg.updateUrl)
        .put("unknownSourcesAllowed", unknownSources)
        .put("updateAvailable", newer)
        .put("latest", if (info == null) JSONObject.NULL else updateJson(info))
        .put("lastCheckAt", lastUpdateAt)
        .put("lastCheckError", lastUpdateError)
        .put("downloadId", id)
        .put("downloadState", state)
        .put("lastDownloadAt", lastDownloadAt)
        .put("lastInstallMessage", lastInstallMessage)
        .put("rootAvailable", root())
}

private fun AgentApi.updateCheck(): HttpRouter.Resp {
    val url = ConfigStore.get().updateUrl.trim()
    if (url.isBlank()) return ApiResp.error(400, "Alamat pembaruan kosong.")
    val fetched = Updater.fetch(url)
    if (fetched == null) {
        val msg = "Gagal memeriksa pembaruan — alamat tidak bisa diakses."
        synchronized(updateLock) {
            lastUpdateError = msg
            lastUpdateAt = System.currentTimeMillis()
        }
        return ApiResp.error(400, msg)
    }
    val newer = Updater.isNewer(Updater.currentVersionCode(), fetched.versionCode)
    synchronized(updateLock) {
        lastUpdate = fetched
        lastUpdateAt = System.currentTimeMillis()
        lastUpdateError = ""
    }
    return ApiResp.ok(
        JSONObject()
            .put("updateAvailable", newer)
            .put("latest", updateJson(fetched))
            .put("currentVersionName", Updater.currentVersionName())
            .put("currentVersionCode", Updater.currentVersionCode())
            .put(
                "message",
                if (newer) "Pembaruan tersedia: versi ${fetched.versionName}"
                else "Sudah memakai versi terbaru (${Updater.currentVersionName()})."
            )
    )
}

private fun AgentApi.updateDownload(): HttpRouter.Resp {
    val info: Updater.UpdateInfo?
    synchronized(updateLock) { info = lastUpdate }
    if (info == null) return ApiResp.error(400, "Tekan Cek Pembaruan terlebih dahulu untuk mendapatkan tautan APK.")
    val url = info.apkUrl.ifBlank { ConfigStore.get().updateUrl.trim() }
    val path = url.substringBefore('?').substringBefore('#')
    if (!ApkInstall.isHttpUrl(url) || !path.endsWith(".apk", ignoreCase = true)) {
        return ApiResp.error(400, "Tautan APK tidak tersedia — periksa update.json")
    }
    val id = ApkInstall.download(context, url)
    if (id < 0) return ApiResp.error(400, "Gagal memulai unduhan — coba tombol Buka Rilis.")
    synchronized(updateLock) {
        lastDownloadId = id
        lastDownloadAt = System.currentTimeMillis()
        lastInstallMessage = ""
    }
    return ApiResp.status(202, JSONObject().put("queued", true).put("downloadId", id).put("message", "Mengunduh pembaruan…"))
}

private fun AgentApi.updateInstall(): HttpRouter.Resp {
    val id: Long
    val expected: Int
    synchronized(updateLock) {
        id = lastDownloadId
        expected = lastUpdate?.versionCode ?: -1
    }
    if (id < 0) return ApiResp.error(400, "Belum ada unduhan — tekan Unduh & Pasang terlebih dahulu.")
    if (ApkInstall.isFailed(context, id)) {
        synchronized(updateLock) { lastDownloadId = -1L }
        return ApiResp.error(400, "Unduhan gagal — coba lagi.")
    }
    if (!ApkInstall.isComplete(context, id)) {
        return ApiResp.fail(409, "Unduhan belum selesai", JSONObject().put("state", "downloading"))
    }
    val unknown = try {
        DeviceProvisioner.unknownSourcesAllowed(context)
    } catch (_: Throwable) {
        false
    }
    if (!unknown) {
        return ApiResp.error(403, "Izin pasang aplikasi belum aktif — buka Pengaturan Izin Pasang lalu ulangi.")
    }
    val downloaded = ApkInstall.downloadedFile(context)
    val staged = ApkInstall.stageForInstall(context, downloaded)
    try {
        downloaded.delete()
    } catch (_: Throwable) {
    }
    val file = staged.first
    var errMsg: String? = null
    if (file == null) {
        errMsg = "APK ditolak: ${staged.second ?: "gagal menyalin APK"}"
    } else {
        val verifyError = ApkInstall.verifyDownloadedApk(context, file, expected)
        if (verifyError != null) {
            try {
                file.delete()
            } catch (_: Throwable) {
            }
            errMsg = "APK ditolak: $verifyError"
        }
    }
    if (errMsg != null) {
        synchronized(updateLock) {
            lastDownloadId = -1L
            lastInstallMessage = errMsg
        }
        return ApiResp.error(400, errMsg)
    }
    val message = "APK terverifikasi — membuka penginstal aplikasi…"
    val opened = try {
        ApkInstall.installVerified(context, file!!)
    } catch (_: Throwable) {
        false
    }
    if (!opened) {
        val m = "Gagal membuka penginstal — buka Pengaturan Izin Pasang lalu coba lagi"
        synchronized(updateLock) { lastInstallMessage = m }
        return ApiResp.error(400, m)
    }
    synchronized(updateLock) {
        lastDownloadId = -1L
        lastInstallMessage = message
    }
    return ApiResp.ok(JSONObject().put("message", message))
}

internal fun AgentApi.updateAction(action: String, body: JSONObject): HttpRouter.Resp = when (action) {
    "info" -> ApiResp.ok(updateInfoJson())
    "check" -> updateCheck()
    "download" -> updateDownload()
    "install" -> updateInstall()
    else -> ApiResp.error(400, "aksi pembaruan tidak dikenal: $action")
}

// --------------------------------------------------------------------- doctor

private fun AgentApi.checksJson(list: List<Check>): JSONArray {
    val arr = JSONArray()
    for (c in list) {
        arr.put(JSONObject().put("name", c.name).put("pass", c.pass).put("detail", c.detail).put("optionalOff", c.optionalOff))
    }
    return arr
}

private fun AgentApi.doctorSummaryJson(list: List<Check>): JSONObject {
    val off = list.count { it.optionalOff }
    val checked = list.size - off
    val passed = list.count { it.pass && !it.optionalOff }
    val failed = list.count { !it.pass && !it.optionalOff }
    return JSONObject()
        .put("total", list.size)
        .put("checked", checked)
        .put("passed", passed)
        .put("failed", failed)
        .put("optionalOff", off)
        .put("summary", if (off > 0) "$passed dari $checked siap · $off opsional nonaktif" else "$passed dari ${list.size} siap")
}

private fun AgentApi.doctorInfoJson(): JSONObject {
    val runtime = DeviceProvisioner.runtimePermissionStatus(context)
    val batteryIgnoring = DeviceProvisioner.isIgnoringBatteryOptimizations(context)
    val canWrite = DeviceProvisioner.canWriteSettings(context)
    val writeSecure = DeviceProvisioner.hasWriteSecurePermission(context)
    val appops = DeviceProvisioner.writeSettingsAppOpAllowed(context)
    val launcher = DeviceProvisioner.serviceLauncherInstalled()
    val unknown = DeviceProvisioner.unknownSourcesAllowed(context)
    val dsStatus = DeviceProvisioner.dataSaverStatus(context)
    val readiness = DeviceReadiness.buildReadiness(
        DeviceReadiness.ReadinessInput(
            batteryWhitelisted = batteryIgnoring,
            runtimeOk = runtime.values.all { it },
            writeSecureOk = canWrite,
            appopsOk = appops,
            serviceLauncherOk = launcher,
            unknownSourcesOk = unknown,
            dataSaverRestricted = DeviceReadiness.dataSaverRestricted(dsStatus)
        )
    )
    val runtimeJson = JSONObject()
    for ((k, v) in runtime) runtimeJson.put(k, v)
    val blockers = JSONArray()
    for (b in readiness.blockers) blockers.put(b)
    val doctorSnap = synchronized(stateLock) { lastDoctor to lastDoctorAt }
    val last = doctorSnap.first
    val lastAt = doctorSnap.second
    return JSONObject()
        .put("rootAvailable", root())
        .put(
            "readiness",
            JSONObject()
                .put("readyCount", readiness.readyCount)
                .put("total", readiness.total)
                .put("blockers", blockers)
                .put("summary", readiness.summary)
        )
        .put(
            "checks",
            JSONObject()
                .put("batteryOptimizationIgnored", batteryIgnoring)
                .put("runtimePermissions", runtimeJson)
                .put("runtimeAllGranted", runtime.values.all { it })
                .put("runtimeSummary", DeviceReadiness.runtimeSummary(runtime))
                .put("canWriteSettings", canWrite)
                .put("hasWriteSecurePermission", writeSecure)
                .put("appopsWriteSettings", appops)
                .put("serviceLauncherInstalled", launcher)
                .put("unknownSourcesAllowed", unknown)
                .put("dataSaverStatus", dsStatus)
                .put("dataSaverLabel", DeviceReadiness.dataSaverLabel(dsStatus))
                .put("dataSaverRestricted", DeviceReadiness.dataSaverRestricted(dsStatus))
        )
        .put("lastRunAt", lastAt)
        .put(
            "lastResult",
            if (last == null) JSONObject.NULL
            else JSONObject()
                .put("ranAt", lastAt)
                .put("checks", checksJson(last))
                .put("summary", doctorSummaryJson(last))
        )
}

internal fun AgentApi.doctorAction(action: String, body: JSONObject): HttpRouter.Resp {
    return when (action) {
    "info" -> ApiResp.ok(doctorInfoJson())
    "run" -> {
        val list = try {
            Doctor.runAll(context)
        } catch (t: Throwable) {
            return ApiResp.error(400, "Pemeriksaan gagal: ${t.message ?: t.javaClass.simpleName}")
        }
        val ranAt = System.currentTimeMillis()
        synchronized(stateLock) {
            lastDoctor = list
            lastDoctorAt = ranAt
        }
        val summary = doctorSummaryJson(list)
        ApiResp.ok(
            JSONObject()
                .put("ranAt", ranAt)
                .put("checks", checksJson(list))
                .put("summary", summary)
                .put("message", summary.optString("summary"))
        )
    }
    "grant" -> {
        if (!root()) return ApiResp.error(403, "Butuh root")
        val ok = try {
            DeviceProvisioner.grantPrivilegedViaRoot(context)
        } catch (_: Throwable) {
            false
        }
        if (ok) ApiResp.ok(JSONObject().put("message", "Izin khusus diaktifkan"))
        else ApiResp.error(400, "Sebagian izin gagal — periksa langkah ADB di Mode Teknis")
    }
    "launcher" -> {
        if (!root()) return ApiResp.error(403, "Butuh root")
        val ok = try {
            DeviceProvisioner.installServiceLauncher(context)
        } catch (_: Throwable) {
            false
        }
        if (ok) ApiResp.ok(JSONObject().put("message", "Launcher service.d terpasang"))
        else ApiResp.error(400, "Gagal memasang launcher — periksa akses root")
    }
    else -> ApiResp.error(400, "aksi doctor tidak dikenal: $action")
    }
}

// --------------------------------------------------------------------- system

private fun AgentApi.endpointsJson(): JSONArray {
    val arr = JSONArray()
    for (e in HttpRouter.ENDPOINTS) arr.put(e)
    return arr
}

internal fun AgentApi.systemAction(action: String, body: JSONObject): HttpRouter.Resp = when (action) {
    "info" -> {
        val cfg = ConfigStore.get()
        val st = AgentState
        val lanIp = RadioInfo.lanIp()
        val device = listOf(Build.MANUFACTURER, Build.MODEL)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" ")
        ApiResp.ok(
            JSONObject()
                .put("versionName", Updater.currentVersionName())
                .put("versionCode", Updater.currentVersionCode())
                .put("package", context.packageName)
                .put("device", device)
                .put("android", Build.VERSION.RELEASE)
                .put("sdk", Build.VERSION.SDK_INT)
                .put("rootAvailable", root())
                .put("lanIp", lanIp)
                .put("httpApiEnabled", cfg.httpApiEnabled)
                .put("httpApiPort", cfg.httpApiPort)
                .put("dashboardUrl", "http://$lanIp:${cfg.httpApiPort}/")
                .put("passwordSet", cfg.httpApiPasswordHash.isNotBlank())
                .put("techMode", cfg.techMode)
                .put("serviceRunning", st.serviceRunning)
                .put("phase", st.phase)
                .put("endpoints", endpointsJson())
        )
    }
    else -> ApiResp.error(400, "aksi sistem tidak dikenal: $action")
}
