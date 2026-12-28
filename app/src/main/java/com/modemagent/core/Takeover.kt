package com.modemagent.core

import android.content.Context
import com.modemagent.sys.Shell
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Detects legacy / conflicting modem components and takes them over without destroying anything:
 *
 *  - files are copied to /data/local/tmp/modemagent-backup/<stamp>/ and removed from their place
 *  - Magisk modules get the `disable` flag
 *  - packages are disabled with `pm disable-user` (rollback: `pm enable <pkg>`)
 *  - conflicting settings are reset to AOSP defaults
 *  - our own 01-modem-agent.sh launcher is installed in service.d
 *
 * Two sources of [Conflict] items can be executed by [takeOver]:
 *  1. [scan] — quick heuristic scan (regex over service.d / post-fs-data.d scripts, known modules,
 *     packages, the airplane_mode_radios global) — the channel's old stack.
 *  2. [AiScanner] — BYOK LLM scan that reads scripts/modules/packages/settings and returns items.
 *
 * Every item is validated with [isAllowedTarget] before any action, so an AI answer (or injected
 * text in a scanned script) can never make the agent touch anything outside the whitelisted
 * locations / packages / settings.
 */
object Takeover {
    data class Conflict(
        val id: String,
        val title: String,
        val detail: String,
        val kind: String,   // file | module | package | setting
        val path: String,   // absolute path | module dir | package | setting key
        val risk: String = ""
    )

    const val DEFAULT_RADIOS = "cell,bluetooth,wifi,nfc,wimax"
    private const val OUR_PACKAGE = "com.modemagent"
    private const val OUR_LAUNCHER = "01-modem-agent.sh"

    /**
     * Ciri script modem lama yang sudah diubah/diganti nama: perintah yang mengubah
     * airplane/data/tethering/TTL/USB tether, plus nama modpes/pesawat/tether.
     */
    private val CONFLICT_WORDS = Regex(
        "airplane|modpes|pesawat|tether|mobile_data|rndis|usb0|tcp\\.port|batt_slate_mode|" +
            "\\bsvc\\s+(data|wifi|usb)\\b|\\bttl\\b|iptables|ip\\s+rule|setprop\\s+sys\\.usb|\\bmodem\\b",
        RegexOption.IGNORE_CASE
    )

    private val SCRIPT_DIRS = listOf(
        "/data/adb/service.d",
        "/data/adb/post-fs-data.d",
        "/system/etc/init.d"
    )
    private val STORAGE_SCRIPT_DIRS = listOf("/data/local/tmp", "/sdcard", "/sdcard/Download")
    private val LEGACY_SCRIPTS = listOf("/data/local/tmp/modpes.sh", "/sdcard/modpes.sh", "/data/local/userinit.sh")

    /** Whitelisted setting keys and the value the agent resets them to. */
    val ALLOWED_SETTINGS = mapOf(
        "airplane_mode_on" to "0",
        "airplane_mode_radios" to DEFAULT_RADIOS,
        "mobile_data" to "1",
        "tether_dun_required" to "0",
        "adb_enabled" to "1"
    )

    private val ALLOWED_FILE_PREFIXES = listOf(
        "/data/adb/service.d/",
        "/data/adb/post-fs-data.d/",
        "/system/etc/init.d/",
        "/data/local/tmp/",
        "/sdcard/"
    )

    private val PACKAGE_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

    /** True if an item target from any source (regex scan or AI) is safe to act on. */
    fun isAllowedTarget(kind: String, target: String): Boolean {
        if (target.contains("..") || target.endsWith("/") || target.contains("//") ||
            target.split('/').any { it == "." }
        ) return false
        return when (kind) {
            "file" ->
                ((ALLOWED_FILE_PREFIXES.any { target.startsWith(it) && target.length > it.length } &&
                    target != "/data/adb/service.d/$OUR_LAUNCHER") || target == "/data/local/userinit.sh")
            "module" -> target.startsWith("/data/adb/modules/") && target.length > "/data/adb/modules/".length
            "package" -> PACKAGE_REGEX.matches(target) && target != OUR_PACKAGE
            "setting" -> ALLOWED_SETTINGS.containsKey(target)
            else -> false
        }
    }

    /** Script dianggap bentrok bila nama ATAU isinya cocok [CONFLICT_WORDS]. */
    internal fun isConflictScript(name: String, content: String): Boolean =
        CONFLICT_WORDS.containsMatchIn(name) || CONFLICT_WORDS.containsMatchIn(content)

    data class ScanOutcome(val conflicts: List<Conflict>, val error: String = "") {
        val ok: Boolean get() = error.isBlank()
    }

    data class TakeOverReport(
        val lines: List<String>,
        val failed: List<Conflict>,
        val succeeded: List<Conflict>,
        val errorLines: List<String> = emptyList()
    )

    fun scan(
        runShell: (String, Long) -> Shell.Result = { cmd, timeout -> Shell.run(cmd, timeout) },
        readFile: (String) -> String? = { Shell.readFile(it) },
        exists: (String) -> Boolean = { Shell.exists(it) }
    ): List<Conflict> = scanOutcome(runShell, readFile, exists).conflicts

    /**
     * Pindai konflik sambil melacak kegagalan shell. `ls` pada direktori yang tidak ada
     * (rc 1/2) tetap normal; start gagal/timeout (rc < 0) atau command hilang (rc 127)
     * dianggap error agar pemanggil tidak melaporkan "bersih" palsu.
     */
    fun scanOutcome(
        runShell: (String, Long) -> Shell.Result = { cmd, timeout -> Shell.run(cmd, timeout) },
        readFile: (String) -> String? = { Shell.readFile(it) },
        exists: (String) -> Boolean = { Shell.exists(it) }
    ): ScanOutcome {
        var fatal = ""
        fun shell(cmd: String, timeoutMs: Long): Shell.Result {
            val r = runShell(cmd, timeoutMs)
            if (r.rc < 0 || r.rc == 127) {
                if (fatal.isEmpty()) fatal = "perintah shell gagal (rc=${r.rc}): ${r.firstLine.take(120)}"
            }
            return r
        }

        val root = shell("id -u", 3_000L)
        if (root.rc != 0 || !Shell.isUidZero(root.out)) {
            return ScanOutcome(emptyList(), "Butuh root / shell tidak tersedia")
        }

        val out = ArrayList<Conflict>()
        val reported = HashSet<String>()

        fun addConflict(c: Conflict) {
            if (reported.add(c.id)) out.add(c)
        }

        fun scanDir(dir: String, storage: Boolean) {
            val ls = shell("ls -1 ${Shell.quote(dir)} 2>/dev/null", 3_000L)
            if (ls.rc != 0) return
            for (f in ls.out.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
                if (f == OUR_LAUNCHER) continue
                // Di storage hanya ambil *.sh atau file tanpa ekstensi (mis. "modpes", "auto").
                if (storage && f.contains('.') && !f.endsWith(".sh", ignoreCase = true)) continue
                val path = "$dir/$f"
                val content = readFile(path) ?: continue
                if (isConflictScript(f, content)) {
                    addConflict(Conflict("file:$path", "Script ${dir.substringAfterLast('/')}: $f", path, "file", path))
                }
            }
        }

        // 1) service.d / post-fs-data.d / init.d + script simpanan di storage
        for (dir in SCRIPT_DIRS) scanDir(dir, storage = false)
        for (dir in STORAGE_SCRIPT_DIRS) scanDir(dir, storage = true)

        // 2) legacy modpes.sh yang tidak terbaca isinya tetap ditandai lewat nama path;
        //    userinit.sh (dipanggil ROM lewat 90userinit) dicek berdasarkan isinya
        for (p in LEGACY_SCRIPTS) {
            val content = readFile(p)
            if (content != null) {
                if (isConflictScript(p, content)) {
                    addConflict(Conflict("file:$p", "Script lama: ${p.substringAfterLast('/')}", p, "file", p))
                }
            } else if (p.endsWith("/modpes.sh") && exists(p)) {
                addConflict(Conflict("file:$p", "Script lama: ${p.substringAfterLast('/')}", p, "file", p))
            }
        }

        // 3) ACC Magisk module
        val acc = shell("ls -d /data/adb/modules/acc* 2>/dev/null", 3_000L)
        if (acc.rc == 0) {
            for (d in acc.out.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
                val disabled = exists("$d/disable")
                addConflict(
                    Conflict(
                        "module:$d",
                        "Modul Magisk ACC",
                        if (disabled) "sudah dinonaktifkan" else "$d (aktif)",
                        "module",
                        d
                    )
                )
            }
        }

        // 4) MacroDroid / AUT packages
        val pkgs = shell(
            "pm list packages 2>/dev/null | grep -i -E 'macrodroid|it\\.barbaro\\.aut|autotether'",
            5_000L
        )
        if (pkgs.rc == 0) {
            for (line in pkgs.out.lines()) {
                val p = line.removePrefix("package:").trim()
                if (p.isEmpty()) continue
                val label = if (p.lowercase().contains("macrodroid")) "MacroDroid" else "AUT – Auto USB Tether"
                addConflict(Conflict("package:$p", "App: $label", p, "package", p))
            }
        }

        // 5) conflicting global left behind by modpes.sh
        val radios = shell("settings get global airplane_mode_radios", 3_000L).out.trim()
        if (radios.isNotEmpty() && radios != "null" && radios != DEFAULT_RADIOS) {
            addConflict(
                Conflict(
                    "setting:airplane_mode_radios",
                    "airplane_mode_radios diubah",
                    "sekarang: $radios (default: $DEFAULT_RADIOS)",
                    "setting",
                    "airplane_mode_radios"
                )
            )
        }

        return ScanOutcome(out, fatal)
    }

    fun takeOver(context: Context): List<String> = takeOver(context, scan())

    /** Pindahkan file hanya setelah backup terverifikasi ada; kegagalan cp tidak pernah diikuti rm. */
    internal fun moveConflictFile(
        path: String,
        backupPath: String,
        title: String,
        runShell: (String, Long) -> Shell.Result = { cmd, timeout -> Shell.run(cmd, timeout) },
        exists: (String) -> Boolean = { Shell.exists(it) }
    ): String {
        val cp = runShell("cp -a ${Shell.quote(path)} ${Shell.quote(backupPath)}", 5_000L)
        if (cp.rc != 0 || !exists(backupPath)) {
            val detail = if (cp.out.isNotBlank()) ": ${cp.firstLine.take(80)}" else ""
            return "GAGAL backup $path (file tidak dihapus)$detail"
        }
        runShell("rm -f ${Shell.quote(path)}", 5_000L)
        return if (exists(path)) {
            "GAGAL hapus $path (backup ada di $backupPath)"
        } else {
            "DIPINDAH $title -> backup/${backupPath.substringAfterLast('/')}"
        }
    }

    /** Buat flag `disable` modul dan verifikasi flag benar-benar terbentuk. */
    internal fun disableModule(
        path: String,
        runShell: (String, Long) -> Shell.Result = { cmd, timeout -> Shell.run(cmd, timeout) },
        exists: (String) -> Boolean = { Shell.exists(it) }
    ): String {
        val flag = "$path/disable"
        runShell("touch ${Shell.quote(flag)}", 3_000L)
        return if (exists(flag)) {
            "DISABLE modul $path (flag disable; aktif lagi dengan hapus file disable)"
        } else {
            "GAGAL disable modul $path (flag disable tidak terbentuk)"
        }
    }

    /** Backup + disable a specific list of items (from quick scan or [AiScanner]). */
    fun takeOver(context: Context, items: List<Conflict>): List<String> =
        takeOverReport(context, items).lines

    /** Seperti [takeOver], plus daftar item yang gagal/sukses agar cache scan bisa diperbarui akurat. */
    fun takeOverReport(context: Context, items: List<Conflict>): TakeOverReport {
        val log = ArrayList<String>()
        val failed = ArrayList<Conflict>()
        val succeeded = ArrayList<Conflict>()
        if (!Shell.isRoot()) {
            val line = "GAGAL: butuh root (su tidak tersedia)"
            log.add(line)
            return TakeOverReport(log, items.toList(), emptyList(), listOf(line))
        }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val backup = "/data/local/tmp/modemagent-backup/$stamp"
        val mk = Shell.run("mkdir -p ${Shell.quote(backup)}", 4_000L)
        if (mk.rc == 0 && Shell.exists(backup)) log.add("Backup: $backup")
        else log.add("GAGAL membuat folder backup: $backup")

        if (items.isEmpty()) log.add("Tidak ada item untuk diambil alih")
        var skipped = 0
        for (c in items) {
            if (!isAllowedTarget(c.kind, c.path)) {
                skipped++
                failed.add(c)
                log.add("SKIP (tidak diizinkan): [${c.kind}] ${c.path}")
                continue
            }
            val line = when (c.kind) {
                "file" -> {
                    val name = c.path.substringAfterLast('/')
                    moveConflictFile(c.path, "$backup/$name", c.title)
                }
                "module" -> disableModule(c.path)
                "package" -> {
                    val r = Shell.run("pm disable-user --user 0 ${Shell.quote(c.path)}", 6_000L)
                    if (r.rc == 0) "DISABLE package ${c.path} (aktif lagi: pm enable ${c.path})"
                    else "GAGAL disable package ${c.path}: ${r.firstLine.take(80)}"
                }
                "setting" -> {
                    val value = ALLOWED_SETTINGS[c.path]
                    if (value == null) {
                        "SKIP setting tidak dikenal: ${c.path}"
                    } else {
                        val r = Shell.run("settings put global ${c.path} $value", 3_000L)
                        if (r.rc == 0) "RESET ${c.path} -> $value"
                        else "GAGAL reset ${c.path}"
                    }
                }
                else -> "SKIP tipe tidak dikenal: ${c.kind}"
            }
            log.add(line)
            if (line.startsWith("GAGAL") || line.startsWith("SKIP")) failed.add(c) else succeeded.add(c)
        }
        if (skipped > 0) log.add("$skipped item dilewati (di luar whitelist)")

        // install our own service.d launcher (idempotent)
        if (Shell.exists("/data/adb/service.d")) {
            val launcher = "#!/system/bin/sh\n" +
                "PKG=$OUR_PACKAGE\n" +
                "am start-foreground-service -n \$PKG/.core.AgentService 2>/dev/null || am startservice -n \$PKG/.core.AgentService 2>/dev/null\n"
            val r = Shell.run(
                "printf %s ${Shell.quote(launcher)} > /data/adb/service.d/$OUR_LAUNCHER && chmod 755 /data/adb/service.d/$OUR_LAUNCHER",
                4_000L
            )
            log.add(if (r.rc == 0) "PASANG launcher service.d ($OUR_LAUNCHER)" else "GAGAL pasang launcher service.d")
        }

        AgentLog.i("TAKEOVER", log.joinToString(" | "))
        val errorLines = log.filter { it.startsWith("GAGAL") || it.startsWith("SKIP") }
        return TakeOverReport(log, failed, succeeded, errorLines)
    }
}
