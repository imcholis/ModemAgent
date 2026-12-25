package com.modemagent.sys

import android.content.Context
import android.net.Uri
import android.telephony.TelephonyManager
import com.modemagent.core.AgentLog
import com.modemagent.core.AgentService
import com.modemagent.core.AgentState
import com.modemagent.core.Apn
import com.modemagent.core.ApnBackup
import com.modemagent.core.ApnBackupData
import com.modemagent.core.ApnCliResponse
import com.modemagent.core.ApnGuard
import com.modemagent.core.ApnOpResult
import com.modemagent.core.ApnPresets
import com.modemagent.core.ApnTarget
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.core.GuardAction
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * High-level APN manager used by UI, HTTP API and AgentService guard.
 *
 * Reads try the in-process TelephonyProvider first (works read-only when the ROM
 * allows it with READ_PHONE_STATE) and fall back to the root [ApnCli]. Every write
 * goes through the root CLI (uid 0) and is verified by readback there.
 */
object ApnManager {
    private val lock = Any()
    private val SIM_NUMERIC = Regex("^\\d{5,6}$")
    private val CARRIERS_URI: Uri = Uri.parse("content://telephony/carriers")
    private val PREFERRED_URI: Uri = Uri.parse("content://telephony/carriers/preferapn")
    private val CURRENT_URI: Uri = Uri.parse("content://telephony/carriers/current")

    data class Snapshot(
        val rootAvailable: Boolean = false,
        val numeric: String = "",
        val operatorName: String = "",
        val apns: List<Apn> = emptyList(),
        val preferredId: Long = -1L,
        val preferred: Apn? = null,
        val currentId: Long = -1L,
        val source: String = "",
        val backupAt: Long = 0L,
        val backupCount: Int = 0,
        val error: String = ""
    )

    data class GuardOutcome(
        val ok: Boolean = true,
        val changed: Boolean = false,
        val action: String = "NONE",
        val message: String = "",
        val apnName: String = "",
        val apnId: Long = -1L
    )

    // ---------------------------------------------------------------- SIM info

    @Suppress("MissingPermission")
    fun simInfo(context: Context): Pair<String, String> {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val numericRaw = (tm?.simOperator ?: "").trim().ifEmpty { (tm?.networkOperator ?: "").trim() }
            val numeric = if (SIM_NUMERIC.matches(numericRaw)) numericRaw else ""
            val op = (tm?.simOperatorName ?: "").trim().ifEmpty { (tm?.networkOperatorName ?: "").trim() }
            Pair(numeric, op)
        } catch (_: Throwable) {
            Pair("", "")
        }
    }

    // ---------------------------------------------------------------- snapshot

    fun snapshot(context: Context, rootOverride: Boolean? = null): Snapshot {
        val root = rootOverride ?: Shell.isRoot()
        val (numeric, opRaw) = simInfo(context)
        val operator = opRaw.ifBlank { ApnPresets.operatorOf(numeric) }
        var source = ""
        var error = ""
        var rows: List<Apn> = emptyList()
        var preferredId = -1L
        var currentId = -1L

        val provider = readProvider(context, numeric)
        if (provider != null && (provider.rows.isNotEmpty() || !root)) {
            rows = provider.rows
            preferredId = provider.preferredId
            currentId = provider.currentId
            source = "provider"
            if (rows.isEmpty()) {
                error = if (numeric.isBlank()) "Daftar APN kosong / permission belum diberikan"
                else "Tidak ada APN untuk numeric $numeric"
            }
        } else if (root) {
            val resp = runCli(context, "list", numeric)
            if (resp.ok) {
                rows = resp.apns.map {
                    it.copy(
                        preferred = it.preferred || it.id == resp.preferredId,
                        current = if (resp.currentId > 0) it.id == resp.currentId else it.current
                    )
                }
                preferredId = resp.preferredId
                if (preferredId <= 0) preferredId = rows.firstOrNull { it.preferred }?.id ?: -1L
                currentId = resp.currentId
                source = "root"
            } else {
                error = resp.error.ifBlank { "gagal membaca APN via root" }
            }
        } else {
            error = if (provider == null) "Butuh root untuk membaca APN (provider menolak)"
            else "Daftar APN kosong"
        }

        val preferred = rows.firstOrNull { it.id == preferredId } ?: rows.firstOrNull { it.preferred }
        val backup = readBackupFile(context)
        return Snapshot(
            rootAvailable = root,
            numeric = numeric,
            operatorName = operator,
            apns = rows,
            preferredId = preferredId,
            preferred = preferred,
            currentId = currentId,
            source = source,
            backupAt = backup?.savedAt ?: 0L,
            backupCount = backup?.apns?.size ?: 0,
            error = error
        )
    }

    fun publishState(s: Snapshot) {
        AgentState.apnNumeric = s.numeric
        AgentState.apnOperator = s.operatorName
        AgentState.apnPreferredId = s.preferredId
        AgentState.apnPreferredName = s.preferred?.name ?: ""
        AgentState.apnPreferredApn = s.preferred?.apn ?: ""
        AgentState.apnCount = if (s.apns.isEmpty()) -1 else s.apns.size
        AgentState.apnError = s.error
        AgentState.apnSource = s.source
    }

    private data class ProviderData(val rows: List<Apn>, val preferredId: Long, val currentId: Long)

    private fun readProvider(context: Context, numeric: String): ProviderData? {
        return try {
            val resolver = context.contentResolver
            fun query(selection: String?, args: Array<String>?): List<Apn>? = try {
                resolver.query(CARRIERS_URI, null, selection, args, null)?.use { c -> ApnCli.readAll(c) }
            } catch (_: Throwable) {
                null
            }
            var raw: List<Apn> = when {
                numeric.isNotBlank() -> query("numeric=?", arrayOf(numeric)) ?: return null
                else -> query(null, null) ?: return null
            }
            if (raw.isEmpty() && numeric.isNotBlank()) {
                val all = query(null, null)
                if (!all.isNullOrEmpty()) raw = all
            }
            val rows = filterByNumeric(raw, numeric)
            val preferredId = queryPreferredId(resolver)
            val currentIds = queryCurrentIds(resolver)
            val marked = rows.map {
                it.copy(
                    preferred = it.preferred || it.id == preferredId,
                    current = if (currentIds.isNotEmpty()) it.id in currentIds else it.current
                )
            }
            val preferred = marked.firstOrNull { it.id == preferredId } ?: marked.firstOrNull { it.preferred }
            val currentId = currentIds.firstOrNull() ?: preferred?.id ?: -1L
            ProviderData(marked, preferredId, currentId)
        } catch (_: Throwable) {
            null
        }
    }

    private fun filterByNumeric(rows: List<Apn>, numeric: String): List<Apn> {
        val n = numeric.trim()
        if (n.isEmpty()) return rows
        if (rows.none { it.numeric.isNotBlank() }) return rows
        return rows.filter { it.numeric == n }
    }

    private fun queryPreferredId(resolver: android.content.ContentResolver): Long {
        return try {
            resolver.query(PREFERRED_URI, null, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use -1L
                val idIdx = c.getColumnIndex("_id")
                if (idIdx >= 0 && !c.isNull(idIdx)) return@use c.getLong(idIdx)
                val apnIdIdx = c.getColumnIndex("apn_id")
                if (apnIdIdx >= 0 && !c.isNull(apnIdIdx)) return@use c.getLong(apnIdIdx)
                -1L
            } ?: -1L
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun queryCurrentIds(resolver: android.content.ContentResolver): Set<Long> {
        val ids = LinkedHashSet<Long>()
        try {
            resolver.query(CURRENT_URI, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex("_id")
                if (idx >= 0 && c.moveToFirst()) {
                    do {
                        if (!c.isNull(idx)) ids.add(c.getLong(idx))
                    } while (c.moveToNext())
                }
            }
        } catch (_: Throwable) {
        }
        return ids
    }

    // -------------------------------------------------------------- root CLI

    private fun runCli(context: Context, vararg args: String): ApnCliResponse {
        val apk = context.applicationInfo.sourceDir
        val cmd = "CLASSPATH=${Shell.quote(apk)} app_process /system/bin com.modemagent.sys.ApnCli " +
            args.joinToString(" ") { Shell.quote(it) }
        val r = Shell.run(cmd, 20_000L, root = true)
        val resp = Apn.parseCliResponse(r.out)
        if (!resp.ok && resp.error.isBlank()) {
            return resp.copy(error = "ApnCli rc=${r.rc}: ${r.out.take(200)}")
        }
        return resp
    }

    // --------------------------------------------------------------- backups

    private fun backupFile(context: Context): File = File(context.filesDir, ApnBackup.FILE_NAME)

    fun readBackupFile(context: Context): ApnBackupData? {
        val f = backupFile(context)
        if (!f.exists()) return null
        return try {
            ApnBackup.decode(f.readText(Charsets.UTF_8))
        } catch (_: Throwable) {
            null
        }
    }

    private fun writeBackup(context: Context, data: ApnBackupData, fileName: String): Boolean {
        return try {
            val f = File(context.filesDir, fileName)
            f.writeText(ApnBackup.encode(data), Charsets.UTF_8)
            AgentLog.i("APN", "backup ${data.apns.size} APN (numeric=${data.numeric}) -> $fileName")
            true
        } catch (t: Throwable) {
            AgentLog.w("APN", "backup gagal: ${t.message}")
            false
        }
    }

    /** Snapshots current APNs to filesDir/apn_backup.json. */
    fun backupNow(context: Context, rootOverride: Boolean? = null): Boolean = synchronized(lock) {
        val snap = snapshot(context, rootOverride)
        if (snap.apns.isEmpty()) {
            AgentLog.w("APN", "backup dilewati: ${snap.error.ifBlank { "daftar APN kosong" }}")
            return false
        }
        writeBackup(
            context,
            ApnBackupData(System.currentTimeMillis(), snap.numeric, snap.preferredId, snap.apns),
            ApnBackup.FILE_NAME
        )
    }

    /** Current APNs encoded as backup JSON (for SAF export). */
    fun exportText(context: Context): String {
        val snap = snapshot(context)
        return ApnBackup.encode(
            ApnBackupData(System.currentTimeMillis(), snap.numeric, snap.preferredId, snap.apns)
        )
    }

    /** Validates and stores an imported backup file; keeps the old backup as *_prev.json. */
    fun importBackup(context: Context, text: String): Boolean {
        val data = ApnBackup.decode(text) ?: return false
        synchronized(lock) {
            val old = readBackupFile(context)
            if (old != null) writeBackup(context, old, ApnBackup.PREV_FILE_NAME)
            return writeBackup(context, data, ApnBackup.FILE_NAME)
        }
    }

    // --------------------------------------------------------------- mutations

    /** Error yang memblokir mutasi APN bila cadangan gagal dibuat; null bila aman lanjut. */
    internal fun backupBlocked(backupOk: Boolean): String? =
        if (backupOk) null else "Gagal membuat cadangan APN; perubahan dibatalkan"

    fun save(context: Context, input: Apn): ApnOpResult = synchronized(lock) {
        if (!Shell.isRoot()) return ApnOpResult(false, error = "Butuh akses root untuk mengubah APN")
        val (numeric, _) = simInfo(context)
        val apn = input.copy(name = input.name.trim(), apn = input.apn.trim()).normalized(numeric)
        val errors = apn.validate()
        if (errors.isNotEmpty()) return ApnOpResult(false, error = errors.joinToString("; "))
        val backupErr = backupBlocked(backupNow(context))
        if (backupErr != null) {
            AgentLog.w("APN", "save dibatalkan: $backupErr")
            return ApnOpResult(false, error = backupErr)
        }
        val cmd = if (apn.id > 0) "update" else "add"
        val resp = runCli(context, cmd, ApnCli.encodeApn(apn))
        if (!resp.ok) {
            AgentLog.w("APN", "$cmd gagal: ${resp.error}")
            return ApnOpResult(false, error = resp.error)
        }
        val id = if (apn.id > 0) apn.id else resp.id
        AgentLog.i("APN", "$cmd ok id=$id name='${apn.name}' apn='${apn.apn}' type='${apn.type}' numeric='${apn.numeric}'")
        ApnOpResult(true, id, message = if (cmd == "add") "APN ditambahkan" else "APN diperbarui")
    }

    fun delete(context: Context, id: Long): ApnOpResult = synchronized(lock) {
        if (!Shell.isRoot()) return ApnOpResult(false, error = "Butuh akses root untuk menghapus APN")
        if (id <= 0) return ApnOpResult(false, error = "id APN tidak valid")
        val snap = snapshot(context, true)
        if (snap.error.isNotBlank() && snap.apns.isEmpty()) {
            return ApnOpResult(false, error = "Gagal memverifikasi APN: ${snap.error}")
        }
        val target = snap.apns.firstOrNull { it.id == id }
            ?: return ApnOpResult(false, error = "APN id=$id tidak ada di daftar SIM aktif")
        val cfg = ConfigStore.get()
        if (cfg.apnGuardEnabled && target.matchesTarget(ApnTarget.fromConfig(cfg))) {
            return ApnOpResult(false, error = "APN ini adalah target pemulihan otomatis; nonaktifkan dulu di menu APN")
        }
        if (isDefaultApn(target)) {
            val remaining = snap.apns.count { it.id != id && isDefaultApn(it) }
            if (remaining == 0) return ApnOpResult(false, error = "APN default terakhir tidak boleh dihapus")
        }
        val backupErr = backupBlocked(backupNow(context, true))
        if (backupErr != null) {
            AgentLog.w("APN", "delete dibatalkan: $backupErr")
            return ApnOpResult(false, error = backupErr)
        }
        val resp = runCli(context, "delete", id.toString())
        if (!resp.ok) {
            AgentLog.w("APN", "delete gagal id=$id: ${resp.error}")
            return ApnOpResult(false, error = resp.error)
        }
        AgentLog.i("APN", "delete ok id=$id name='${target.name}'")
        ApnOpResult(true, id, message = "APN dihapus")
    }

    fun select(context: Context, id: Long, applyNow: Boolean = true): ApnOpResult = synchronized(lock) {
        if (!Shell.isRoot()) return ApnOpResult(false, error = "Butuh akses root untuk memilih APN")
        if (id <= 0) return ApnOpResult(false, error = "id APN tidak valid")
        val resp = runCli(context, "select", id.toString())
        if (!resp.ok) {
            AgentLog.w("APN", "select gagal id=$id: ${resp.error}")
            return ApnOpResult(false, error = resp.error)
        }
        AgentLog.i("APN", "select ok id=$id")
        val applyMsg = if (applyNow) applyConnection(context) else "tersimpan"
        ApnOpResult(true, id, message = "APN dipilih; $applyMsg")
    }

    private fun applyConnection(context: Context): String {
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
            if (r1.rc == 0 && r2.rc == 0) "koneksi data disambung ulang" else "gagal menyambung ulang data (rc ${r1.rc}/${r2.rc})"
        } catch (t: Throwable) {
            "data reconnect gagal: ${t.message}"
        }
    }

    private fun isDefaultApn(a: Apn): Boolean = Apn.typeSet(a.type).contains("default")

    fun setGuardTarget(context: Context, apn: Apn): Config {
        val cfg = ConfigStore.get()
        val numeric = apn.numeric.trim().ifBlank { simInfo(context).first }
        val updated = ConfigStore.update(
            cfg.copy(
                apnGuardEnabled = true,
                apnGuardName = apn.name.trim(),
                apnGuardApn = apn.apn.trim(),
                apnGuardType = apn.type.trim().ifEmpty { Apn.DEFAULT_TYPE },
                apnGuardNumeric = numeric
            ).sanitized()
        )
        AgentLog.i("APN", "guard target: '${updated.apnGuardName}' apn='${updated.apnGuardApn}' numeric='${updated.apnGuardNumeric}'")
        return updated
    }

    // --------------------------------------------------------------- restore

    fun restoreBackup(context: Context): ApnOpResult = synchronized(lock) {
        if (!Shell.isRoot()) return ApnOpResult(false, error = "Butuh root untuk restore APN")
        val data = readBackupFile(context) ?: return ApnOpResult(false, error = "Cadangan APN belum ada")
        val snap = snapshot(context, true)
        val curNumeric = snap.numeric
        if (data.numeric.isNotBlank() && curNumeric.isNotBlank() && data.numeric != curNumeric) {
            return ApnOpResult(false, error = "Cadangan untuk SIM ${data.numeric}, sedangkan SIM aktif $curNumeric")
        }
        if (data.apns.isEmpty()) return ApnOpResult(false, error = "Cadangan APN kosong")
        writeBackup(
            context,
            ApnBackupData(System.currentTimeMillis(), snap.numeric, snap.preferredId, snap.apns),
            ApnBackup.PREV_FILE_NAME
        )
        var inserted = 0
        var failed = 0
        for (b in data.apns) {
            val norm = b.copy(id = -1L).normalized(curNumeric)
            if (norm.validate().isNotEmpty()) {
                failed++
                continue
            }
            val exists = snap.apns.any { it.matchesTarget(ApnTarget(norm.name, norm.apn, norm.type, norm.numeric)) }
            if (exists) continue
            val add = runCli(context, "add", ApnCli.encodeApn(norm))
            if (add.ok) inserted++ else {
                failed++
                AgentLog.w("APN", "restore insert gagal '${norm.name}': ${add.error}")
            }
        }
        val after = snapshot(context, true)
        val prefBackup = ApnBackup.preferredEntry(data)
        var selected = -1L
        if (prefBackup != null) {
            val target = after.apns.firstOrNull {
                it.matchesTarget(ApnTarget(prefBackup.name, prefBackup.apn, prefBackup.type, prefBackup.numeric))
            }
            if (target != null) {
                val sel = runCli(context, "select", target.id.toString())
                if (sel.ok) selected = target.id
            }
        }
        AgentLog.i("APN", "restore backup: +$inserted APN, gagal=$failed, preferred=${if (selected > 0) selected else "-"}")
        if (inserted == 0 && failed > 0) {
            ApnOpResult(false, error = "Pemulihan gagal ($failed APN tidak valid atau gagal dipasang)")
        } else {
            val msg = "Pemulihan selesai: +$inserted APN" +
                (if (selected > 0) ", APN utama dipilih" else "") +
                (if (failed > 0) ", $failed gagal" else "")
            ApnOpResult(true, selected, message = msg)
        }
    }

    // ------------------------------------------------------------------ guard

    fun guard(context: Context, cfg: Config = ConfigStore.get()): GuardOutcome = synchronized(lock) {
        if (!cfg.apnGuardEnabled) return GuardOutcome(true, false, "NONE", "guard nonaktif")
        if (!Shell.isRoot()) return GuardOutcome(false, false, "FAILED", "Butuh root")
        val snap = snapshot(context, true)
        if (snap.error.isNotBlank() && snap.apns.isEmpty()) {
            return GuardOutcome(false, false, "FAILED", "Gagal membaca APN: ${snap.error}")
        }
        val target = ApnTarget.fromConfig(cfg)
        val backup = readBackupFile(context)?.apns ?: emptyList()
        val plan = ApnGuard.decide(snap.apns, snap.preferredId, target, backup, snap.numeric)
        when (plan.action) {
            GuardAction.NONE -> GuardOutcome(true, false, "NONE", plan.reason)
            GuardAction.FAILED -> GuardOutcome(false, false, "FAILED", plan.reason)
            GuardAction.SELECT_EXISTING -> {
                val resp = runCli(context, "select", plan.apnId.toString())
                if (!resp.ok) {
                    AgentLog.w("APN", "guard select gagal: ${resp.error}")
                    GuardOutcome(false, false, "FAILED", "select gagal: ${resp.error}")
                } else {
                    AgentLog.i("APN", "guard select existing id=${plan.apnId} name='${plan.apn?.name ?: "?"}'")
                    GuardOutcome(true, true, "SELECT_EXISTING", plan.reason, plan.apn?.name ?: target.name, plan.apnId)
                }
            }
            GuardAction.INSERT_TARGET -> {
                val apn = plan.apn
                if (apn == null) return GuardOutcome(false, false, "FAILED", "Target APN kosong")
                backupNow(context, true)
                val add = runCli(context, "add", ApnCli.encodeApn(apn))
                if (!add.ok || add.id <= 0) {
                    AgentLog.w("APN", "guard insert gagal: ${add.error}")
                    GuardOutcome(false, false, "FAILED", "insert gagal: ${add.error}")
                } else {
                    val sel = runCli(context, "select", add.id.toString())
                    if (!sel.ok) {
                        AgentLog.w("APN", "guard insert ok tapi select gagal: ${sel.error}")
                        GuardOutcome(false, false, "FAILED", "insert ok tapi select gagal: ${sel.error}", apn.name, add.id)
                    } else {
                        AgentLog.i("APN", "guard insert target id=${add.id} name='${apn.name}'")
                        GuardOutcome(true, true, "INSERT_TARGET", plan.reason, apn.name, add.id)
                    }
                }
            }
            GuardAction.RESTORE_BACKUP -> {
                var inserted = 0
                for (b in plan.restoreApns) {
                    val bt = ApnTarget(b.name, b.apn, b.type, b.numeric)
                    if (snap.apns.any { it.matchesTarget(bt) }) continue
                    val norm = b.copy(id = -1L).normalized(snap.numeric)
                    if (norm.validate().isNotEmpty()) continue
                    val add = runCli(context, "add", ApnCli.encodeApn(norm))
                    if (add.ok) inserted++
                }
                val after = snapshot(context, true)
                val targetExisting = after.apns.firstOrNull { it.matchesTarget(target) }
                if (targetExisting == null) {
                    AgentLog.w("APN", "guard restore gagal: target tidak ditemukan setelah restore")
                    GuardOutcome(false, false, "FAILED", "restore backup gagal menambahkan target")
                } else {
                    val sel = runCli(context, "select", targetExisting.id.toString())
                    if (!sel.ok) {
                        AgentLog.w("APN", "guard restore ok tapi select gagal: ${sel.error}")
                        GuardOutcome(false, false, "FAILED", "restore ok tapi select gagal: ${sel.error}", targetExisting.name, targetExisting.id)
                    } else {
                        writeBackup(
                            context,
                            ApnBackupData(System.currentTimeMillis(), after.numeric, targetExisting.id, after.apns),
                            ApnBackup.FILE_NAME
                        )
                        AgentLog.i("APN", "guard restore backup: +$inserted APN, select id=${targetExisting.id} name='${targetExisting.name}'")
                        GuardOutcome(true, true, "RESTORE_BACKUP", "restore backup (+$inserted APN)", targetExisting.name, targetExisting.id)
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------- API

    fun apiJson(context: Context, snap: Snapshot = snapshot(context, true)): JSONObject {
        val cfg = ConfigStore.get()
        val arr = JSONArray()
        for (a in snap.apns) arr.put(a.toPublicJson())
        return JSONObject()
            .put("ok", true)
            .put("rootAvailable", snap.rootAvailable)
            .put("numeric", snap.numeric)
            .put("operator", snap.operatorName)
            .put("preferredId", snap.preferredId)
            .put("preferred", snap.preferred?.toPublicJson() ?: JSONObject.NULL)
            .put("currentId", snap.currentId)
            .put("source", snap.source)
            .put("backupAt", snap.backupAt)
            .put("backupCount", snap.backupCount)
            .put("error", snap.error)
            .put("guardEnabled", cfg.apnGuardEnabled)
            .put(
                "guard",
                JSONObject()
                    .put("name", cfg.apnGuardName)
                    .put("apn", cfg.apnGuardApn)
                    .put("type", cfg.apnGuardType)
                    .put("numeric", cfg.apnGuardNumeric)
            )
            .put("apns", arr)
    }
}
