package com.modemagent.core

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.telephony.TelephonyManager
import com.modemagent.R
import com.modemagent.net.HttpApi
import com.modemagent.net.HttpRouter
import com.modemagent.sys.AdbHealth
import com.modemagent.sys.Airplane
import com.modemagent.sys.ApnManager
import com.modemagent.sys.BandBackendKind
import com.modemagent.sys.BandManager
import com.modemagent.sys.BatteryAlerts
import com.modemagent.sys.BatteryLimiter
import com.modemagent.sys.CallStateWatcher
import com.modemagent.sys.NetFallbackDetector
import com.modemagent.sys.NetworkGuard
import com.modemagent.sys.NetworkProbe
import com.modemagent.sys.PowerSaver
import com.modemagent.sys.RadioInfo
import com.modemagent.sys.Reboot
import com.modemagent.sys.Shell
import com.modemagent.sys.SignalWatcher
import com.modemagent.sys.StbRouting
import com.modemagent.sys.TetherStallTracker
import com.modemagent.sys.Tethering
import com.modemagent.sys.Thermal
import com.modemagent.ui.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The single brain of the modem. Owns:
 *  - connectivity probe loop
 *  - deterministic refresh sequence (airplane on/off -> wait data -> USB tethering -> verify)
 *  - battery limiter
 *  - call rejection and SMS forwarding hooks
 *  - HTTP status/control API
 *  - structured logging of every action
 */
class AgentService : Service() {

    companion object {
        const val ACTION_START = "com.modemagent.action.START"
        const val ACTION_STOP = "com.modemagent.action.STOP"
        const val ACTION_REFRESH = "com.modemagent.REFRESH"
        private const val NOTIFY_ID = 4711
        const val PREFS = "modemagent_service"
        private const val ROOT_RECHECK_MS = 30_000L
        private const val STB_ROUTE_INTERVAL_MS = 30_000L

        @Volatile var running = false
        @Volatile var lastHeartbeatElapsed = 0L

        fun start(context: Context, action: String = ACTION_START) {
            val i = Intent(context, AgentService::class.java).setAction(action)
            try {
                if (action == ACTION_STOP) {
                    context.startService(i)
                } else if (Build.VERSION.SDK_INT >= 26) {
                    context.startForegroundService(i)
                } else {
                    context.startService(i)
                }
            } catch (t: Throwable) {
                AgentLog.w("SVC", "start($action) gagal: ${t.message}")
            }
        }
    }

    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private var httpApi: HttpApi? = null
    private var callWatcher: CallStateWatcher? = null
    private var signalWatcher: SignalWatcher? = null
    private var started = false
    private var lastNotifyAt = 0L
    private var lastBatteryCheckAt = 0L
    private var apiPort = -1
    private var policySig = ""
    private var lastTetherEnsureAt = 0L
    private var stbRoutingInitialized = false
    private var stbRouteOffApplied = false
    private var lastStbRouteEnsureAt = 0L
    private var lastStbTetheringOn: Boolean? = null
    private var lastStbCfgEnabled: Boolean? = null
    private var lastAdbEnsureAt = 0L
    private var lastAdbStateAt = 0L
    private var lastAdbTcpEnsureAt = 0L
    private var lastAdbTcpPort = -1
    private var lastThermalCheckAt = 0L
    private var thermalWasHot = false
    private var lastGuardAt = 0L
    private var lastApnStateAt = 0L
    private var lastApnGuardAt = 0L
    private var lastBandStateAt = 0L
    private var lastBandGuardAt = 0L
    private var lastRootCheckAt = 0L
    private var lastQuotaAlert = 0
    private var lastQuotaMonth = ""
    private var tetherStallCfgMin = -1
    private var tetherStallTracker: TetherStallTracker? = null
    private val batteryAlerts = BatteryAlerts()
    private val netFallback = NetFallbackDetector()
    @Volatile private var rootAvailable = true
    private val airplaneTestBusy = AtomicBoolean(false)

    private val tickRunnable = Runnable {
        try {
            tick()
        } catch (t: Throwable) {
            AgentLog.e("SVC", "tick error: ${t.javaClass.simpleName}: ${t.message}")
            scheduleTick(5_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        AgentState.serviceRunning = true
        AgentState.startedAtEpochMs = System.currentTimeMillis()
        AgentLog.init(applicationContext)
        thread = HandlerThread("agent-loop")
        thread.start()
        handler = Handler(thread.looper)
        startForeground(NOTIFY_ID, buildNotification("starting"))
        AgentLog.i("SVC", "service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            AgentLog.i("SVC", "stop requested")
            stopSelf()
            return START_NOT_STICKY
        }
        ensureStarted()
        if (action == ACTION_REFRESH) {
            handler.post { runManualRefresh("manual") }
        }
        return START_STICKY
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        AgentState.serviceRunning = false
        AgentState.phase = "STOPPED"
        try {
            handler.removeCallbacksAndMessages(null)
        } catch (_: Throwable) {
        }
        try {
            httpApi?.stop()
        } catch (_: Throwable) {
        }
        try {
            callWatcher?.stop()
        } catch (_: Throwable) {
        }
        try {
            signalWatcher?.stop()
        } catch (_: Throwable) {
        }
        try {
            thread.quit()
        } catch (_: Throwable) {
        }
        AgentLog.i("SVC", "service destroyed")
        super.onDestroy()
    }

    // ---------------------------------------------------------------- lifecycle

    private fun ensureStarted() {
        if (started) return
        started = true
        handler.post { bootstrapAndLoop() }
    }

    private fun bootstrapAndLoop() {
        val cfg = ConfigStore.get()
        ensurePolicy(cfg)
        rootAvailable = Shell.isRoot()
        lastRootCheckAt = SystemClock.elapsedRealtime()
        AgentState.rootAvailable = rootAvailable
        AgentLog.i("SVC", "root=${if (rootAvailable) "yes" else "NO (mode terbatas: monitor + UI/HTTP saja, tanpa aksi root)"}")
        Watchdog.schedule(this)

        // If started during boot, wait for the configured boot delay once.
        val elapsed = SystemClock.elapsedRealtime()
        val waitMs = (cfg.bootDelayMs - elapsed).coerceAtLeast(0L)
        if (waitMs > 0L) {
            AgentLog.i("SVC", "menunggu boot delay ${waitMs}ms")
            sleep(waitMs)
        }
        if (cfg.powerSaverOnBoot && rootAvailable) {
            val marker = PowerSaver.bootMarker(this)
            val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getString("power_saver_boot", "") != marker) {
                prefs.edit().putString("power_saver_boot", marker).apply()
                PowerSaver.applyOnce(this)
            }
        }
        DataUsage.init(this)
        updateApnState(cfg, SystemClock.elapsedRealtime(), true)
        if (rootAvailable) {
            runNetworkGuard(cfg, SystemClock.elapsedRealtime(), true)
            runApnGuard(cfg, SystemClock.elapsedRealtime(), true)
            runBandGuard(cfg, SystemClock.elapsedRealtime(), true)
        }
        updateBandState(cfg, true)
        ensureHttpApi(cfg)
        ensureCallWatcher(cfg)
        if (signalWatcher == null) {
            signalWatcher = SignalWatcher(this).also { it.start() }
        }
        AgentLog.i("SVC", "agent loop started (enabled=${cfg.enabled}, hosts=${cfg.hosts}, interval=${cfg.probeIntervalMs}ms)")
        scheduleTick(0L)
    }

    private fun scheduleTick(delayMs: Long) {
        handler.removeCallbacks(tickRunnable)
        handler.postDelayed(tickRunnable, delayMs.coerceAtLeast(0L))
    }

    private fun sleep(ms: Long) {
        if (ms <= 0L) return
        try {
            Thread.sleep(ms)
        } catch (_: InterruptedException) {
        }
    }

    /**
     * Re-checks root periodically so a Magisk grant given after startup is picked up
     * without restarting the service (startup check can run before the user taps Allow).
     */
    private fun refreshRoot(now: Long) {
        if (lastRootCheckAt != 0L && now - lastRootCheckAt < ROOT_RECHECK_MS) return
        lastRootCheckAt = now
        val root = Shell.isRoot()
        if (root == rootAvailable) return
        rootAvailable = root
        AgentState.rootAvailable = root
        AgentLog.i(
            "SVC",
            if (root) "root=yes (izin root terdeteksi)"
            else "root=NO (izin root dicabut; mode terbatas)"
        )
    }

    // --------------------------------------------------------------------- tick

    private fun tick() {
        val cfg = ConfigStore.get()
        val now = SystemClock.elapsedRealtime()
        val epoch = System.currentTimeMillis()
        AgentState.heartbeatAt = epoch
        lastHeartbeatElapsed = now
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("heartbeat_epoch", epoch).apply()

        ensurePolicy(cfg)
        refreshRoot(now)
        ensureHttpApi(cfg)
        ensureCallWatcher(cfg)

        updateBattery(cfg, now)
        updateThermal(cfg, now)
        updateDataUsage(cfg, epoch)
        AgentState.airplaneOn = Airplane.isOn(this)
        AgentState.tetheringOn = Tethering.isOn()
        updateRadioInfo()
        if (netFallback.observe(AgentState.networkType)) {
            AgentLog.w("RADIO", "jaringan turun dari LTE ke ${AgentState.networkType} (${AgentState.operatorName})")
            if (cfg.signalAlertEnabled) {
                val op = if (AgentState.operatorName.isNotBlank()) " (${AgentState.operatorName})" else ""
                Notifier.event("net_fallback", "📶 Jaringan turun dari LTE ke ${AgentState.networkType}$op", 300_000L)
            }
        }
        if (rootAvailable) runNetworkGuard(cfg, now, false)
        updateApnState(cfg, now, false)
        if (rootAvailable) runApnGuard(cfg, now, false)
        updateBandState(cfg, false)
        if (rootAvailable) runBandGuard(cfg, now, false)
        syncStbRouting(cfg, now)

        if (!cfg.enabled) {
            AgentState.phase = "PAUSED"
            updateNotification()
            scheduleTick(5_000L)
            return
        }

        // ADB health + ADB over TCP (root-only maintenance).
        if (rootAvailable) {
            if (now - lastAdbStateAt >= 30_000L || AgentState.adbEnabled == null) {
                lastAdbStateAt = now
                val adb = AdbHealth.state()
                AgentState.adbEnabled = adb.enabled
                AgentState.adbdRunning = adb.adbdRunning
                AgentState.usbFunctions = adb.functions
                if (cfg.adbWatchdog && (!adb.enabled || !adb.adbdRunning || !adb.adbInFunctions) && now - lastAdbEnsureAt >= 60_000L) {
                    lastAdbEnsureAt = now
                    AgentLog.w("ADB", "adb tidak sehat (enabled=${adb.enabled} adbd=${adb.adbdRunning} funcs=${adb.functions}) -> restore")
                    AdbHealth.ensure()
                    val adb2 = AdbHealth.state()
                    AgentState.adbEnabled = adb2.enabled
                    AgentState.adbdRunning = adb2.adbdRunning
                    AgentState.usbFunctions = adb2.functions
                }
            }

            // ADB over TCP for scrcpy remote (LAN -> STB port-forward -> phone:adbTcpPort).
            if (cfg.adbTcpPort != lastAdbTcpPort) {
                lastAdbTcpPort = cfg.adbTcpPort
                lastAdbTcpEnsureAt = 0L
            }
            if (cfg.adbTcpPort > 0) {
                AgentState.adbTcpPort = cfg.adbTcpPort
                if (now - lastAdbTcpEnsureAt >= 60_000L || AgentState.adbTcpListening == null) {
                    lastAdbTcpEnsureAt = now
                    val listening = AdbHealth.tcpPortListening(cfg.adbTcpPort)
                    AgentState.adbTcpListening = listening
                    if (!listening) {
                        AgentLog.w("ADB", "adb tcp port ${cfg.adbTcpPort} belum listen -> enable")
                        AgentState.adbTcpListening = AdbHealth.ensureTcpAdb(cfg.adbTcpPort)
                    }
                }
            } else {
                AgentState.adbTcpPort = 0
                if (now - lastAdbTcpEnsureAt >= 60_000L || AgentState.adbTcpListening != false) {
                    lastAdbTcpEnsureAt = now
                    val disabled = AdbHealth.disableTcp()
                    AgentState.adbTcpListening = false
                    if (!disabled) AgentLog.w("ADB", "ADB TCP masih listen setelah disable")
                }
            }
        } else {
            AgentState.adbTcpPort = cfg.adbTcpPort
            AgentState.adbTcpListening = null
        }

        val quiet = QuietHours.isQuiet(QuietHours.currentHour(), cfg.quietHoursEnabled, cfg.quietStartHour, cfg.quietEndHour)
        val thermalPause = cfg.thermalPause && AgentState.thermalHot
        val holdActions = quiet || thermalPause
        AgentState.phase = when {
            !rootAvailable -> "MONITOR-NOROOT"
            quiet -> "QUIET"
            thermalPause -> "THERMAL"
            else -> "MONITOR"
        }
        val pr = NetworkProbe.probeAny(cfg.hosts, cfg.probeTimeoutMs)
        AgentState.lastProbeAt = System.currentTimeMillis()
        AgentState.lastProbeLatencyMs = pr.latencyMs
        AgentState.lastProbeHost = pr.host
        AgentState.lastProbeDetail = pr.detail
        val prev = AgentState.internetOk
        AgentState.internetOk = pr.ok
        if (prev != pr.ok) {
            if (pr.ok) AgentLog.i("NET", "internet UP (host=${pr.host}, ${pr.latencyMs}ms)")
            else AgentLog.w("NET", "internet DOWN (${pr.detail})")
        }

        val policy = AgentState.policy
        val wasInOutage = policy.inOutage
        // During quiet hours / thermal pause the state machine is held (probe/stats/logs keep running).
        val rawAction = if (holdActions) Action.NONE else policy.onProbe(pr.ok, now)
        // Without root the agent is monitor-only: probe, UI, HTTP, logs stay live; no toggle/reboot.
        val action = if (rootAvailable && !holdActions) rawAction else Action.NONE
        AgentState.consecutiveFailures = policy.consecutiveFailures

        // Monitoring stats + Telegram events (outage start / recovery).
        Stats.recordProbe(pr.ok, pr.latencyMs)
        if (!holdActions) {
            if (rawAction == Action.REFRESH) {
                // onProbe returns REFRESH only on the transition into a new outage.
                Stats.recordOutageStart(System.currentTimeMillis())
                Notifier.event(
                    "outage",
                    "⚠️ Internet DOWN (${policy.consecutiveFailures}/${cfg.failuresBeforeRefresh}) — mulai auto refresh…"
                )
            }
            if (pr.ok && wasInOutage) {
                Stats.recordRecovery(System.currentTimeMillis())
                Notifier.event("recovered", "✅ Internet pulih setelah ${Notifier.formatDuration(Stats.lastRecoveryMs)}")
            }
        }

        if (action == Action.NONE) {
            if (!pr.ok) AgentLog.w("NET", "probe gagal ${policy.consecutiveFailures}/${policy.failuresBeforeRefresh}: ${pr.detail}")
            // Tethering watchdog (equivalent of AUT's USB_STATE receiver): the phone may have
            // internet over mobile data while USB tethering to the STB dropped. Bring it back.
            if (rootAvailable && cfg.autoTether && pr.ok && AgentState.tetheringOn != true && now - lastTetherEnsureAt >= 60_000L) {
                lastTetherEnsureAt = now
                AgentLog.w("TETHER", "tethering off padahal internet OK -> ensure")
                val tetherOk = Tethering.ensure(this, cfg.tetherWaitMs)
                AgentState.tetheringOn = tetherOk
                if (tetherOk) reapplyStbRouting(cfg)
            }
            // Stalled tethering traffic recovery (opt-in): rndis0 counters frozen for tetherStallMin.
            if (rootAvailable && cfg.autoTether && cfg.tetherStallRecover && pr.ok && AgentState.tetheringOn == true) {
                val min = cfg.tetherStallMin.coerceIn(1, 120)
                if (tetherStallCfgMin != min) {
                    tetherStallCfgMin = min
                    tetherStallTracker = TetherStallTracker(min * 60_000L)
                }
                val tracker = tetherStallTracker ?: TetherStallTracker(min * 60_000L).also {
                    tetherStallTracker = it
                    tetherStallCfgMin = min
                }
                if (tracker.onSample(AgentState.tetherRxBytes, AgentState.tetherTxBytes, now)) {
                    AgentLog.w("TETHER", "trafik rndis0 tidak bergerak ${min} mnt -> restart tethering")
                    Notifier.event("tether_stall", "🔌 Trafik tether macet ${min} mnt — restart USB tethering", 300_000L)
                    AgentState.tetheringOn = Tethering.restart(this, cfg.tetherWaitMs)
                    if (AgentState.tetheringOn == true) reapplyStbRouting(cfg)
                }
            } else {
                tetherStallTracker?.reset()
            }
            updateNotification()
            scheduleTick(cfg.probeIntervalMs)
            return
        }

        AgentLog.w("NET", "outage terdeteksi: ${policy.consecutiveFailures} kegagalan beruntun -> ${action.name}")
        if (action == Action.REFRESH) {
            runRefreshCycle(cfg, "auto")
        } else {
            Reboot.reboot("policy action")
            AgentState.phase = "REBOOTING"
            updateNotification()
            scheduleTick(60_000L)
        }
    }

    // ------------------------------------------------------------------ refresh

    private fun runManualRefresh(trigger: String) {
        val cfg = ConfigStore.get()
        if (!cfg.enabled) {
            AgentLog.i("REFRESH", "manual refresh diabaikan: agent disabled")
            return
        }
        if (!rootAvailable) {
            AgentLog.w("REFRESH", "manual refresh diabaikan: root tidak tersedia (mode monitor-only)")
            return
        }
        handler.removeCallbacks(tickRunnable)
        val policy = ensurePolicy(cfg)
        policy.onManualRefresh()
        runRefreshCycle(cfg, trigger)
    }

    /** POST /reboot (HTTP API). Returns true when queued. */
    private fun requestReboot(trigger: String): Boolean {
        if (!rootAvailable) {
            AgentLog.w("API", "reboot ditolak: root tidak tersedia")
            return false
        }
        AgentLog.i("API", "reboot diminta via $trigger")
        handler.post {
            Reboot.reboot("api request")
            AgentState.phase = "REBOOTING"
            updateNotification()
        }
        return true
    }

    /** POST /airplane-test — airplane ON -> hold -> OFF (diagnostic). False when busy or no root. */
    private fun requestAirplaneTest(): Boolean {
        if (!rootAvailable) {
            AgentLog.w("API", "airplane-test ditolak: root tidak tersedia")
            return false
        }
        if (!airplaneTestBusy.compareAndSet(false, true)) {
            AgentLog.w("API", "airplane-test ditolak: sedang berjalan")
            return false
        }
        handler.post {
            try {
                val cfg = ConfigStore.get()
                AgentLog.i("API", "airplane-test mulai (mode=${cfg.airplaneMode})")
                val on = Airplane.set(true, cfg.airplaneMode)
                sleep(cfg.airplaneHoldMs)
                val off = Airplane.set(false, cfg.airplaneMode)
                AgentState.airplaneOn = false
                AgentLog.i("API", "airplane-test selesai on=$on off=$off")
            } finally {
                airplaneTestBusy.set(false)
            }
        }
        return true
    }

    private fun runRefreshCycle(cfg: Config, trigger: String) {
        var next = Action.REFRESH
        var first = true
        var guard = 0
        while (next == Action.REFRESH && guard <= cfg.refreshAttempts) {
            if (!first) sleep(cfg.postRefreshBackoffMs)
            first = false
            val verified = performRefresh(cfg, trigger)
            Stats.recordRefresh(verified)
            if (!verified) {
                Notifier.event("refresh_fail", "❌ Refresh gagal (trigger=$trigger)", 60_000L)
            }
            next = AgentState.policy.onRefreshResult(verified, SystemClock.elapsedRealtime())
            AgentState.consecutiveFailures = AgentState.policy.consecutiveFailures
            guard++
            if (next == Action.REFRESH) {
                AgentLog.w("REFRESH", "verifikasi gagal, akan retry (${AgentState.policy.refreshAttemptsInOutage}/${cfg.refreshAttempts})")
            }
        }
        if (next == Action.REBOOT) {
            AgentLog.e("REFRESH", "semua percobaan refresh gagal -> reboot")
            Reboot.reboot("refresh exhausted")
            AgentState.phase = "REBOOTING"
        } else {
            AgentState.phase = "MONITOR"
            lastApnGuardAt = 0L
            lastBandGuardAt = 0L
            updateApnState(cfg, SystemClock.elapsedRealtime(), true)
        }
        updateNotification()
        scheduleTick(cfg.probeIntervalMs)
    }

    private fun performRefresh(cfg: Config, trigger: String): Boolean {
        if (!rootAvailable) {
            AgentLog.w("REFRESH", "skip: root tidak tersedia")
            return false
        }
        AgentState.phase = "REFRESHING"
        AgentState.lastRefreshTrigger = trigger
        AgentLog.i("REFRESH", "mulai (trigger=$trigger, mode=${cfg.airplaneMode})")
        updateNotification()
        val t0 = System.currentTimeMillis()

        // 1) airplane ON
        val airplaneOnOk = Airplane.set(true, cfg.airplaneMode)
        sleep(cfg.airplaneHoldMs)

        // 2) airplane OFF
        val airplaneOffOk = Airplane.set(false, cfg.airplaneMode)
        AgentState.airplaneOn = false

        // 3) wait for mobile data interface
        val dataOk = waitForData(cfg.dataWaitMs)

        // 4) re-enable USB tethering and verify rndis came up
        val tetherOk = Tethering.ensure(this, cfg.tetherWaitMs)
        AgentState.tetheringOn = tetherOk
        if (tetherOk) reapplyStbRouting(cfg)

        // 5) verify internet
        val pr = waitForInternet(cfg)
        val ok = pr.ok

        AgentState.lastRefreshAt = System.currentTimeMillis()
        AgentState.lastRefreshOk = ok
        AgentState.refreshCount += 1
        AgentState.lastProbeAt = System.currentTimeMillis()
        AgentState.lastProbeLatencyMs = pr.latencyMs
        AgentState.lastProbeHost = pr.host
        AgentState.lastProbeDetail = pr.detail
        AgentState.internetOk = ok
        AgentState.lastError = if (ok) "" else "refresh gagal: airplaneOn=$airplaneOnOk off=$airplaneOffOk data=$dataOk tether=$tetherOk probe=${pr.detail}"
        AgentLog.i(
            "REFRESH",
            "selesai ok=$ok dalam ${System.currentTimeMillis() - t0}ms (airplaneOn=$airplaneOnOk off=$airplaneOffOk data=$dataOk tether=$tetherOk detail=${pr.detail})"
        )
        updateNotification()
        return ok
    }

    private fun waitForData(waitMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + waitMs
        while (System.currentTimeMillis() < deadline) {
            if (NetworkProbe.ifaceUp("rmnet")) return true
            sleep(500L)
        }
        val mobile = Shell.run("settings get global mobile_data", 3_000L).out.trim()
        return mobile == "1"
    }

    private fun waitForInternet(cfg: Config): NetworkProbe.ProbeResult {
        val deadline = System.currentTimeMillis() + 20_000L
        var last = NetworkProbe.probeAny(cfg.hosts, cfg.probeTimeoutMs)
        while (!last.ok && System.currentTimeMillis() < deadline) {
            sleep(1_500L)
            last = NetworkProbe.probeAny(cfg.hosts, cfg.probeTimeoutMs)
        }
        return last
    }

    // ------------------------------------------------------------------- radio

    @SuppressLint("MissingPermission")
    private fun updateRadioInfo() {
        val phonePerm = checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        try {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (phonePerm) {
                AgentState.operatorName = try {
                    tm.networkOperatorName.ifBlank { tm.networkOperator }
                } catch (_: Throwable) {
                    ""
                }
                AgentState.networkType = RadioInfo.netTypeName(
                    try {
                        tm.dataNetworkType
                    } catch (_: Throwable) {
                        0
                    }
                )
            } else {
                AgentState.networkType = "?"
            }
        } catch (_: Throwable) {
        }
        signalWatcher?.refresh()
        signalWatcher?.let {
            AgentState.signalLevel = it.level
            AgentState.signalDbm = it.dbm
            AgentState.signalRsrp = it.rsrp
            AgentState.signalRsrq = it.rsrq
            AgentState.lteBand = it.band
            AgentState.lteEarfcn = it.earfcn
        }
        val ip = RadioInfo.mobileIp(rootAvailable)
        if (ip.isNotEmpty()) {
            val prev = IpTracker.observe(ip, System.currentTimeMillis())
            AgentState.mobileIp = ip
            AgentState.ipChangedAt = IpTracker.lastChangeAt()
            if (prev != null) {
                AgentLog.i("IP", "IP modem berubah: $prev -> $ip")
                Notifier.event("ip_change", "🌐 IP modem berubah: $prev → $ip")
            }
        }
        val (rx, tx) = RadioInfo.tetherTraffic()
        AgentState.tetherRxBytes = rx
        AgentState.tetherTxBytes = tx
    }

    // ------------------------------------------------------------------ battery

    private fun updateBattery(cfg: Config, now: Long) {
        val level = readBatteryLevel()
        if (level >= 0) AgentState.batteryPct = level
        val temp = readBatteryTempTenths()
        if (temp != Int.MIN_VALUE) AgentState.batteryTempTenthsC = temp
        val plugged = readBatteryPlugged()
        AgentState.batteryPlugged = plugged
        if (level >= 0) {
            for (ev in batteryAlerts.onSample(level, plugged, cfg.batteryAlertLowPct, cfg.batteryAlertEnabled)) {
                when (ev) {
                    BatteryAlerts.Event.LOW -> {
                        AgentLog.w("BATT", "baterai rendah: $level% (charger tidak tersambung)")
                        Notifier.event("battery_low", "🪫 Baterai rendah: $level% (charger tidak tersambung)", 1_800_000L)
                    }
                    BatteryAlerts.Event.CHARGER_UNPLUGGED -> {
                        AgentLog.w("BATT", "charger dicabut: baterai $level%")
                        Notifier.event("charger_unplugged", "🔌 Charger dicabut — baterai $level%", 60_000L)
                    }
                }
            }
        }
        if (now - lastBatteryCheckAt < cfg.batteryCheckIntervalMs) return
        lastBatteryCheckAt = now
        if (!cfg.batteryLimitEnabled || !rootAvailable) return
        val paused = AgentState.chargingPaused ?: false
        val result = BatteryLimiter.apply(level, cfg.batteryHighPct, cfg.batteryLowPct, paused)
        if (result != null) AgentState.chargingPaused = result
    }

    /** CPU/SoC thermal monitor (sampled every 30 s); hot state can pause auto refresh/reboot. */
    private fun updateThermal(cfg: Config, now: Long) {
        if (lastThermalCheckAt != 0L && now - lastThermalCheckAt < 30_000L) return
        lastThermalCheckAt = now
        val temp = Thermal.readCpuTempC()
        AgentState.cpuTempC = temp
        val hot = temp != null && if (thermalWasHot) temp >= cfg.thermalLimitC - 3 else temp >= cfg.thermalLimitC
        AgentState.thermalHot = hot
        if (hot && !thermalWasHot) {
            val suffix = if (cfg.thermalPause) " -> aksi auto dijeda" else ""
            AgentLog.w("THERMAL", String.format(Locale.US, "suhu CPU %.1f°C >= limit %d°C%s", temp, cfg.thermalLimitC, suffix))
            if (cfg.thermalAlertEnabled) {
                val pauseNote = if (cfg.thermalPause) " — auto-refresh dijeda" else ""
                Notifier.event(
                    "thermal_hot",
                    String.format(Locale.US, "🌡️ Suhu CPU %.1f°C (limit %d°C)%s", temp, cfg.thermalLimitC, pauseNote),
                    300_000L
                )
            }
        } else if (!hot && thermalWasHot) {
            AgentLog.i("THERMAL", String.format(Locale.US, "suhu CPU normal kembali (%s°C)", temp?.let { String.format(Locale.US, "%.1f", it) } ?: "-"))
            Notifier.event("thermal_ok", String.format(Locale.US, "🌡️ Suhu CPU normal kembali (%s°C)", temp?.let { String.format(Locale.US, "%.1f", it) } ?: "-"), 60_000L)
        } else if (hot && thermalWasHot && temp != null && cfg.thermalAlertEnabled) {
            Notifier.event(
                "thermal_hot",
                String.format(Locale.US, "🌡️ Suhu CPU masih tinggi: %.1f°C (limit %d°C)", temp, cfg.thermalLimitC),
                1_800_000L
            )
        }
        thermalWasHot = hot
    }

    /** Monthly mobile data usage + quota alert thresholds. */
    private fun updateDataUsage(cfg: Config, epoch: Long) {
        val du = DataUsage.observe(epoch)
        AgentState.dataUsageBytes = du.usedBytes
        AgentState.dataQuotaMb = cfg.dataQuotaMb
        if (du.monthKey != lastQuotaMonth) {
            lastQuotaMonth = du.monthKey
            lastQuotaAlert = 0
        }
        if (cfg.dataQuotaMb <= 0) return
        if (!cfg.dataAlertEnabled) {
            lastQuotaAlert = 0
            return
        }
        val th = DataUsage.quotaThreshold(du.usedBytes, cfg.dataQuotaMb, cfg.dataAlertPct)
        if (th == 100 && lastQuotaAlert < 100) {
            lastQuotaAlert = 100
            AgentLog.w("DATA", "kuota data habis: ${RadioInfo.formatBytes(du.usedBytes)} / ${cfg.dataQuotaMb} MB")
            Notifier.event("quota_full", "📊 Kuota data bulan ini habis: ${RadioInfo.formatBytes(du.usedBytes)} / ${cfg.dataQuotaMb} MB", 3_600_000L)
        } else if (th == cfg.dataAlertPct && th > 0 && lastQuotaAlert < cfg.dataAlertPct) {
            lastQuotaAlert = cfg.dataAlertPct
            AgentLog.w("DATA", "kuota data ${cfg.dataAlertPct}% terpakai: ${RadioInfo.formatBytes(du.usedBytes)} / ${cfg.dataQuotaMb} MB")
            Notifier.event("quota_alert", "📊 Kuota data terpakai ${cfg.dataAlertPct}%: ${RadioInfo.formatBytes(du.usedBytes)} / ${cfg.dataQuotaMb} MB", 3_600_000L)
        }
    }

    /** LTE-preferred guard + data SIM selection (root, checked every 5 minutes). */
    private fun runNetworkGuard(cfg: Config, now: Long, force: Boolean) {
        if (!cfg.lteGuardEnabled && cfg.dataSimIndex !in 0..1) return
        if (!force && now - lastGuardAt < 300_000L) return
        lastGuardAt = now
        val changes = try {
            NetworkGuard.enforce(cfg.lteGuardEnabled, cfg.ltePreferredMode, cfg.dataSimIndex)
        } catch (t: Throwable) {
            AgentLog.w("NETGUARD", "gagal: ${t.message}")
            return
        }
        if (changes.isNotEmpty()) {
            Notifier.event("net_guard", "📡 Network guard: " + changes.joinToString("; "), 300_000L)
        }
    }

    /** Refreshes the APN summary in [AgentState] (throttled ~60 s unless forced). */
    private fun updateApnState(cfg: Config, now: Long, force: Boolean) {
        if (!force && lastApnStateAt != 0L && now - lastApnStateAt < 60_000L) return
        lastApnStateAt = now
        val snap = try {
            ApnManager.snapshot(this, rootOverride = rootAvailable)
        } catch (t: Throwable) {
            ApnManager.Snapshot(rootAvailable = rootAvailable, error = t.message ?: t.javaClass.simpleName)
        }
        ApnManager.publishState(snap)
        AgentState.apnGuardState = when {
            !cfg.apnGuardEnabled -> "off"
            snap.error.isNotBlank() && snap.apns.isEmpty() -> "error"
            else -> {
                val plan = ApnGuard.decide(
                    snap.apns,
                    snap.preferredId,
                    ApnTarget.fromConfig(cfg),
                    emptyList(),
                    snap.numeric
                )
                when {
                    plan.action == GuardAction.NONE && plan.reason.contains("sudah sesuai") -> "ok"
                    plan.action == GuardAction.NONE -> "waiting"
                    else -> "missing"
                }
            }
        }
    }

    /** Auto-guard: restores the configured target APN when missing/mismatched. */
    private fun runApnGuard(cfg: Config, now: Long, force: Boolean) {
        if (!cfg.apnGuardEnabled || !rootAvailable) return
        if (!force && lastApnGuardAt != 0L && now - lastApnGuardAt < 300_000L) return
        lastApnGuardAt = now
        val outcome = try {
            ApnManager.guard(this, cfg)
        } catch (t: Throwable) {
            AgentLog.w("APN", "guard error: ${t.javaClass.simpleName}: ${t.message}")
            AgentState.apnGuardState = "error"
            return
        }
        when {
            outcome.ok && outcome.changed -> {
                AgentLog.w("APN", "guard memulihkan '${outcome.apnName}' (${outcome.action}: ${outcome.message})")
                AgentState.apnGuardState = "ok"
                Notifier.event(
                    "apn_restored",
                    "📡 APN dipulihkan otomatis: ${outcome.apnName} (${outcome.message})",
                    300_000L
                )
                updateApnState(cfg, SystemClock.elapsedRealtime(), true)
                if (cfg.enabled) {
                    handler.post { runManualRefresh("apn-guard") }
                }
            }
            !outcome.ok -> {
                AgentLog.e("APN", "guard gagal: ${outcome.message}")
                AgentState.apnGuardState = "error"
                Notifier.event("apn_guard_failed", "⚠️ APN guard gagal: ${outcome.message}", 300_000L)
            }
            else -> {
                if (outcome.message.contains("sudah sesuai")) AgentState.apnGuardState = "ok"
            }
        }
    }

    private fun readBatteryPlugged(): Boolean? {
        return try {
            val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
            i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        } catch (_: Throwable) {
            null
        }
    }

    private fun readBatteryLevel(): Int {
        return try {
            val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) level * 100 / scale else -1
        } catch (_: Throwable) {
            -1
        }
    }

    private fun readBatteryTempTenths(): Int {
        return try {
            val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        } catch (_: Throwable) {
            Int.MIN_VALUE
        }
    }

    // ------------------------------------------------------------- sub-systems

    private fun ensurePolicy(cfg: Config): RefreshPolicy {
        val sig = "${cfg.failuresBeforeRefresh}|${cfg.refreshAttempts}|${cfg.escalateReboot}|${cfg.rebootCooldownMs}"
        if (sig != policySig) {
            policySig = sig
            AgentState.policy = RefreshPolicy(cfg.failuresBeforeRefresh, cfg.refreshAttempts, cfg.escalateReboot, cfg.rebootCooldownMs)
        }
        return AgentState.policy
    }

    /** Publishes band/backend/lock state to [AgentState] (throttled ~60 s unless forced). */
    private fun updateBandState(cfg: Config, force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && lastBandStateAt != 0L && now - lastBandStateAt < 60_000L) return
        lastBandStateAt = now
        val snap = try {
            BandManager.snapshot(this, rootOverride = rootAvailable, cfg = cfg)
        } catch (_: Throwable) {
            return
        }
        BandManager.publishState(snap)
    }

    /** Band auto-guard: re-applies lock when serving band leaves the configured set; fail-safe revert. */
    private fun runBandGuard(cfg: Config, now: Long, force: Boolean) {
        val bands = BandLock.parseCsv(cfg.bandLockBands)
        if (BandGuard.shouldFailSafeRevert(
                cfg.bandLockEnabled,
                bands,
                AgentState.bandLockAppliedAt,
                System.currentTimeMillis(),
                cfg.bandLockFailSafeMs,
                AgentState.internetOk
            )
        ) {
            AgentLog.w("BAND", "fail-safe: internet mati ${cfg.bandLockFailSafeMs}ms setelah lock -> revert ke semua band")
            val res = BandManager.resetBands(this, cfg, reconnect = false)
            val outcome = BandGuard.failSafeOutcome(res.ok, res.error)
            if (outcome.disableConfig) {
                ConfigStore.update(cfg.copy(bandLockEnabled = false, bandLockBands = "").sanitized())
                AgentState.bandLockAppliedAt = 0L
            } else {
                // Jaga agar fail-safe dicoba lagi setelah interval, bukan menimpa error dengan status palsu.
                AgentState.bandLockAppliedAt = System.currentTimeMillis()
            }
            AgentState.bandLockState = outcome.state
            AgentState.bandLockError = outcome.error
            AgentLog.w("BAND", "fail-safe reset ok=${res.ok} err=${res.error.ifBlank { "-" }}")
            Notifier.event(outcome.notifyKey, outcome.notifyText, 300_000L)
            lastBandGuardAt = now
            return
        }
        if (!cfg.bandLockEnabled || bands.isEmpty()) {
            AgentState.bandLockState = if (cfg.bandLockEnabled) "error" else "off"
            if (cfg.bandLockEnabled) AgentState.bandLockError = "bandLockBands kosong"
            return
        }
        if (!rootAvailable) {
            AgentState.bandLockState = "unsupported"
            AgentState.bandLockError = "Butuh root"
            return
        }
        if (!force && lastBandGuardAt != 0L && now - lastBandGuardAt < 300_000L) return
        lastBandGuardAt = now
        val facts = BandManager.detectFacts(rootOverride = true)
        val backend = BandManager.backendFor(facts, cfg)
        if (backend != BandBackendKind.AT_WRITE) {
            AgentState.bandLockState = if (backend == BandBackendKind.ENGINEER) "manual" else "unsupported"
            AgentState.bandLockError = when (backend) {
                BandBackendKind.ENGINEER -> "EngineerMode manual (auto re-apply tidak tersedia)"
                else -> "Backend band lock tidak tersedia di ROM ini"
            }
            return
        }
        val action = BandGuard.decideGuard(cfg.bandLockEnabled, bands, AgentState.lteBand)
        if (action == BandGuardAction.APPLY) {
            val res = BandManager.applyBands(this, bands, cfg, reconnect = false)
            if (res.ok) {
                AgentState.bandLockState = "applied"
                AgentState.bandLockError = ""
                AgentLog.w("BAND", "guard re-apply ${BandLock.label(bands)} (serving=${AgentState.lteBand})")
                Notifier.event("band_guard_restored", "📶 Band lock diterapkan ulang: ${BandLock.label(bands)}", 300_000L)
            } else {
                AgentState.bandLockState = "error"
                AgentState.bandLockError = res.error
                AgentLog.e("BAND", "guard apply gagal: ${res.error}")
                Notifier.event("band_error", "⚠️ Band guard gagal: ${res.error}", 300_000L)
            }
        } else if (cfg.bandLockReapply && AgentState.lteBand.isNotBlank()) {
            AgentState.bandLockState = "applied"
        }
    }

    // ------------------------------------------------------------ STB app routing

    /**
     * Menjaga rule routing per-app lewat STB (table 100 + uidrange).
     *  - cfg off: cleanup sekali (dan sekali saat boot/start) — tidak memanggil shell tiap tick.
     *  - cfg on + tethering mati: cleanup lalu status "menunggu" (error dikosongkan).
     *  - cfg on + tethering hidup: ensure tiap [STB_ROUTE_INTERVAL_MS], plus segera saat
     *    status tethering berubah (nyala/mati).
     * Kegagalan root/cleanup tidak membiarkan rule yatim; state error diteruskan ke UI.
     */
    private fun syncStbRouting(cfg: Config, now: Long) {
        val tetherOn = AgentState.tetheringOn == true
        val tetherChanged = lastStbTetheringOn != null && lastStbTetheringOn != tetherOn
        lastStbTetheringOn = tetherOn
        val prevCfgEnabled = lastStbCfgEnabled
        val cfgChanged = prevCfgEnabled != null && prevCfgEnabled != cfg.stbRoutingEnabled
        lastStbCfgEnabled = cfg.stbRoutingEnabled
        val force = !stbRoutingInitialized || tetherChanged || cfgChanged
        stbRoutingInitialized = true

        if (!cfg.stbRoutingEnabled) {
            if (!force && stbRouteOffApplied) return
            if (!rootAvailable) {
                // Hanya laporkan butuh root bila config sebelumnya aktif dan cleanup belum
                // selesai; fitur yang memang off tidak boleh menampilkan error.
                val pendingCleanup = prevCfgEnabled == true && !stbRouteOffApplied
                setStbRouteState(false, "", "", if (pendingCleanup) "Butuh root" else "")
                return
            }
            if (!force && lastStbRouteEnsureAt != 0L && now - lastStbRouteEnsureAt < STB_ROUTE_INTERVAL_MS) return
            lastStbRouteEnsureAt = now
            try {
                val res = StbRouting.cleanup()
                applyStbRouteResult(res)
                if (res.ok) {
                    stbRouteOffApplied = true
                    lastStbRouteEnsureAt = 0L
                }
            } catch (t: Throwable) {
                AgentLog.w("STBROUTE", "cleanup error: ${t.javaClass.simpleName}: ${t.message}")
                setStbRouteState(false, "", "", "Error: ${t.message ?: t.javaClass.simpleName}")
            }
            return
        }

        if (!tetherOn) {
            if (!force && stbRouteOffApplied) return
            if (!rootAvailable) {
                // Tethering mati: tidak ada rule yang perlu dipasang; status "menunggu" bersih.
                setStbRouteState(false, "", "", "")
                return
            }
            if (!force && lastStbRouteEnsureAt != 0L && now - lastStbRouteEnsureAt < STB_ROUTE_INTERVAL_MS) return
            lastStbRouteEnsureAt = now
            try {
                val res = StbRouting.cleanup()
                applyStbRouteResult(res)
                if (res.ok) {
                    stbRouteOffApplied = true
                    lastStbRouteEnsureAt = 0L
                }
            } catch (t: Throwable) {
                AgentLog.w("STBROUTE", "cleanup error: ${t.javaClass.simpleName}: ${t.message}")
                setStbRouteState(false, "", "", "Error: ${t.message ?: t.javaClass.simpleName}")
            }
            return
        }
        if (!rootAvailable) {
            setStbRouteState(false, "", "", "Butuh root")
            return
        }
        val wasOffApplied = stbRouteOffApplied
        stbRouteOffApplied = false
        if (!force && !wasOffApplied && lastStbRouteEnsureAt != 0L &&
            now - lastStbRouteEnsureAt < STB_ROUTE_INTERVAL_MS
        ) return
        lastStbRouteEnsureAt = now
        try {
            applyStbRouteResult(StbRouting.ensure(this))
        } catch (t: Throwable) {
            AgentLog.w("STBROUTE", "ensure error: ${t.javaClass.simpleName}: ${t.message}")
            setStbRouteState(false, "", "", "Error: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    /** Reapply setelah Tethering.ensure()/restart() sukses (jaringan bisa berganti peer DHCP). */
    private fun reapplyStbRouting(cfg: Config) {
        if (!cfg.stbRoutingEnabled || !rootAvailable) return
        stbRouteOffApplied = false
        lastStbRouteEnsureAt = SystemClock.elapsedRealtime()
        lastStbTetheringOn = true
        try {
            applyStbRouteResult(StbRouting.reapply(this))
        } catch (t: Throwable) {
            AgentLog.w("STBROUTE", "reapply error: ${t.javaClass.simpleName}: ${t.message}")
            setStbRouteState(false, "", "", "Error: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    private fun applyStbRouteResult(res: StbRouting.Result) {
        val st = res.status
        AgentState.stbRouteActive = st.active
        AgentState.stbRoutePeerIp = st.peerIp
        AgentState.stbRouteInterface = st.iface
        AgentState.stbRouteError = if (res.ok) "" else res.error.ifBlank { st.error }
    }

    private fun setStbRouteState(active: Boolean, peer: String, iface: String, error: String) {
        AgentState.stbRouteActive = active
        AgentState.stbRoutePeerIp = peer
        AgentState.stbRouteInterface = iface
        AgentState.stbRouteError = error
    }

    private fun ensureHttpApi(cfg: Config) {
        if (!cfg.httpApiEnabled) {
            httpApi?.stop()
            apiPort = -1
            return
        }
        val api = httpApi
        if (api == null) {
            val created = HttpApi(
                this,
                { handler.post { runManualRefresh("api") } },
                { key -> AdbHealth.installKey(key) },
                { requestReboot("api") },
                { requestAirplaneTest() },
                {
                    JSONObject()
                        .put("versionName", Updater.currentVersionName())
                        .put("versionCode", Updater.currentVersionCode())
                        .put("updateUrl", ConfigStore.get().updateUrl)
                },
                { Stats.snapshot() },
                onApn = { action, body -> handleApnApi(action, body) },
                onBand = { action, body -> handleBandApi(action, body) }
            )
            created.start(cfg.httpApiPort)
            httpApi = created
            apiPort = cfg.httpApiPort
        } else if (!api.isRunning() || apiPort != cfg.httpApiPort) {
            api.start(cfg.httpApiPort)
            apiPort = cfg.httpApiPort
        }
    }

    // ---------------------------------------------------------------- APN API

    private fun handleApnApi(action: String, body: JSONObject): HttpRouter.Resp {
        return when (action) {
            "list" -> {
                val snap = try {
                    ApnManager.snapshot(this, rootOverride = rootAvailable)
                } catch (t: Throwable) {
                    ApnManager.Snapshot(rootAvailable = rootAvailable, error = t.message ?: t.javaClass.simpleName)
                }
                ApnManager.publishState(snap)
                HttpRouter.Resp(200, ApnManager.apiJson(this, snap).toString())
            }
            "save" -> {
                val apn = try {
                    Apn.fromJson(body)
                } catch (t: Throwable) {
                    return apnErr(400, "JSON APN tidak valid: ${t.message}")
                }
                apnMutationResult(ApnManager.save(this, apn), "id")
            }
            "delete" -> {
                val id = body.optLong("id", -1L)
                if (id <= 0) return apnErr(400, "id wajib diisi")
                apnMutationResult(ApnManager.delete(this, id), "id")
            }
            "select" -> {
                val id = body.optLong("id", -1L)
                if (id <= 0) return apnErr(400, "id wajib diisi")
                val apply = body.optBoolean("apply", true)
                apnMutationResult(ApnManager.select(this, id, applyNow = apply), "id")
            }
            "restore" -> apnMutationResult(ApnManager.restoreBackup(this), "preferredId")
            else -> apnErr(400, "aksi APN tidak dikenal: $action")
        }
    }

    private fun apnMutationResult(res: ApnOpResult, idKey: String): HttpRouter.Resp {
        return if (res.ok) {
            scheduleApnStateRefresh()
            HttpRouter.Resp(
                200,
                JSONObject().put("ok", true).put(idKey, res.id).put("message", res.message).toString()
            )
        } else {
            val code = if (res.error.startsWith("Butuh root", ignoreCase = true)) 403 else 400
            apnErr(code, res.error)
        }
    }

    private fun apnErr(code: Int, message: String): HttpRouter.Resp =
        HttpRouter.Resp(code, JSONObject().put("ok", false).put("error", message).toString())

    private fun scheduleApnStateRefresh() {
        try {
            handler.post { updateApnState(ConfigStore.get(), SystemClock.elapsedRealtime(), true) }
        } catch (_: Throwable) {
        }
    }

    // --------------------------------------------------------------- Band API

    private fun handleBandApi(action: String, body: JSONObject): HttpRouter.Resp {
        return when (action) {
            "info" -> {
                val snap = BandManager.snapshot(this, rootOverride = rootAvailable)
                BandManager.publishState(snap)
                HttpRouter.Resp(200, BandManager.apiJson(this, snap).toString())
            }
            "lock" -> {
                val bands = parseBandsFromBody(body)
                if (bands.isEmpty()) return bandErr(400, "bands wajib diisi (contoh [3,8,40])")
                if (!Shell.isRoot()) return bandErr(403, "Butuh root untuk mengunci band")
                val cfg = ConfigStore.get()
                val res = BandManager.applyBands(this, bands, cfg, reconnect = body.optBoolean("reconnect", true))
                if (!res.ok) {
                    val code = if (res.error.startsWith("Butuh root", ignoreCase = true)) 403 else 400
                    return bandErr(code, res.error)
                }
                val saved = ConfigStore.update(
                    cfg.copy(bandLockEnabled = true, bandLockBands = BandLock.csv(bands), bandLockReapply = true).sanitized()
                )
                AgentState.bandLockBands = saved.bandLockBands
                AgentState.bandLockAppliedAt = System.currentTimeMillis()
                AgentState.bandLockState = "applied"
                AgentState.bandLockError = ""
                scheduleBandStateRefresh()
                val arr = JSONArray()
                for (b in bands) arr.put(b)
                HttpRouter.Resp(
                    200,
                    JSONObject().put("ok", true).put("bands", arr).put("message", res.message).toString()
                )
            }
            "rat" -> {
                val mode = body.optInt("mode", -1)
                if (mode !in 0..22) return bandErr(400, "mode RAT tidak valid (0..22)")
                if (!Shell.isRoot()) return bandErr(403, "Butuh root untuk mengubah mode jaringan")
                val res = BandManager.setRatMode(this, mode, reconnect = body.optBoolean("reconnect", true))
                if (!res.ok) return bandErr(400, res.error)
                ConfigStore.update(
                    ConfigStore.get().copy(ltePreferredMode = mode, lteGuardEnabled = true).sanitized()
                )
                scheduleBandStateRefresh()
                HttpRouter.Resp(
                    200,
                    JSONObject().put("ok", true).put("mode", mode).put("label", BandRat.label(mode))
                        .put("message", res.message).toString()
                )
            }
            "reset" -> {
                if (!Shell.isRoot()) return bandErr(403, "Butuh root")
                val cfg = ConfigStore.get()
                val res = BandManager.resetBands(this, cfg, reconnect = body.optBoolean("reconnect", true))
                if (!res.ok) return bandErr(400, res.error)
                ConfigStore.update(cfg.copy(bandLockEnabled = false, bandLockBands = "").sanitized())
                AgentState.bandLockAppliedAt = 0L
                AgentState.bandLockState = "off"
                AgentState.bandLockError = ""
                scheduleBandStateRefresh()
                HttpRouter.Resp(200, JSONObject().put("ok", true).put("message", res.message).toString())
            }
            else -> bandErr(400, "aksi band tidak dikenal: $action")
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

    private fun bandErr(code: Int, message: String): HttpRouter.Resp =
        HttpRouter.Resp(code, JSONObject().put("ok", false).put("error", message).toString())

    private fun scheduleBandStateRefresh() {
        try {
            handler.post { updateBandState(ConfigStore.get(), true) }
        } catch (_: Throwable) {
        }
    }

    private fun ensureCallWatcher(cfg: Config) {        if (cfg.rejectCalls) {
            if (callWatcher == null) {
                val w = CallStateWatcher(this)
                w.start()
                callWatcher = w
            }
        } else {
            callWatcher?.stop()
            callWatcher = null
        }
    }

    // ------------------------------------------------------------ notifications

    private fun buildNotification(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT
        )
        val refreshPi = PendingIntent.getService(
            this, 1, Intent(this, AgentService::class.java).setAction(ACTION_REFRESH), PendingIntent.FLAG_UPDATE_CURRENT
        )
        val action = Notification.Action.Builder(R.drawable.ic_notification, "Pulihkan", refreshPi).build()
        return Notification.Builder(this)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notify_title))
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .addAction(action)
            .build()
    }

    private fun updateNotification() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastNotifyAt < 5_000L) return
        lastNotifyAt = now
        val st = AgentState
        val net = when (st.internetOk) {
            true -> "terhubung"
            false -> "terputus"
            null -> "?"
        }
        val tether = when (st.tetheringOn) {
            true -> "aktif"
            false -> "mati"
            null -> "?"
        }
        val phaseId = when (st.phase.uppercase()) { "MONITOR" -> "Memantau"; "MONITOR-NOROOT" -> "Memantau (tanpa root)"; "QUIET" -> "Jam tenang"; "THERMAL" -> "Suhu panas"; "REFRESHING" -> "Memulihkan"; "REBOOTING" -> "Sedang reboot"; "PAUSED" -> "Dijeda"; "STOPPED" -> "Berhenti"; else -> "Siap" }
        val text = "Kondisi: $phaseId · Internet $net · Sharing USB $tether · Baterai ${st.batteryPct}% · Pemulihan ${st.refreshCount}×"
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFY_ID, buildNotification(text))
        } catch (_: Throwable) {
        }
    }
}
