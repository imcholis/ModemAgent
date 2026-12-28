package com.modemagent.net

import android.content.Context
import com.modemagent.core.AgentState
import com.modemagent.core.AiScanner
import com.modemagent.core.Apn
import com.modemagent.core.ApnBackup
import com.modemagent.core.ApnBackupData
import com.modemagent.core.ApnOpResult
import com.modemagent.core.ApnPresets
import com.modemagent.core.BandLock
import com.modemagent.core.BandRat
import com.modemagent.core.Check
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.core.DataUsage
import com.modemagent.core.IpTracker
import com.modemagent.core.Preset
import com.modemagent.core.QuietHours
import com.modemagent.core.Takeover
import com.modemagent.core.Updater
import com.modemagent.sys.ApnManager
import com.modemagent.sys.BandManager
import com.modemagent.sys.NetworkGuard
import com.modemagent.sys.NetworkProbe
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Implementasi endpoint dashboard full-remote. Semua aksi menjalankan modul
 * core/sys yang sama dengan UI Android; thread HTTP worker menjalankan operasi
 * sinkron (probe, tethering, AI scan, OTA) sementara aksi antrean (refresh/
 * reboot/airplane-test) diteruskan ke handler AgentService lewat [Host].
 */
class AgentApi(
    internal val context: Context,
    internal val host: Host
) {
    interface Host {
        fun startService()
        fun stopService()
        fun requestRefresh()
        fun reboot(): Boolean
        fun airplaneTest(): Boolean
        fun post(block: () -> Unit)
        fun refreshApnState()
        fun refreshBandState()
        fun rootAvailable(): Boolean
    }

    // State in-memory (sama seperti state lokal Activity di UI Android).
    // Semua field cache di bawah ini diakses lewat [stateLock] karena worker HTTP berjalan paralel.
    internal val stateLock = Any()
    internal var lastDoctor: List<Check>? = null
    internal var lastDoctorAt: Long = 0L
    internal var lastSecurityScan: List<Takeover.Conflict>? = null
    internal var lastSecurityScanAt: Long = 0L
    internal var lastAiScan: AiScanner.Outcome? = null
    internal var lastAiScanAt: Long = 0L
    internal val updateLock = Any()
    internal var lastUpdate: Updater.UpdateInfo? = null
    internal var lastUpdateAt: Long = 0L
    internal var lastUpdateError: String = ""
    internal var lastDownloadId: Long = -1L
    internal var lastDownloadAt: Long = 0L
    internal var lastInstallMessage: String = ""

    fun hooks(): ApiHooks = ApiHooks(
        service = { action, body -> service(action, body) },
        network = { action, body -> network(action, body) },
        tethering = { action, body -> tetheringAction(action, body) },
        stb = { action, body -> stbAction(action, body) },
        adb = { action, body -> adbAction(action, body) },
        power = { action, body -> powerAction(action, body) },
        notifications = { action, body -> notificationsAction(action, body) },
        security = { action, body -> securityAction(action, body) },
        update = { action, body -> updateAction(action, body) },
        doctor = { action, body -> doctorAction(action, body) },
        system = { action, body -> systemAction(action, body) }
    )

    internal fun root(): Boolean = try {
        host.rootAvailable()
    } catch (_: Throwable) {
        false
    }

    // ----------------------------------------------------------- service/recovery

    private fun service(action: String, body: JSONObject): HttpRouter.Resp {
        return when (action) {
        "info" -> {
            val cfg = ConfigStore.get()
            val st = AgentState
            val quiet = QuietHours.isQuiet(
                QuietHours.currentHour(),
                cfg.quietHoursEnabled,
                cfg.quietStartHour,
                cfg.quietEndHour
            )
            ApiResp.ok(
                JSONObject()
                    .put("serviceRunning", st.serviceRunning)
                    .put("enabled", cfg.enabled)
                    .put("phase", st.phase)
                    .put("internetOk", st.internetOk ?: JSONObject.NULL)
                    .put("rootAvailable", st.rootAvailable ?: JSONObject.NULL)
                    .put("consecutiveFailures", st.consecutiveFailures)
                    .put("lastProbeAt", st.lastProbeAt)
                    .put("lastProbeLatencyMs", st.lastProbeLatencyMs)
                    .put("lastProbeHost", st.lastProbeHost)
                    .put("lastProbeDetail", st.lastProbeDetail)
                    .put("lastRefreshAt", st.lastRefreshAt)
                    .put("lastRefreshOk", st.lastRefreshOk ?: JSONObject.NULL)
                    .put("lastRefreshTrigger", st.lastRefreshTrigger)
                    .put("refreshCount", st.refreshCount)
                    .put("rebootCount", st.rebootCount)
                    .put("quiet", quiet)
                    .put("thermalHot", st.thermalHot)
                    .put("lastError", st.lastError)
                    .put("preset", presetName(cfg))
                    .put("presets", presetsJson())
                    .put("config", recoveryConfigJson(cfg))
            )
        }
        "presets" -> ApiResp.ok(
            JSONObject()
                .put("preset", presetName(ConfigStore.get()))
                .put("presets", presetsJson())
        )
        "start" -> {
            host.startService()
            ApiResp.status(202, JSONObject().put("queued", true))
        }
        "stop" -> {
            host.stopService()
            ApiResp.status(202, JSONObject().put("queued", true))
        }
        "agent" -> {
            if (!body.has("enabled") || body.isNull("enabled")) {
                return ApiResp.error(400, "enabled wajib diisi (true/false)")
            }
            val raw = body.opt("enabled")
            if (raw !is Boolean) return ApiResp.error(400, "enabled harus boolean")
            if (ConfigStore.get().enabled != raw) {
                ConfigStore.mutateChecked { cfg ->
                    if (cfg.enabled == raw) cfg else cfg.copy(enabled = raw).sanitized()
                }
                if (raw) host.startService() else host.stopService()
            }
            ApiResp.ok(JSONObject().put("enabled", raw).put("serviceRunning", AgentState.serviceRunning))
        }
        "probe" -> {
            val cfg = ConfigStore.get()
            val pr = NetworkProbe.probeAny(cfg.hosts, cfg.probeTimeoutMs)
            ApiResp.ok(
                JSONObject()
                    .put("reachable", pr.ok)
                    .put("host", pr.host)
                    .put("latencyMs", pr.latencyMs)
                    .put("detail", pr.detail)
            )
        }
        "preset" -> {
            val raw = body.optString("name", "").trim().lowercase(Locale.US)
            val preset = Preset.values().firstOrNull {
                it.name.lowercase(Locale.US) == raw || it.label.lowercase(Locale.US) == raw
            } ?: return ApiResp.error(400, "preset tidak dikenal (stabil|agresif|hemat)")
            val saved = try {
                ConfigStore.mutateChecked { cfg ->
                    val next = preset.apply(cfg).sanitized()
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
                    .put("preset", preset.name.lowercase(Locale.US))
                    .put("label", preset.label)
                    .put("config", saved.toPublicJson())
            )
        }
        else -> ApiResp.error(400, "aksi layanan tidak dikenal: $action")
        }
    }

    private fun presetMatches(cfg: Config, p: Preset): Boolean {
        val t = p.apply(cfg)
        return cfg.probeIntervalMs == t.probeIntervalMs &&
            cfg.failuresBeforeRefresh == t.failuresBeforeRefresh &&
            cfg.airplaneHoldMs == t.airplaneHoldMs &&
            cfg.refreshAttempts == t.refreshAttempts &&
            cfg.postRefreshBackoffMs == t.postRefreshBackoffMs &&
            cfg.escalateReboot == t.escalateReboot
    }

    private fun presetName(cfg: Config): String {
        for (p in Preset.values()) if (presetMatches(cfg, p)) return p.name.lowercase(Locale.US)
        return ""
    }

    private fun presetsJson(): JSONArray {
        val arr = JSONArray()
        for (p in Preset.values()) {
            val applied = p.apply(Config.DEFAULTS)
            arr.put(
                JSONObject()
                    .put("name", p.name.lowercase(Locale.US))
                    .put("label", p.label)
                    .put("description", p.description)
                    .put(
                        "values",
                        JSONObject()
                            .put("probeIntervalMs", applied.probeIntervalMs)
                            .put("failuresBeforeRefresh", applied.failuresBeforeRefresh)
                            .put("airplaneHoldMs", applied.airplaneHoldMs)
                            .put("refreshAttempts", applied.refreshAttempts)
                            .put("postRefreshBackoffMs", applied.postRefreshBackoffMs)
                            .put("escalateReboot", applied.escalateReboot)
                    )
            )
        }
        return arr
    }

    private fun recoveryConfigJson(c: Config): JSONObject = JSONObject()
        .put("hosts", JSONArray(c.hosts))
        .put("probeIntervalMs", c.probeIntervalMs)
        .put("probeTimeoutMs", c.probeTimeoutMs)
        .put("failuresBeforeRefresh", c.failuresBeforeRefresh)
        .put("airplaneMode", c.airplaneMode)
        .put("airplaneHoldMs", c.airplaneHoldMs)
        .put("dataWaitMs", c.dataWaitMs)
        .put("tetherWaitMs", c.tetherWaitMs)
        .put("refreshAttempts", c.refreshAttempts)
        .put("postRefreshBackoffMs", c.postRefreshBackoffMs)
        .put("escalateReboot", c.escalateReboot)
        .put("autoReboot", c.autoReboot)
        .put("rebootCooldownMs", c.rebootCooldownMs)
        .put("rebootHour", c.rebootHour)
        .put("quietHoursEnabled", c.quietHoursEnabled)
        .put("quietStartHour", c.quietStartHour)
        .put("quietEndHour", c.quietEndHour)

    // ------------------------------------------------------------------ network

    private fun network(action: String, body: JSONObject): HttpRouter.Resp {
        return when (action) {
        "info" -> ApiResp.ok(networkInfo())
        "apply" -> {
            if (!root()) return ApiResp.error(403, "Butuh root")
            val cfg = ConfigStore.get()
            val res = try {
                NetworkGuard.enforce(cfg.lteGuardEnabled, cfg.ltePreferredMode, cfg.dataSimIndex)
            } catch (t: Throwable) {
                NetworkGuard.WriteResult(false, error = t.message ?: t.javaClass.simpleName)
            }
            val arr = JSONArray()
            for (c in res.changes) arr.put(c)
            if (!res.ok) {
                return ApiResp.fail(
                    400,
                    res.error.ifBlank { "Gagal menerapkan guard jaringan" },
                    JSONObject().put("changes", arr)
                )
            }
            ApiResp.ok(
                JSONObject()
                    .put("changes", arr)
                    .put("message", if (res.changes.isEmpty()) "Tidak ada perubahan" else res.changes.joinToString("; "))
            )
        }
        else -> ApiResp.error(400, "aksi jaringan tidak dikenal: $action")
        }
    }

    private fun networkInfo(): JSONObject {
        val cfg = ConfigStore.get()
        val st = AgentState
        val du = DataUsage.current()
        val used = if (du.usedBytes > 0L) du.usedBytes else st.dataUsageBytes
        val quotaBytes = cfg.dataQuotaMb.toLong() * 1024L * 1024L
        val usagePct = if (cfg.dataQuotaMb > 0 && used >= 0 && quotaBytes > 0) {
            ((used * 100L + quotaBytes / 2) / quotaBytes).coerceAtLeast(0L)
        } else {
            null
        }
        val history = JSONArray()
        for (e in IpTracker.history()) {
            history.put(JSONObject().put("ip", e.ip).put("at", e.at))
        }
        val (simNumeric, simOperator) = ApnManager.simInfo(context)
        return JSONObject()
            .put("operator", st.operatorName)
            .put("networkType", st.networkType)
            .put("band", st.lteBand)
            .put("earfcn", if (st.lteEarfcn != Int.MIN_VALUE) st.lteEarfcn else JSONObject.NULL)
            .put("rsrp", if (st.signalRsrp != Int.MIN_VALUE) st.signalRsrp else JSONObject.NULL)
            .put("rsrq", if (st.signalRsrq != Int.MIN_VALUE) st.signalRsrq else JSONObject.NULL)
            .put("signalLevel", st.signalLevel)
            .put("signalDbm", if (st.signalDbm != Int.MIN_VALUE) st.signalDbm else JSONObject.NULL)
            .put("mobileIp", st.mobileIp)
            .put("ipChangedAt", st.ipChangedAt)
            .put("ipHistory", history)
            .put("dataUsageBytes", used)
            .put("dataUsageRxBytes", du.usedRx)
            .put("dataUsageTxBytes", du.usedTx)
            .put("dataUsageMonth", du.monthKey)
            .put("usagePct", usagePct ?: JSONObject.NULL)
            .put("dataQuotaMb", cfg.dataQuotaMb)
            .put("dataAlertPct", cfg.dataAlertPct)
            .put("dataAlertEnabled", cfg.dataAlertEnabled)
            .put("lteGuardEnabled", cfg.lteGuardEnabled)
            .put("ltePreferredMode", cfg.ltePreferredMode)
            .put("dataSimIndex", cfg.dataSimIndex)
            .put("simNumeric", simNumeric)
            .put("simOperator", simOperator)
            .put("rootAvailable", root())
            .put("mobileIpLast", IpTracker.last())
            .put("ipLastChangeAt", IpTracker.lastChangeAt())
    }

    // ---------------------------------------------------------------------- APN

    fun apn(action: String, body: JSONObject): HttpRouter.Resp {
        return when (action) {
        "list" -> {
            val snap = try {
                ApnManager.snapshot(context, rootOverride = root())
            } catch (t: Throwable) {
                ApnManager.Snapshot(rootAvailable = root(), error = t.message ?: t.javaClass.simpleName)
            }
            ApnManager.publishState(snap)
            if (snap.error.isNotBlank() && snap.apns.isEmpty()) {
                val code = apnReadErrorCode(snap.rootAvailable, snap.error)
                return HttpRouter.Resp(code, ApnManager.apiJson(context, snap).toString())
            }
            HttpRouter.Resp(200, ApnManager.apiJson(context, snap).toString())
        }
        "save" -> {
            val parsed = try {
                Apn.fromJson(body)
            } catch (t: Throwable) {
                return apnErr(400, "JSON APN tidak valid: ${t.message}")
            }
            var apn = parsed
            if (apn.id > 0 && !body.has("password")) {
                // Daftar APN publik tidak memuat password; update tanpa field password
                // mempertahankan password lama. Wajib baca daftar terkini dulu agar
                // kegagalan baca tidak diam-diam mengosongkan password.
                val snap = try {
                    ApnManager.snapshot(context, rootOverride = null)
                } catch (t: Throwable) {
                    return apnErr(400, "Gagal membaca APN: ${t.message ?: t.javaClass.simpleName}")
                }
                if (snap.apns.isEmpty() && snap.error.isNotBlank()) {
                    return apnErr(apnReadErrorCode(snap.rootAvailable, snap.error), "Gagal membaca APN: ${snap.error}")
                }
                val existing = snap.apns.firstOrNull { it.id == apn.id }
                    ?: return apnErr(400, "APN id=${apn.id} tidak ada di daftar SIM aktif")
                apn = apn.copy(password = existing.password)
            }
            apnMutationResult(ApnManager.save(context, apn), "id")
        }
        "delete" -> {
            val id = body.optLong("id", -1L)
            if (id <= 0) return apnErr(400, "id wajib diisi")
            apnMutationResult(ApnManager.delete(context, id), "id")
        }
        "select" -> {
            val id = body.optLong("id", -1L)
            if (id <= 0) return apnErr(400, "id wajib diisi")
            val apply = body.optBoolean("apply", true)
            apnMutationResult(ApnManager.select(context, id, applyNow = apply), "id")
        }
        "restore" -> apnMutationResult(ApnManager.restoreBackup(context), "preferredId")
        "presets" -> apnPresetsResult()
        "preset" -> apnPresetResult(body)
        "backup" -> apnBackupResult()
        "export" -> apnExportResult()
        "import" -> apnImportResult(body)
        "guard" -> apnGuardResult(body)
        else -> apnErr(400, "aksi APN tidak dikenal: $action")
        }
    }

    private fun apnPresetsResult(): HttpRouter.Resp {
        val (numeric, operator) = ApnManager.simInfo(context)
        val active = JSONArray()
        for (p in ApnPresets.forNumeric(numeric)) active.put(presetJson(p))
        val all = JSONArray()
        for (p in ApnPresets.ALL) all.put(presetJson(p))
        return ApiResp.ok(
            JSONObject()
                .put("numeric", numeric)
                .put("operator", operator.ifBlank { ApnPresets.operatorOf(numeric) })
                .put("presets", active)
                .put("allPresets", all)
        )
    }

    private fun presetJson(p: com.modemagent.core.ApnPreset): JSONObject =
        p.toApn().toPublicJson()
            .put("operator", p.operator)
            .put("index", ApnPresets.ALL.indexOf(p))

    private fun apnPresetResult(body: JSONObject): HttpRouter.Resp {
        val all = ApnPresets.ALL
        val chosen = when {
            body.has("index") -> {
                val idx = body.optInt("index", -1)
                if (idx !in all.indices) return apnErr(400, "index preset tidak valid")
                all[idx]
            }
            body.has("numeric") -> {
                val n = body.optString("numeric", "").trim()
                all.firstOrNull { it.numeric == n }
            }
            body.has("operator") -> {
                val op = body.optString("operator", "").trim()
                all.firstOrNull { it.operator.equals(op, ignoreCase = true) }
            }
            else -> null
        } ?: return apnErr(400, "Preset tidak ditemukan (isi index, numeric, atau operator)")
        val (simNumeric, _) = ApnManager.simInfo(context)
        if (simNumeric.isNotBlank() && chosen.numeric.isNotBlank() && chosen.numeric != simNumeric) {
            return apnErr(400, "Preset untuk operator lain (SIM aktif $simNumeric)")
        }
        return apnMutationResult(ApnManager.save(context, chosen.toApn()), "id")
    }

    private fun apnBackupResult(): HttpRouter.Resp {
        if (!root()) return apnErr(403, "Butuh akses root untuk membuat cadangan APN")
        val snap = try {
            ApnManager.snapshot(context, rootOverride = true)
        } catch (t: Throwable) {
            return apnErr(400, "Gagal membaca APN: ${t.message ?: t.javaClass.simpleName}")
        }
        if (snap.apns.isEmpty()) {
            if (snap.error.isNotBlank()) {
                return apnErr(apnReadErrorCode(snap.rootAvailable, snap.error), "Gagal membuat cadangan APN: ${snap.error}")
            }
            return apnErr(400, "Gagal membuat cadangan APN (daftar APN kosong atau tidak terbaca)")
        }
        if (!ApnManager.backupNow(context, true)) return apnErr(500, "Gagal menulis cadangan APN")
        val backup = ApnManager.readBackupFile(context)
        host.refreshApnState()
        return ApiResp.ok(
            JSONObject()
                .put("backupAt", backup?.savedAt ?: System.currentTimeMillis())
                .put("backupCount", backup?.apns?.size ?: 0)
                .put("message", "Cadangan APN dibuat")
        )
    }

    private fun apnExportResult(): HttpRouter.Resp {
        val snap = try {
            ApnManager.snapshot(context, rootOverride = root())
        } catch (t: Throwable) {
            return apnErr(400, "Gagal membaca APN: ${t.message ?: t.javaClass.simpleName}")
        }
        if (snap.apns.isEmpty()) {
            if (snap.error.isNotBlank()) {
                return apnErr(apnReadErrorCode(snap.rootAvailable, snap.error), "Gagal membaca APN: ${snap.error}")
            }
            return apnErr(400, "Tidak ada APN untuk diekspor")
        }
        // Password APN tidak ikut diekspor lewat HTTP; ekspor lengkap dengan kredensial
        // tetap tersedia dari APK (SAF).
        val redacted = snap.apns.map { it.copy(password = "") }
        val encoded = ApnBackup.encode(ApnBackupData(System.currentTimeMillis(), snap.numeric, snap.preferredId, redacted))
        val text = try {
            JSONObject(encoded).put("secretsIncluded", false).toString(2)
        } catch (_: Throwable) {
            encoded
        }
        return HttpRouter.Resp(200, text, "application/json; charset=utf-8")
    }

    private fun apnImportResult(body: JSONObject): HttpRouter.Resp {
        if (!root()) return apnErr(403, "Butuh akses root untuk mengimpor cadangan APN")
        val text = body.toString()
        if (text.length > ApnBackup.MAX_BACKUP_BYTES) {
            return apnErr(400, "File cadangan APN terlalu besar (maks ${ApnBackup.MAX_BACKUP_BYTES / 1024} KB)")
        }
        if (!ApnManager.importBackup(context, text)) {
            return apnErr(400, "File cadangan APN tidak valid")
        }
        val backup = ApnManager.readBackupFile(context)
        host.refreshApnState()
        return ApiResp.ok(
            JSONObject()
                .put("backupAt", backup?.savedAt ?: 0L)
                .put("backupCount", backup?.apns?.size ?: 0)
                .put("message", "Cadangan diimpor — tekan Pulihkan untuk menerapkan")
        )
    }

    private fun apnGuardResult(body: JSONObject): HttpRouter.Resp {
        if (body.has("targetId")) {
            val id = body.optLong("targetId", -1L)
            if (id <= 0) return apnErr(400, "targetId tidak valid")
            val snap = try {
                ApnManager.snapshot(context, rootOverride = root())
            } catch (t: Throwable) {
                return apnErr(400, "Gagal membaca APN: ${t.message ?: t.javaClass.simpleName}")
            }
            if (snap.apns.isEmpty() && snap.error.isNotBlank()) {
                return apnErr(apnReadErrorCode(snap.rootAvailable, snap.error), "Gagal membaca APN: ${snap.error}")
            }
            val apn = snap.apns.firstOrNull { it.id == id }
                ?: return apnErr(400, "APN id=$id tidak ada di daftar SIM aktif")
            val saved = ApnManager.setGuardTarget(context, apn)
            host.refreshApnState()
            return ApiResp.ok(
                JSONObject()
                    .put("message", "Target pemulihan otomatis disimpan: ${apn.name}")
                    .put("guard", guardJson(saved))
                    .put("config", saved.toPublicJson())
            )
        }
        val saved = try {
            ConfigStore.mutateChecked { cfg ->
                var next = cfg
                if (body.has("enabled")) {
                    val raw = body.opt("enabled")
                    if (raw !is Boolean) throw ApiActionException(400, "enabled harus boolean")
                    next = next.copy(apnGuardEnabled = raw)
                }
                if (body.has("name")) next = next.copy(apnGuardName = body.optString("name", next.apnGuardName))
                if (body.has("apn")) next = next.copy(apnGuardApn = body.optString("apn", next.apnGuardApn))
                if (body.has("type")) next = next.copy(apnGuardType = body.optString("type", next.apnGuardType))
                if (body.has("numeric")) next = next.copy(apnGuardNumeric = body.optString("numeric", next.apnGuardNumeric))
                val nextSanitized = next.sanitized()
                val errors = nextSanitized.validate()
                if (errors.isNotEmpty()) {
                    throw ApiActionException(400, "config guard tidak valid: ${errors.joinToString("; ")}")
                }
                nextSanitized
            }
        } catch (e: ApiActionException) {
            return apnErr(e.code, e.message ?: "config guard tidak valid")
        }
        host.refreshApnState()
        return ApiResp.ok(
            JSONObject()
                .put("guard", guardJson(saved))
                .put("config", saved.toPublicJson())
        )
    }

    private fun guardJson(c: Config): JSONObject = JSONObject()
        .put("enabled", c.apnGuardEnabled)
        .put("name", c.apnGuardName)
        .put("apn", c.apnGuardApn)
        .put("type", c.apnGuardType)
        .put("numeric", c.apnGuardNumeric)

    private fun apnMutationResult(res: ApnOpResult, idKey: String): HttpRouter.Resp {
        return if (res.ok) {
            host.refreshApnState()
            ApiResp.ok(JSONObject().put(idKey, res.id).put("message", res.message))
        } else {
            val code = if (isRootError(res.error)) 403 else 400
            apnErr(code, res.error)
        }
    }

    private fun apnErr(code: Int, message: String): HttpRouter.Resp = ApiResp.error(code, message)

    private fun isRootError(message: String): Boolean =
        message.contains("root", ignoreCase = true) ||
            message.contains("permission", ignoreCase = true) ||
            message.contains("izin", ignoreCase = true)

    private fun apnReadErrorCode(rootAvailable: Boolean, error: String): Int =
        if (!rootAvailable || isRootError(error)) 403 else 503

    // --------------------------------------------------------------------- Band

    fun band(action: String, body: JSONObject): HttpRouter.Resp {
        return when (action) {
        "info" -> {
            val snap = BandManager.snapshot(context, rootOverride = root())
            BandManager.publishState(snap)
            HttpRouter.Resp(200, BandManager.apiJson(context, snap).toString())
        }
        "lock" -> {
            val bands = parseBandsFromBody(body)
            if (bands.isEmpty()) return ApiResp.error(400, "bands wajib diisi (contoh [3,8,40])")
            if (!root()) return ApiResp.error(403, "Butuh root untuk mengunci band")
            val cfg = ConfigStore.get()
            val res = BandManager.applyBands(context, bands, cfg, reconnect = body.optBoolean("reconnect", true))
            if (!res.ok) {
                val code = if (isRootError(res.error)) 403 else 400
                return ApiResp.error(code, res.error)
            }
            val saved = ConfigStore.mutateChecked { live ->
                live.copy(bandLockEnabled = true, bandLockBands = BandLock.csv(bands), bandLockReapply = true).sanitized()
            }
            AgentState.bandLockBands = saved.bandLockBands
            AgentState.bandLockAppliedAt = System.currentTimeMillis()
            AgentState.bandLockState = "applied"
            AgentState.bandLockError = ""
            host.refreshBandState()
            val arr = JSONArray()
            for (b in bands) arr.put(b)
            ApiResp.ok(JSONObject().put("bands", arr).put("message", res.message))
        }
        "rat" -> {
            val mode = body.optInt("mode", -1)
            if (mode !in 0..22) return ApiResp.error(400, "mode RAT tidak valid (0..22)")
            if (!root()) return ApiResp.error(403, "Butuh root untuk mengubah mode jaringan")
            val res = BandManager.setRatMode(context, mode, reconnect = body.optBoolean("reconnect", true))
            if (!res.ok) return ApiResp.error(if (isRootError(res.error)) 403 else 400, res.error)
            ConfigStore.mutateChecked { live ->
                live.copy(ltePreferredMode = mode, lteGuardEnabled = true).sanitized()
            }
            host.refreshBandState()
            ApiResp.ok(
                JSONObject().put("mode", mode)
                    .put("label", BandRat.label(mode))
                    .put("message", res.message)
            )
        }
        "reset" -> {
            if (!root()) return ApiResp.error(403, "Butuh root")
            val cfg = ConfigStore.get()
            val res = BandManager.resetBands(context, cfg, reconnect = body.optBoolean("reconnect", true))
            if (!res.ok) return ApiResp.error(if (isRootError(res.error)) 403 else 400, res.error)
            ConfigStore.mutateChecked { live ->
                live.copy(bandLockEnabled = false, bandLockBands = "").sanitized()
            }
            AgentState.bandLockAppliedAt = 0L
            AgentState.bandLockState = "off"
            AgentState.bandLockError = ""
            host.refreshBandState()
            ApiResp.ok(JSONObject().put("message", res.message))
        }
        "engineer" -> {
            if (!root()) return ApiResp.error(403, "Butuh root")
            val ok = BandManager.openEngineerMode(context)
            if (ok) ApiResp.ok(JSONObject().put("message", "Menu MTK dibuka — pilih Band Mode"))
            else ApiResp.error(400, "Menu MTK tidak tersedia di perangkat ini")
        }
        else -> ApiResp.error(400, "aksi band tidak dikenal: $action")
        }
    }

    private fun parseBandsFromBody(body: JSONObject): List<Int> {
        val arr = body.optJSONArray("bands")
        if (arr != null) {
            val out = ArrayList<Int>()
            for (i in 0 until arr.length()) {
                val n = arr.optInt(i, -1)
                if (n in BandLock.MIN_BAND..BandLock.MAX_BAND) out.add(n)
            }
            return out.distinct().sorted()
        }
        return BandLock.parseCsv(body.optString("bands", ""))
    }
}
