package com.modemagent.sys

import android.content.Context
import android.content.Intent
import android.util.Base64
import com.modemagent.core.AgentLog
import com.modemagent.core.AgentService
import com.modemagent.core.AgentState
import com.modemagent.core.BandAt
import com.modemagent.core.BandLock
import com.modemagent.core.BandOpResult
import com.modemagent.core.BandPresets
import com.modemagent.core.BandRat
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * High-level band/RAT manager used by UI, HTTP API and AgentService guard.
 *
 * Layer strategy (auto-detect):
 *  - RAT mode: Settings.Global preferred_network_mode* (root, always available).
 *  - LTE band lock: experimental MTK AT device node (root + configured templates) OR
 *    EngineerMode BandMode shortcut (manual). No NVRAM writes, no fake success.
 */
object BandManager {
    private val lock = Any()
    @Volatile private var cachedFacts: BandFacts? = null
    @Volatile private var cachedAt = 0L

    data class BandSnapshot(
        val rootAvailable: Boolean = false,
        val operatorName: String = "",
        val networkType: String = "",
        val servingBand: String = "",
        val earfcn: Int = Int.MIN_VALUE,
        val signalDbm: Int = Int.MIN_VALUE,
        val rsrp: Int = Int.MIN_VALUE,
        val rsrq: Int = Int.MIN_VALUE,
        val facts: BandFacts = BandFacts(),
        val backend: BandBackendKind = BandBackendKind.NONE,
        val backendLabel: String = "",
        val lockEnabled: Boolean = false,
        val lockBands: List<Int> = emptyList(),
        val lockState: String = "off",
        val lockError: String = "",
        val failSafeMs: Long = 30_000L,
        val atLockCmd: String = "",
        val atResetCmd: String = ""
    )

    fun invalidateFacts() {
        cachedFacts = null
        cachedAt = 0L
    }

    fun detectFacts(rootOverride: Boolean? = null, force: Boolean = false): BandFacts {
        val now = System.currentTimeMillis()
        val root = rootOverride ?: Shell.isRoot()
        val cached = cachedFacts
        if (!force && cached != null && cached.isRoot == root && now - cachedAt < 60_000L) return cached
        if (!root) {
            val f = BandFacts(isRoot = false)
            cachedFacts = f
            cachedAt = now
            return f
        }
        val props = try {
            Shell.run("getprop ro.board.platform; getprop ro.mediatek.platform; getprop ro.hardware", 4_000L).out.lowercase()
        } catch (_: Throwable) {
            ""
        }
        val mtk = props.contains("mt") || props.contains("mediatek") || props.contains("mtk")
        val engineer = try {
            val r = Shell.run("pm path com.mediatek.engineermode", 4_000L)
            r.rc == 0 && r.out.contains("package:")
        } catch (_: Throwable) {
            false
        }
        val atNode = try {
            val out = Shell.run("ls /dev/ttyC0 /dev/ttyC1 /dev/ttyC2 2>/dev/null", 4_000L).out
            out.lineSequence().map { it.trim() }.firstOrNull { BandAt.isAllowedDeviceNode(it) } ?: ""
        } catch (_: Throwable) {
            ""
        }
        val facts = BandFacts(
            isRoot = true,
            isMtk = mtk,
            engineerPackage = engineer,
            atNode = atNode,
            atWriteConfigured = false,
            settingsAvailable = true
        )
        cachedFacts = facts
        cachedAt = now
        return facts
    }

    private fun atWriteConfigured(cfg: Config): Boolean =
        BandAt.isValidTemplate(cfg.bandAtLockCmd) && BandAt.isValidTemplate(cfg.bandAtResetCmd)

    fun backendFor(facts: BandFacts, cfg: Config): BandBackendKind {
        val withWrite = facts.copy(atWriteConfigured = atWriteConfigured(cfg))
        return BandBackendSelector.preferred(withWrite, cfg.bandLockBackend)
    }

    fun snapshot(context: Context, rootOverride: Boolean? = null, cfg: Config = ConfigStore.get()): BandSnapshot {
        val root = rootOverride ?: Shell.isRoot()
        val facts = detectFacts(rootOverride = root)
        val backend = backendFor(facts, cfg)
        return BandSnapshot(
            rootAvailable = root,
            operatorName = AgentState.operatorName,
            networkType = AgentState.networkType,
            servingBand = AgentState.lteBand,
            earfcn = AgentState.lteEarfcn,
            signalDbm = AgentState.signalDbm,
            rsrp = AgentState.signalRsrp,
            rsrq = AgentState.signalRsrq,
            facts = facts,
            backend = backend,
            backendLabel = BandBackendSelector.describe(backend),
            lockEnabled = cfg.bandLockEnabled,
            lockBands = BandLock.parseCsv(cfg.bandLockBands),
            lockState = AgentState.bandLockState.ifBlank { "off" },
            lockError = AgentState.bandLockError,
            failSafeMs = cfg.bandLockFailSafeMs,
            atLockCmd = cfg.bandAtLockCmd,
            atResetCmd = cfg.bandAtResetCmd
        )
    }

    fun publishState(snap: BandSnapshot) {
        AgentState.bandLockBackend = snap.backendLabel
        AgentState.bandLockBands = BandLock.csv(snap.lockBands)
        AgentState.bandLockError = snap.lockError
        if (snap.lockState.isNotBlank()) AgentState.bandLockState = snap.lockState
    }

    /** Apply LTE band lock via the detected backend; verifies response/readback. */
    fun applyBands(
        context: Context,
        bandsInput: List<Int>,
        cfg: Config = ConfigStore.get(),
        reconnect: Boolean = true
    ): BandOpResult = synchronized(lock) {
        if (!Shell.isRoot()) return BandOpResult(false, error = "Butuh akses root untuk mengunci band")
        val bands = bandsInput.filter { it in BandLock.MIN_BAND..BandLock.MAX_BAND }.distinct().sorted()
        val errors = BandLock.validateBands(bands)
        if (errors.isNotEmpty()) return BandOpResult(false, error = errors.joinToString("; "))
        val facts = detectFacts(rootOverride = true, force = true)
        val backend = backendFor(facts, cfg)
        when (backend) {
            BandBackendKind.AT_WRITE -> {
                val cmd = BandAt.buildCommand(cfg.bandAtLockCmd, bands)
                    ?: return BandOpResult(false, error = "Perintah AT kunci belum diisi atau tidak valid")
                val resp = sendAt(context, cmd, facts.atNode)
                if (!resp.ok) {
                    AgentLog.w("BAND", "AT lock gagal: ${resp.error}")
                    return BandOpResult(false, error = resp.error)
                }
                if (!BandAt.isSuccessResponse(resp.response)) {
                    AgentLog.w("BAND", "AT lock ditolak: ${resp.response.take(120)}")
                    return BandOpResult(false, error = "Modem menolak perintah: ${resp.response.take(120)}")
                }
                AgentLog.i("BAND", "lock bands=${BandLock.csv(bands)} via AT ${facts.atNode}: ${resp.response.take(80)}")
            }
            BandBackendKind.ENGINEER -> {
                AgentLog.w("BAND", "auto lock tidak tersedia; EngineerMode manual")
                return BandOpResult(false, error = "Lock Band LTE otomatis tidak tersedia; buka EngineerMode MTK (Band Mode) untuk mengatur manual")
            }
            else -> return BandOpResult(false, error = "Metode kunci band tidak tersedia di ROM ini (perlu MediaTek + akses AT + perintah AT)")
        }
        AgentState.bandLockAppliedAt = System.currentTimeMillis()
        AgentState.bandLockState = "applied"
        AgentState.bandLockError = ""
        val recon = if (reconnect) reconnectRadio(context) else "menunggu pemulihan koneksi"
        BandOpResult(true, message = "Band dikunci ke ${BandLock.label(bands)}; $recon")
    }

    /** Reset band lock to auto/all bands. */
    fun resetBands(
        context: Context,
        cfg: Config = ConfigStore.get(),
        reconnect: Boolean = true
    ): BandOpResult = synchronized(lock) {
        if (!Shell.isRoot()) return BandOpResult(false, error = "Butuh akses root")
        val facts = detectFacts(rootOverride = true, force = true)
        val backend = backendFor(facts, cfg)
        val unsupported = BandBackendSelector.resetSupportError(backend)
        if (unsupported != null) {
            AgentLog.w("BAND", "reset lock ditolak (backend=${BandBackendSelector.describe(backend)}): $unsupported")
            return BandOpResult(false, error = unsupported)
        }
        val cmd = BandAt.buildCommand(cfg.bandAtResetCmd, emptyList())
            ?: return BandOpResult(false, error = "Perintah AT reset belum diisi atau tidak valid")
        val resp = sendAt(context, cmd, facts.atNode)
        if (!resp.ok) return BandOpResult(false, error = resp.error)
        if (!BandAt.isSuccessResponse(resp.response)) {
            return BandOpResult(false, error = "Modem menolak perintah reset: ${resp.response.take(120)}")
        }
        AgentLog.i("BAND", "reset band via AT: ${resp.response.take(80)}")
        AgentState.bandLockAppliedAt = 0L
        AgentState.bandLockState = "off"
        AgentState.bandLockError = ""
        val recon = if (reconnect) reconnectRadio(context) else "menunggu pemulihan koneksi"
        BandOpResult(true, message = "Lock Band LTE dilepas ke semua band; $recon")
    }

    /** Apply RAT preferred-network mode via Settings.Global (exact target). */
    fun setRatMode(context: Context, mode: Int, reconnect: Boolean = true): BandOpResult = synchronized(lock) {
        if (!Shell.isRoot()) return BandOpResult(false, error = "Butuh akses root untuk mengubah mode jaringan")
        if (mode !in 0..22) return BandOpResult(false, error = "Mode jaringan tidak valid (0..22)")
        val res = NetworkGuard.setMode(mode)
        if (!res.ok) {
            AgentLog.w("BAND", "RAT mode=$mode gagal: ${res.error}")
            return BandOpResult(false, error = res.error.ifBlank { "Gagal mengubah mode jaringan" })
        }
        val changed = res.changes.isNotEmpty()
        AgentLog.i("BAND", "RAT mode=$mode changes=${res.changes.joinToString("; ").ifBlank { "sudah sesuai" }}")
        val recon = if (reconnect) reconnectRadio(context) else ""
        val detail = if (changed) "Mode jaringan diubah ke ${BandRat.label(mode)}" else "Mode jaringan sudah ${BandRat.label(mode)}"
        BandOpResult(true, message = detail + if (recon.isNotBlank()) "; $recon" else "")
    }

    fun openEngineerMode(context: Context): Boolean {
        val pkg = "com.mediatek.engineermode"
        try {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                AgentLog.i("BAND", "membuka EngineerMode")
                return true
            }
        } catch (t: Throwable) {
            AgentLog.w("BAND", "getLaunchIntent EngineerMode gagal: ${t.message}")
        }
        val candidates = listOf(
            "$pkg/$pkg.BandMode",
            "$pkg/$pkg.bandmode.BandMode",
            "$pkg/$pkg.BandModeSimSelect",
            "$pkg/$pkg.bandmode.BandModeSimSelect"
        )
        for (c in candidates) {
            val r = Shell.run("am start -n ${Shell.quote(c)}", 5_000L)
            if (r.rc == 0 && !r.out.contains("Error", ignoreCase = true)) {
                AgentLog.i("BAND", "membuka EngineerMode via $c")
                return true
            }
        }
        AgentLog.w("BAND", "EngineerMode tidak bisa dibuka")
        return false
    }

    private data class AtResp(val ok: Boolean, val response: String = "", val error: String = "")

    private fun sendAt(context: Context, cmd: String, node: String): AtResp {
        if (!BandAt.isAllowedDeviceNode(node)) return AtResp(false, error = "Node AT tidak valid: $node")
        val b64 = Base64.encodeToString(cmd.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val apk = context.applicationInfo.sourceDir
        val full = "CLASSPATH=${Shell.quote(apk)} app_process /system/bin com.modemagent.sys.BandCli at " +
            "${Shell.quote(b64)} ${Shell.quote(node)}"
        val r = Shell.run(full, 15_000L, root = true)
        val json = r.out.lines().map { it.trim() }.lastOrNull { it.startsWith("{") }
            ?: return AtResp(false, error = "BandCli rc=${r.rc}: ${r.out.take(150)}")
        return try {
            val o = JSONObject(json)
            AtResp(o.optBoolean("ok", false), o.optString("response", ""), o.optString("error", ""))
        } catch (t: Throwable) {
            AtResp(false, error = t.message ?: "parse error")
        }
    }

    private fun reconnectRadio(context: Context): String {
        val cfg = ConfigStore.get()
        if (cfg.enabled) {
            return try {
                AgentService.start(context, AgentService.ACTION_REFRESH)
                "pemulihan koneksi dimasukkan ke antrean"
            } catch (t: Throwable) {
                "gagal queue refresh: ${t.message}"
            }
        }
        return try {
            val r1 = Shell.run("svc data disable", 5_000L)
            Thread.sleep(1_000L)
            val r2 = Shell.run("svc data enable", 5_000L)
            if (r1.rc == 0 && r2.rc == 0) "koneksi data disambung ulang" else "data toggle rc=${r1.rc}/${r2.rc}"
        } catch (t: Throwable) {
            "data reconnect gagal: ${t.message}"
        }
    }

    fun apiJson(context: Context, snap: BandSnapshot = snapshot(context)): JSONObject {
        val bandsArr = JSONArray()
        for (b in snap.lockBands) bandsArr.put(b)
        val presetsArr = JSONArray()
        for (p in BandPresets.ALL) {
            val arr = JSONArray()
            for (b in p.bands) arr.put(b)
            presetsArr.put(JSONObject().put("label", p.label).put("bands", arr).put("description", p.description))
        }
        val facts = snap.facts
        val ratOptions = JSONArray()
        for ((mode, label) in BandRat.OPTIONS) ratOptions.put(JSONObject().put("mode", mode).put("label", label))
        return JSONObject()
            .put("ok", true)
            .put("rootAvailable", snap.rootAvailable)
            .put("operator", snap.operatorName)
            .put("networkType", snap.networkType)
            .put("servingBand", snap.servingBand)
            .put("earfcn", if (snap.earfcn != Int.MIN_VALUE) snap.earfcn else JSONObject.NULL)
            .put("signalDbm", if (snap.signalDbm != Int.MIN_VALUE) snap.signalDbm else JSONObject.NULL)
            .put("rsrp", if (snap.rsrp != Int.MIN_VALUE) snap.rsrp else JSONObject.NULL)
            .put("rsrq", if (snap.rsrq != Int.MIN_VALUE) snap.rsrq else JSONObject.NULL)
            .put("backend", snap.backend.name.lowercase())
            .put("backendLabel", snap.backendLabel)
            .put("ratSupported", BandBackendSelector.ratSupported(facts))
            .put("engineerAvailable", facts.engineerPackage)
            .put("atNode", facts.atNode)
            .put("atWriteConfigured", atWriteConfigured(ConfigStore.get()))
            .put("lockEnabled", snap.lockEnabled)
            .put("lockBands", bandsArr)
            .put("lockState", snap.lockState)
            .put("lockError", snap.lockError)
            .put("lockAppliedAt", AgentState.bandLockAppliedAt)
            .put("failSafeMs", snap.failSafeMs)
            .put("presets", presetsArr)
            .put("ratOptions", ratOptions)
            .put(
                "facts",
                JSONObject()
                    .put("isRoot", facts.isRoot)
                    .put("isMtk", facts.isMtk)
                    .put("engineerPackage", facts.engineerPackage)
                    .put("atNode", facts.atNode)
                    .put("settingsAvailable", facts.settingsAvailable)
            )
    }
}
