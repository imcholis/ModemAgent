package com.modemagent.core

import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Pure device provisioning logic: which permissions/commands are needed, how to build root
 * commands, how to detect/label readiness and which settings intent to open on Android 7 vs 8+.
 * No Android system services are touched here so it is fully unit-testable.
 */
object DeviceReadiness {
    const val PERM_SMS = "android.permission.RECEIVE_SMS"
    const val PERM_PHONE_STATE = "android.permission.READ_PHONE_STATE"
    const val PERM_CALL_PHONE = "android.permission.CALL_PHONE"
    const val PERM_STORAGE = "android.permission.WRITE_EXTERNAL_STORAGE"
    const val PERM_WRITE_SECURE = "android.permission.WRITE_SECURE_SETTINGS"
    const val APPOP_WRITE_SETTINGS = "android:write_settings"

    const val SERVICE_DIR = "/data/adb/service.d"
    const val SERVICE_SCRIPT = "01-modem-agent.sh"
    const val SERVICE_PATH = "$SERVICE_DIR/$SERVICE_SCRIPT"

    data class RuntimePermission(val name: String, val label: String)

    val RUNTIME_PERMISSIONS = listOf(
        RuntimePermission(PERM_SMS, "SMS"),
        RuntimePermission(PERM_PHONE_STATE, "Status telepon"),
        RuntimePermission(PERM_CALL_PHONE, "Panggilan"),
        RuntimePermission(PERM_STORAGE, "Penyimpanan")
    )

    data class IntentSpec(val action: String, val data: String? = null)

    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    fun grantCommand(pkg: String, permission: String): String =
        "pm grant ${quote(pkg)} ${quote(permission)}"

    fun appopsCommand(pkg: String): String =
        "appops set ${quote(pkg)} $APPOP_WRITE_SETTINGS allow"

    /** Commands equivalent to scripts/install-adb.sh for runtime + privileged permissions. */
    fun rootGrantCommands(pkg: String): List<String> =
        (RUNTIME_PERMISSIONS.map { it.name } + PERM_WRITE_SECURE).map { grantCommand(pkg, it) } +
            appopsCommand(pkg)

    fun appopsVerifyCommand(pkg: String): String =
        "appops get ${quote(pkg)} $APPOP_WRITE_SETTINGS"

    /** `appops get` output on Android 7 varies ("WRITE_SETTINGS: allow" / "android:write_settings: allow"). */
    fun appopsOutputAllowed(out: String): Boolean {
        val s = out.lowercase()
        return s.contains("allow") && !s.contains("deny") && !s.contains("ignore")
    }

    fun serviceVerifyCommand(): String =
        "test -f ${quote(SERVICE_PATH)} && test -x ${quote(SERVICE_PATH)} && echo OK"

    fun serviceInstallCommand(scriptContent: String): String {
        val body = scriptContent.replace("\r\n", "\n")
        return "mkdir -p ${quote(SERVICE_DIR)} && printf '%s' ${quote(body)} > ${quote(SERVICE_PATH)} && chmod 755 ${quote(SERVICE_PATH)}"
    }

    fun runtimeSummary(granted: Map<String, Boolean>): String {
        val missing = RUNTIME_PERMISSIONS.filter { granted[it.name] != true }
        val ok = RUNTIME_PERMISSIONS.size - missing.size
        return if (missing.isEmpty()) "Lengkap ($ok/${RUNTIME_PERMISSIONS.size})"
        else "Belum lengkap ($ok/${RUNTIME_PERMISSIONS.size}): ${missing.joinToString(", ") { it.label }}"
    }

    fun unknownSourcesIntentSpec(pkg: String, apiLevel: Int): IntentSpec =
        if (apiLevel >= 26) {
            IntentSpec(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$pkg")
        } else {
            // Android 7.1 (API 25) has no per-app unknown-sources screen.
            IntentSpec(Settings.ACTION_SECURITY_SETTINGS)
        }

    fun unknownSourcesIntent(pkg: String, apiLevel: Int): Intent {
        val spec = unknownSourcesIntentSpec(pkg, apiLevel)
        return Intent(spec.action).apply {
            if (spec.data != null) data = Uri.parse(spec.data)
        }
    }

    fun batteryWhitelistIntent(pkg: String): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg"))

    fun batteryWhitelistFallbackIntent(): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    fun dataSaverLabel(status: Int): String = when (status) {
        1 -> "Nonaktif" // RESTRICT_BACKGROUND_STATUS_DISABLED
        2 -> "Dikecualikan untuk aplikasi ini" // RESTRICT_BACKGROUND_STATUS_WHITELISTED
        3 -> "Aktif — batasi latar belakang" // RESTRICT_BACKGROUND_STATUS_ENABLED
        else -> "Tidak diketahui"
    }

    fun dataSaverRestricted(status: Int): Boolean = status == 3

    data class ReadinessInput(
        val batteryWhitelisted: Boolean,
        val runtimeOk: Boolean,
        val writeSecureOk: Boolean,
        val appopsOk: Boolean,
        val serviceLauncherOk: Boolean,
        val unknownSourcesOk: Boolean,
        val dataSaverRestricted: Boolean
    )

    data class Readiness(
        val readyCount: Int,
        val total: Int,
        val blockers: List<String>,
        val summary: String
    )

    fun buildReadiness(input: ReadinessInput): Readiness {
        val items = listOf(
            "Optimasi baterai" to input.batteryWhitelisted,
            "Izin aplikasi" to input.runtimeOk,
            "Izin sistem tulis" to (input.writeSecureOk && input.appopsOk),
            "Launcher boot" to input.serviceLauncherOk,
            "Pasang aplikasi tidak dikenal" to input.unknownSourcesOk,
            "Penghemat data" to !input.dataSaverRestricted
        )
        val ready = items.count { it.second }
        val blockers = items.filter { !it.second }.map { it.first }
        val summary = if (blockers.isEmpty()) "Siap ($ready/${items.size})"
        else "$ready dari ${items.size} siap · perlu: ${blockers.joinToString(", ")}"
        return Readiness(ready, items.size, blockers, summary)
    }
}
