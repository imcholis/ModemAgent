package com.modemagent.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager
import com.modemagent.sys.AdbHealth
import com.modemagent.sys.ApnManager
import com.modemagent.sys.DeviceProvisioner
import com.modemagent.sys.BandBackendSelector
import com.modemagent.sys.BandManager
import com.modemagent.sys.BatteryLimiter
import com.modemagent.sys.NetworkGuard
import com.modemagent.sys.NetworkProbe
import com.modemagent.sys.RadioInfo
import com.modemagent.sys.Shell
import com.modemagent.sys.Tethering
import java.util.Locale

data class Check(val name: String, val pass: Boolean, val detail: String, val optionalOff: Boolean = false)

/**
 * Self-test ("Doctor"): checks every capability the agent depends on and reports
 * exactly what is present/missing — the audit trail the old setup never had.
 * Root-only checks show "butuh root" instead of raw shell errors when su is missing.
 */
object Doctor {
    private fun isRootLaunchFailure(text: String): Boolean =
        text.contains("Cannot run program", ignoreCase = true) ||
            (text.contains("su", ignoreCase = true) && text.contains("error=2", ignoreCase = true))

    internal fun airplaneCheck(result: Shell.Result, cfg: Config): Check {
        if (result.rc == 0) {
            return Check("airplane", true, "airplane_mode_on=${result.out.trim()} mode=${cfg.airplaneMode}")
        }
        val raw = result.out.trim()
        val detail = when {
            isRootLaunchFailure(raw) -> "Perlu akses root"
            raw.isBlank() -> "gagal membaca airplane_mode"
            else -> raw.take(160)
        }
        return Check("airplane", false, detail)
    }

    internal fun bandLockCheck(
        cfg: Config,
        backendKind: com.modemagent.sys.BandBackendKind,
        snap: BandManager.BandSnapshot
    ): Check {
        val backendText = BandBackendSelector.describe(backendKind)
        val pass = !cfg.bandLockEnabled ||
            (backendKind != com.modemagent.sys.BandBackendKind.NONE &&
                snap.lockState == "applied" &&
                BandLock.servingAllowed(snap.servingBand, snap.lockBands))
        return Check(
            "band-lock",
            pass,
            "enabled=${cfg.bandLockEnabled} backend=$backendText bands=${BandLock.label(snap.lockBands)} " +
                "state=${snap.lockState} err=${snap.lockError.ifBlank { "-" }} failSafeMs=${cfg.bandLockFailSafeMs}",
            optionalOff = !cfg.bandLockEnabled
        )
    }

    internal fun writeSettingsCheck(canWrite: Boolean, writeSecure: Boolean, appops: Boolean): Check {
        val appopsText = if (appops) "allow" else "ditolak"
        return Check(
            "perm-write-secure",
            canWrite && (writeSecure || appops),
            "canWrite=$canWrite writeSecure=$writeSecure appops=$appopsText"
        )
    }

    internal fun bandCheck(
        networkType: String,
        servingBand: String,
        earfcn: Int,
        signalLevel: Int,
        signalDbm: Int
    ): Check {
        val net = networkType.trim().takeUnless { it.isEmpty() || it == "?" } ?: ""
        val band = servingBand.trim().takeUnless { it.isEmpty() || it == "?" } ?: ""
        val earfcnText = if (earfcn != Int.MIN_VALUE) earfcn.toString() else "-"
        return Check(
            "band",
            band.isNotEmpty() || net.isNotEmpty(),
            "rat=${net.ifEmpty { "-" }} band=${band.ifEmpty { "-" }} earfcn=$earfcnText " +
                "signal=${RadioInfo.formatSignal(signalLevel, signalDbm)}"
        )
    }

    internal fun apnGuardPass(plan: GuardPlan, apnCount: Int, numeric: String): Boolean =
        numeric.isNotBlank() && apnCount > 0 && plan.action == GuardAction.NONE && plan.reason.contains("sudah sesuai")

    /**
     * Builds the radio check from live telephony data with AgentState fallback.
     * "?" means the network type could not be read (e.g. phone permission missing),
     * so it must neither pass the check nor leak as a literal technical value.
     */
    internal fun radioCheck(
        netType: Int,
        telephonyOperator: String,
        stateNet: String,
        stateOp: String,
        signalLevel: Int,
        signalDbm: Int
    ): Check {
        val telephonyName = if (netType != 0) RadioInfo.netTypeName(netType) else ""
        val knownTelephony = telephonyName.takeUnless { it.isBlank() || it == "?" } ?: ""
        val knownState = stateNet.trim().takeUnless { it.isBlank() || it == "?" } ?: ""
        val netText = knownTelephony.ifEmpty { knownState }.ifEmpty { "-" }
        val opText = telephonyOperator.ifBlank { stateOp }.ifBlank { "-" }
        val radioReady = knownTelephony.isNotEmpty() || knownState.isNotEmpty()
        return Check(
            "radio",
            radioReady,
            "op=$opText net=$netText signal=${RadioInfo.formatSignal(signalLevel, signalDbm)}"
        )
    }

    @SuppressLint("MissingPermission")
    fun runAll(context: Context): List<Check> {
        val out = ArrayList<Check>()
        val cfg = ConfigStore.get()
        val root = Shell.isRoot()
        AgentState.rootAvailable = root

        out.add(Check("root", root, if (root) "uid=0" else "su tidak tersedia (butuh Magisk/root; mode monitor-only)"))
        out.add(
            Check(
                "device",
                true,
                "${if (Build.MANUFACTURER.equals(Build.MODEL, ignoreCase = true)) Build.MODEL else "${Build.MANUFACTURER} ${Build.MODEL}"} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            )
        )

        if (root) {
            val ap = Shell.run("settings get global airplane_mode_on", 3_000L)
            out.add(airplaneCheck(ap, cfg))
        } else {
            out.add(Check("airplane", false, "butuh root"))
        }

        val svc = Shell.which("svc")
        val rndis = NetworkProbe.ifaceUp("rndis") || Shell.run("ip addr 2>/dev/null | grep -q rndis", 3_000L).rc == 0
        val writeSecure = Tethering.hasWriteSecurePermission(context)
        out.add(
            Check(
                "tethering",
                rndis || (svc && root),
                "svc=$svc rndis=$rndis root=$root writeSecureSettings=$writeSecure state=${Tethering.isOn()}"
            )
        )

        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val phonePerm = context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val netType = if (phonePerm) {
            try {
                tm?.dataNetworkType ?: 0
            } catch (_: Throwable) {
                0
            }
        } else {
            0
        }
        val operator = if (phonePerm) {
            try {
                tm?.networkOperatorName?.ifBlank { tm.networkOperator } ?: ""
            } catch (_: Throwable) {
                ""
            }
        } else {
            ""
        }
        val stateNet = AgentState.networkType
        val stateOp = AgentState.operatorName
        out.add(
            radioCheck(
                netType = netType,
                telephonyOperator = operator,
                stateNet = stateNet,
                stateOp = stateOp,
                signalLevel = AgentState.signalLevel,
                signalDbm = AgentState.signalDbm
            )
        )
        out.add(
            Check(
                "mobile-ip",
                AgentState.mobileIp.isNotBlank(),
                if (AgentState.mobileIp.isNotBlank()) AgentState.mobileIp
                else "tidak ada IP modem (rmnet) — bukan mode modem atau data mati"
            )
        )
        out.add(
            Check(
                "thermal",
                AgentState.cpuTempC != null && !AgentState.thermalHot,
                AgentState.cpuTempC?.let {
                    String.format(Locale.US, "CPU %.1f°C limit %d°C hot=%s", it, cfg.thermalLimitC, AgentState.thermalHot)
                } ?: "sensor thermal tidak terbaca"
            )
        )

        if (root) {
            val adb = AdbHealth.state()
            out.add(
                Check(
                    "adb",
                    adb.enabled && adb.adbdRunning && adb.adbInFunctions,
                    "enabled=${adb.enabled} adbd=${adb.adbdRunning} funcs=${adb.functions} persist=${adb.persist}"
                )
            )
            val tcpListening = if (cfg.adbTcpPort > 0) AdbHealth.tcpPortListening(cfg.adbTcpPort) else false
            out.add(
                Check(
                    "adb-tcp",
                    cfg.adbTcpPort == 0 || tcpListening,
                    "port=${cfg.adbTcpPort} listening=$tcpListening (scrcpy remote)"
                )
            )
            val node = BatteryLimiter.node()
            out.add(Check("battery-node", node != null, node?.path ?: "tidak ditemukan; limit baterai nonaktif"))
        } else {
            out.add(Check("adb", false, "butuh root"))
            out.add(Check("adb-tcp", false, "butuh root"))
            out.add(Check("battery-node", false, "butuh root"))
        }

        val pr = NetworkProbe.probeAny(cfg.hosts, cfg.probeTimeoutMs)
        out.add(Check("internet", pr.ok, "host=${pr.host} ${pr.detail} latency=${pr.latencyMs}ms"))

        out.add(Check("sms-permission", hasPerm(context, Manifest.permission.RECEIVE_SMS), "RECEIVE_SMS"))
        out.add(
            Check(
                "phone-permission",
                hasPerm(context, Manifest.permission.READ_PHONE_STATE) && hasPerm(context, Manifest.permission.CALL_PHONE),
                "READ_PHONE_STATE + CALL_PHONE"
            )
        )

        val smsReady = cfg.smsForwardEnabled && cfg.telegramBotToken.isNotBlank() && cfg.telegramChatId.isNotBlank()
        out.add(
            Check(
                "sms-forward",
                !cfg.smsForwardEnabled || smsReady,
                if (cfg.smsForwardEnabled) (if (smsReady) "configured" else "aktif tapi token/chat id kosong") else "nonaktif",
                optionalOff = !cfg.smsForwardEnabled
            )
        )

        out.add(Check("http-api", cfg.httpApiEnabled, "enabled=${cfg.httpApiEnabled} port=${cfg.httpApiPort}", optionalOff = !cfg.httpApiEnabled))

        if (cfg.lteGuardEnabled || cfg.dataSimIndex in 0..1) {
            if (root) {
                val modes = NetworkGuard.readPreferredModes()
                val target = NetworkGuard.targetMode(cfg.ltePreferredMode)
                val bad = if (cfg.lteGuardEnabled) modes.filterValues { it != null && it != target } else emptyMap()
                val sim = NetworkGuard.readDataSim()
                val modeText = modes.entries.joinToString(",") { "${it.key}=${it.value}" }.ifEmpty { "-" }
                out.add(
                    Check(
                        "net-guard",
                        bad.isEmpty() && (cfg.dataSimIndex !in 0..1 || sim == cfg.dataSimIndex),
                        "lteGuard=${cfg.lteGuardEnabled} targetMode=$target mode=$modeText dataSim=${sim?.toString() ?: "-"} target=${cfg.dataSimIndex}"
                    )
                )
            } else {
                out.add(Check("net-guard", false, "butuh root"))
            }
        } else {
            out.add(Check("net-guard", true, "nonaktif", optionalOff = true))
        }

        val apnSnap = try {
            ApnManager.snapshot(context, rootOverride = root)
        } catch (t: Throwable) {
            ApnManager.Snapshot(rootAvailable = root, error = t.message ?: t.javaClass.simpleName)
        }
        val apnDetail = "numeric=${apnSnap.numeric.ifBlank { "-" }} op=${apnSnap.operatorName.ifBlank { "-" }} " +
            "count=${apnSnap.apns.size} preferred=${apnSnap.preferred?.name ?: "-"} " +
            "source=${apnSnap.source.ifBlank { "-" }}" +
            (if (apnSnap.error.isNotBlank()) {
                val err = apnSnap.error
                val clean = if (err.contains("Cannot run program", ignoreCase = true) || err.contains("su", ignoreCase = true) && err.contains("error=2", ignoreCase = true)) "Perlu akses root" else err
                " error=$clean"
            } else "")
        out.add(Check("apn", apnSnap.apns.isNotEmpty(), apnDetail))
        if (!cfg.apnGuardEnabled) {
            out.add(Check("apn-guard", true, "nonaktif", optionalOff = true))
        } else {
            val target = ApnTarget.fromConfig(cfg)
            val plan = ApnGuard.decide(
                apnSnap.apns,
                apnSnap.preferredId,
                target,
                ApnManager.readBackupFile(context)?.apns ?: emptyList(),
                apnSnap.numeric
            )
            out.add(
                Check(
                    "apn-guard",
                    apnGuardPass(plan, apnSnap.apns.size, apnSnap.numeric),
                    "target='${target.name}/${target.apn}' preferred='${apnSnap.preferred?.name ?: "-"}' numeric='${apnSnap.numeric.ifBlank { "-" }}' -> ${plan.action}: ${plan.reason}"
                )
            )
        }

        val bandSnap = try {
            BandManager.snapshot(context, rootOverride = root)
        } catch (t: Throwable) {
            BandManager.BandSnapshot(rootAvailable = root, lockError = t.message ?: t.javaClass.simpleName)
        }
        out.add(
            bandCheck(
                networkType = bandSnap.networkType,
                servingBand = bandSnap.servingBand,
                earfcn = bandSnap.earfcn,
                signalLevel = AgentState.signalLevel,
                signalDbm = AgentState.signalDbm
            )
        )
        val writeConfigured = BandAt.isValidTemplate(cfg.bandAtLockCmd) && BandAt.isValidTemplate(cfg.bandAtResetCmd)
        val bandFacts = bandSnap.facts.copy(atWriteConfigured = writeConfigured)
        val backendKind = BandBackendSelector.preferred(bandFacts, cfg.bandLockBackend)
        val backendSummary = BandBackendSelector.summary(bandFacts, cfg.bandLockBackend)
        out.add(
            Check(
                "band-backend",
                !cfg.bandLockEnabled || backendKind != com.modemagent.sys.BandBackendKind.NONE,
                if (!cfg.bandLockEnabled) "nonaktif · $backendSummary" else backendSummary,
                optionalOff = !cfg.bandLockEnabled
            )
        )
        out.add(bandLockCheck(cfg, backendKind, bandSnap))

        if (root) {
            val scan = Takeover.scanOutcome()
            out.add(
                Check(
                    "conflicts",
                    scan.ok && scan.conflicts.isEmpty(),
                    when {
                        !scan.ok -> "gagal scan: ${scan.error}"
                        scan.conflicts.isEmpty() -> "bersih"
                        else -> "${scan.conflicts.size} konflik: ${scan.conflicts.joinToString("; ") { it.title }}"
                    }
                )
            )
        } else {
            out.add(Check("conflicts", false, "butuh root untuk scan"))
        }

        val jpBattery = DeviceProvisioner.isIgnoringBatteryOptimizations(context)
        out.add(Check("battery-opt", jpBattery, "whitelistBaterai=${if (jpBattery) "ya" else "tidak"}"))
        val rtStatus = DeviceProvisioner.runtimePermissionStatus(context)
        out.add(Check("perm-runtime", rtStatus.values.all { it }, DeviceReadiness.runtimeSummary(rtStatus)))
        val canWrite = DeviceProvisioner.canWriteSettings(context)
        val hasWriteSecure = DeviceProvisioner.hasWriteSecurePermission(context)
        val appops = DeviceProvisioner.writeSettingsAppOpAllowed(context)
        out.add(writeSettingsCheck(canWrite, hasWriteSecure, appops))
        out.add(Check("appops-write-settings", appops, "android:write_settings=${if (appops) "allow" else "ditolak"}"))
        val launcher = DeviceProvisioner.serviceLauncherInstalled()
        out.add(Check("service-launcher", launcher, "path=/data/adb/service.d/01-modem-agent.sh mode=${DeviceProvisioner.serviceLauncherMode().ifBlank { "-" }}"))
        val unknown = DeviceProvisioner.unknownSourcesAllowed(context)
        out.add(Check("unknown-sources", unknown, "pasangAplikasiTidakDikenal=${if (unknown) "diizinkan" else "ditolak"}"))
        val dsStatus = DeviceProvisioner.dataSaverStatus(context)
        out.add(Check("data-saver", !DeviceReadiness.dataSaverRestricted(dsStatus), "restrictBackgroundStatus=$dsStatus (${DeviceReadiness.dataSaverLabel(dsStatus)})"))

        out.add(Check("service", AgentService.running, "running=${AgentService.running} phase=${AgentState.phase}"))
        out.add(Check("version", true, "${Updater.currentVersionName()} (${Updater.currentVersionCode()})"))

        return out
    }

    fun hasPerm(context: Context, p: String): Boolean =
        context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun format(checks: List<Check>): String {
        val sb = StringBuilder()
        for (c in checks) {
            sb.append(if (c.pass) "PASS " else "FAIL ").append(c.name).append(" — ").append(c.detail).append('\n')
        }
        return sb.toString().trimEnd()
    }
}
