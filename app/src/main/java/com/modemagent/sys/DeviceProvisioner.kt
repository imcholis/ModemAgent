package com.modemagent.sys

import android.app.Activity
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.modemagent.core.DeviceReadiness

/**
 * Android-side device readiness checks and actions (battery whitelist, privileged
 * permissions, Magisk service.d launcher, unknown-sources OTA switch, Data Saver, root fix).
 */
object DeviceProvisioner {
    private const val ASSET_LAUNCHER = "01-modem-agent.sh"

    fun isIgnoringBatteryOptimizations(context: Context): Boolean = try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    } catch (_: Throwable) {
        false
    }

    fun openBatteryWhitelist(activity: Activity): Boolean {
        val pkg = activity.packageName
        return try {
            activity.startActivity(DeviceReadiness.batteryWhitelistIntent(pkg))
            true
        } catch (_: Throwable) {
            try {
                activity.startActivity(DeviceReadiness.batteryWhitelistFallbackIntent())
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    fun runtimePermissionStatus(context: Context): Map<String, Boolean> =
        DeviceReadiness.RUNTIME_PERMISSIONS.associate { p ->
            p.name to (ContextCompat.checkSelfPermission(context, p.name) == PackageManager.PERMISSION_GRANTED)
        }

    fun runtimeAllGranted(context: Context): Boolean = runtimePermissionStatus(context).values.all { it }

    fun hasWriteSecurePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, DeviceReadiness.PERM_WRITE_SECURE) == PackageManager.PERMISSION_GRANTED

    fun canWriteSettings(context: Context): Boolean = try {
        Settings.System.canWrite(context) || hasWriteSecurePermission(context)
    } catch (_: Throwable) {
        hasWriteSecurePermission(context)
    }

    fun writeSettingsAppOpAllowed(context: Context): Boolean = try {
        val aom = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            aom.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_WRITE_SETTINGS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            aom.checkOpNoThrow(AppOpsManager.OPSTR_WRITE_SETTINGS, Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Throwable) {
        false
    }

    fun unknownSourcesAllowed(context: Context): Boolean = try {
        if (Build.VERSION.SDK_INT >= 26) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            @Suppress("DEPRECATION")
            Settings.Secure.getInt(context.contentResolver, Settings.Secure.INSTALL_NON_MARKET_APPS, 0) == 1
        }
    } catch (_: Throwable) {
        false
    }

    fun unknownSourcesIntent(context: Context): Intent =
        DeviceReadiness.unknownSourcesIntent(context.packageName, Build.VERSION.SDK_INT)

    fun openUnknownSourcesSettings(activity: Activity): Boolean = try {
        val i = unknownSourcesIntent(activity).apply {
            if (activity !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activity.startActivity(i)
        true
    } catch (_: Throwable) {
        try {
            activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun dataSaverStatus(context: Context): Int = try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.restrictBackgroundStatus
    } catch (_: Throwable) {
        -1
    }

    fun dataSaverLabel(context: Context): String = DeviceReadiness.dataSaverLabel(dataSaverStatus(context))

    fun dataSaverRestricted(context: Context): Boolean = DeviceReadiness.dataSaverRestricted(dataSaverStatus(context))

    /** Detects whether /data/adb/service.d/01-modem-agent.sh exists and is executable. */
    fun serviceLauncherInstalled(): Boolean = try {
        val r = Shell.run(DeviceReadiness.serviceVerifyCommand(), 4_000L, root = true)
        r.ok && r.out.contains("OK")
    } catch (_: Throwable) {
        false
    }

    fun serviceLauncherMode(): String = try {
        val r = Shell.run("stat -c '%a' ${DeviceReadiness.quote(DeviceReadiness.SERVICE_PATH)}", 3_000L, root = true)
        if (r.ok) r.out.trim() else ""
    } catch (_: Throwable) {
        ""
    }

    /** Writes the bundled launcher script to /data/adb/service.d and verifies it. */
    fun installServiceLauncher(context: Context): Boolean {
        if (!Shell.isRoot()) return false
        val content = try {
            context.assets.open(ASSET_LAUNCHER).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Throwable) {
            return false
        }
        val r = Shell.run(DeviceReadiness.serviceInstallCommand(content), 8_000L, root = true)
        if (!r.ok) return false
        return serviceLauncherInstalled()
    }

    /**
     * Grants runtime + WRITE_SECURE_SETTINGS and appops write_settings through Magisk su,
     * then verifies readback. Returns false without root or if any step fails.
     */
    fun grantPrivilegedViaRoot(context: Context): Boolean {
        if (!Shell.isRoot()) return false
        for (cmd in DeviceReadiness.rootGrantCommands(context.packageName)) {
            Shell.run(cmd, 6_000L, root = true)
        }
        if (Build.VERSION.SDK_INT <= 28) {
            Shell.run(DeviceReadiness.appopsVerifyCommand(context.packageName), 3_000L, root = true)
        }
        return canWriteSettings(context) && writeSettingsAppOpAllowed(context) && runtimeAllGranted(context)
    }

    fun readiness(context: Context): DeviceReadiness.Readiness {
        val runtime = runtimePermissionStatus(context)
        return DeviceReadiness.buildReadiness(
            DeviceReadiness.ReadinessInput(
                batteryWhitelisted = isIgnoringBatteryOptimizations(context),
                runtimeOk = runtime.values.all { it },
                writeSecureOk = canWriteSettings(context),
                appopsOk = writeSettingsAppOpAllowed(context),
                serviceLauncherOk = serviceLauncherInstalled(),
                unknownSourcesOk = unknownSourcesAllowed(context),
                dataSaverRestricted = dataSaverRestricted(context)
            )
        )
    }

    fun summary(context: Context): String = readiness(context).summary

    fun blockers(context: Context): List<String> = readiness(context).blockers
}
