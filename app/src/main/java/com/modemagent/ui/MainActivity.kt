package com.modemagent.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.switchmaterial.SwitchMaterial
import com.modemagent.R
import com.modemagent.core.AgentLog
import com.modemagent.core.AgentService
import com.modemagent.core.AgentState
import com.modemagent.core.BandLock
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.core.Notifier
import com.modemagent.core.Stats
import com.modemagent.core.Telegram
import com.modemagent.core.Updater
import com.modemagent.sys.DeviceProvisioner
import com.modemagent.sys.NetworkProbe
import com.modemagent.sys.RadioInfo
import com.modemagent.ui.manager.AdbRemoteActivity
import com.modemagent.ui.manager.ApiManagerActivity
import com.modemagent.ui.manager.BandLockActivity
import com.modemagent.ui.manager.ConnectionManagerActivity
import com.modemagent.ui.manager.DoctorActivity
import com.modemagent.ui.manager.ManagerDialogs
import com.modemagent.ui.manager.NetworkSignalActivity
import com.modemagent.ui.manager.NotificationManagerActivity
import com.modemagent.ui.manager.PowerManagerActivity
import com.modemagent.ui.manager.SecurityManagerActivity
import com.modemagent.ui.manager.TetheringManagerActivity
import com.modemagent.ui.manager.UpdateManagerActivity
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shell 4 tab: Beranda, Menu (direktori manager), Aktivitas (log), Pengaturan
 * (layanan & kredensial global, preferensi aplikasi, cadangan & konfigurasi, tentang).
 */
class MainActivity : AppCompatActivity() {
    // top bar
    private lateinit var statusDot: View
    private lateinit var tvTopSub: TextView
    private lateinit var swEnabled: SwitchMaterial
    private lateinit var bottomNav: BottomNavigationView

    // tabs
    private lateinit var tabHome: View
    private lateinit var tabManager: View
    private lateinit var tabLog: View
    private lateinit var tabSetelan: View

    // home
    private lateinit var heroDot: View
    private lateinit var tvHeroStatus: TextView
    private lateinit var tvHeroSub: TextView
    private lateinit var chipPhase: TextView
    private lateinit var chipRoot: TextView
    private lateinit var tvTether: TextView
    private lateinit var tvTetherSub: TextView
    private lateinit var tvAirplane: TextView
    private lateinit var tvAirplaneSub: TextView
    private lateinit var tvBattery: TextView
    private lateinit var tvBatterySub: TextView
    private lateinit var tvAdb: TextView
    private lateinit var tvAdbSub: TextView
    private lateinit var tvLastRefresh: TextView
    private lateinit var tvLastError: TextView
    private lateinit var tvNetEmpty: View
    private lateinit var boxNetContent: View
    private lateinit var tvNet1: TextView
    private lateinit var tvNetType: TextView
    private lateinit var tvNetBand: TextView
    private lateinit var tvNetSignal: TextView
    private lateinit var tvNet2: TextView
    private lateinit var tvNet3: TextView
    private lateinit var tvNet4: TextView
    private lateinit var progressData: com.google.android.material.progressindicator.LinearProgressIndicator
    private lateinit var tvApnTitle: TextView
    private lateinit var tvApnSummary: TextView
    private lateinit var tvReadinessSummary: TextView
    private lateinit var cardStats: View
    private lateinit var boxStats: View
    private lateinit var tvStatsEmpty: TextView
    private lateinit var tvStatRefresh: TextView
    private lateinit var tvStatOk: TextView
    private lateinit var tvStatFail: TextView
    private lateinit var tvStatOutage: TextView
    private lateinit var latencyChart: LatencyChartView

    // manager
    private lateinit var rvManagers: RecyclerView
    private lateinit var managerAdapter: ManagerAdapter

    // log
    private lateinit var tvLogInfo: TextView
    private lateinit var rvLog: RecyclerView
    private lateinit var logAdapter: LogAdapter

    // pengaturan
    private lateinit var svSetelan: ScrollView
    private lateinit var cardCredentials: View
    private lateinit var tvTgTokenValue: TextView
    private lateinit var tvTgChatValue: TextView
    private lateinit var tvAiBaseValue: TextView
    private lateinit var tvAiKeyValue: TextView
    private lateinit var tvAiModelValue: TextView
    private lateinit var tvApiTokenValue: TextView
    private lateinit var swTechMode: SwitchMaterial
    private lateinit var tvLogMaxBytesValue: TextView
    private lateinit var tvBootDelayValue: TextView
    private lateinit var boxJsonEditor: LinearLayout
    private lateinit var etJson: EditText
    private lateinit var tvSaveResult: TextView
    private lateinit var tvSetelanSub: TextView
    private lateinit var tvSetelanVersion: TextView

    private var suppressSwitch = false
    private var suppressTech = false
    private var tickCount = 0
    private val ui = Handler(Looper.getMainLooper())

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) importConfigFrom(uri)
    }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) exportConfigTo(uri)
    }

    private val updater = object : Runnable {
        override fun run() {
            refreshStatus()
            if (tabLog.visibility == View.VISIBLE) refreshLogs()
            if (tabManager.visibility == View.VISIBLE) {
                tickCount++
                if (tickCount % 2 == 0) managerAdapter.refreshStatuses()
            }
            ui.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AgentLog.init(this)
        setContentView(R.layout.activity_main)
        bindViews()
        setupListeners()
        setupManagers()
        applyWidePadding()
        showTab(R.id.nav_home)
        bottomNav.selectedItemId = R.id.nav_home
        handleIntentExtras(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentExtras(intent)
    }

    private fun applyWidePadding() {
        val sw = resources.configuration.screenWidthDp
        if (sw <= 600) return
        val side = dp((sw - 560) / 2)
        fun pad(v: View) { v.setPadding(side, v.paddingTop, side, v.paddingBottom) }
        fun padScroll(scroll: View) {
            val child = (scroll as? ViewGroup)?.getChildAt(0) ?: return
            pad(child)
        }
        padScroll(findViewById(R.id.tabHome))
        pad(findViewById(R.id.tabManager))
        pad(findViewById(R.id.tabLog))
        padScroll(findViewById(R.id.tabSetelan))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun handleIntentExtras(intent: Intent?) {
        if (intent == null) return
        if (intent.getStringExtra("open_tab") == "settings") {
            bottomNav.selectedItemId = R.id.nav_settings
            showTab(R.id.nav_settings)
            if (intent.getStringExtra("scroll_to") == "credentials") {
                ui.post {
                    svSetelan.post { svSetelan.smoothScrollTo(0, cardCredentials.top) }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshReadinessSummary()
        ui.removeCallbacks(updater)
        ui.post(updater)
    }

    private fun refreshReadinessSummary() {
        Thread {
            val text = try {
                DeviceProvisioner.summary(applicationContext)
            } catch (_: Throwable) {
                "Belum diperiksa"
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) tvReadinessSummary.text = text
            }
        }.start()
    }

    override fun onPause() {
        super.onPause()
        ui.removeCallbacks(updater)
    }

    // --------------------------------------------------------------- bindings

    private fun bindViews() {
        statusDot = findViewById(R.id.statusDot)
        tvTopSub = findViewById(R.id.tvTopSub)
        swEnabled = findViewById(R.id.swEnabled)
        UiTints.applySwitch(swEnabled, this)
        bottomNav = findViewById(R.id.bottomNav)
        tabHome = findViewById(R.id.tabHome)
        tabManager = findViewById(R.id.tabManager)
        tabLog = findViewById(R.id.tabLog)
        tabSetelan = findViewById(R.id.tabSetelan)

        heroDot = findViewById(R.id.heroDot)
        tvHeroStatus = findViewById(R.id.tvHeroStatus)
        tvHeroSub = findViewById(R.id.tvHeroSub)
        chipPhase = findViewById(R.id.chipPhase)
        chipRoot = findViewById(R.id.chipRoot)
        tvTether = findViewById(R.id.tvTether)
        tvTetherSub = findViewById(R.id.tvTetherSub)
        tvAirplane = findViewById(R.id.tvAirplane)
        tvAirplaneSub = findViewById(R.id.tvAirplaneSub)
        tvBattery = findViewById(R.id.tvBattery)
        tvBatterySub = findViewById(R.id.tvBatterySub)
        tvAdb = findViewById(R.id.tvAdb)
        tvAdbSub = findViewById(R.id.tvAdbSub)
        tvLastRefresh = findViewById(R.id.tvLastRefresh)
        tvLastError = findViewById(R.id.tvLastError)
        tvNetEmpty = findViewById(R.id.tvNetEmpty)
        boxNetContent = findViewById(R.id.boxNetContent)
        tvNet1 = findViewById(R.id.tvNet1)
        tvNetType = findViewById(R.id.tvNetType)
        tvNetBand = findViewById(R.id.tvNetBand)
        tvNetSignal = findViewById(R.id.tvNetSignal)
        tvNet2 = findViewById(R.id.tvNet2)
        tvNet3 = findViewById(R.id.tvNet3)
        tvNet4 = findViewById(R.id.tvNet4)
        progressData = findViewById(R.id.progressData)
        tvApnTitle = findViewById(R.id.tvApnTitle)
        tvApnSummary = findViewById(R.id.tvApnSummary)
        tvReadinessSummary = findViewById(R.id.tvReadinessSummary)
        cardStats = findViewById(R.id.cardStats)
        boxStats = findViewById(R.id.boxStats)
        tvStatsEmpty = findViewById(R.id.tvStatsEmpty)
        tvStatRefresh = findViewById(R.id.tvStatRefresh)
        tvStatOk = findViewById(R.id.tvStatOk)
        tvStatFail = findViewById(R.id.tvStatFail)
        tvStatOutage = findViewById(R.id.tvStatOutage)
        latencyChart = findViewById(R.id.latencyChart)

        rvManagers = findViewById(R.id.rvManagers)
        rvManagers.layoutManager = GridLayoutManager(this, 2).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int = if (managerAdapter.isHeader(position)) 2 else 1
            }
        }
        managerAdapter = ManagerAdapter()
        rvManagers.adapter = managerAdapter

        tvLogInfo = findViewById(R.id.tvLogInfo)
        rvLog = findViewById(R.id.rvLog)
        logAdapter = LogAdapter(this)
        rvLog.layoutManager = LinearLayoutManager(this)
        rvLog.adapter = logAdapter

        svSetelan = findViewById(R.id.tabSetelan)
        cardCredentials = findViewById(R.id.cardCredentials)
        tvTgTokenValue = findViewById(R.id.tvTgTokenValue)
        tvTgChatValue = findViewById(R.id.tvTgChatValue)
        tvAiBaseValue = findViewById(R.id.tvAiBaseValue)
        tvAiKeyValue = findViewById(R.id.tvAiKeyValue)
        tvAiModelValue = findViewById(R.id.tvAiModelValue)
        tvApiTokenValue = findViewById(R.id.tvApiTokenValue)
        swTechMode = findViewById(R.id.swTechMode)
        UiTints.applySwitch(swTechMode, this)
        tvLogMaxBytesValue = findViewById(R.id.tvLogMaxBytesValue)
        tvBootDelayValue = findViewById(R.id.tvBootDelayValue)
        boxJsonEditor = findViewById(R.id.boxJsonEditor)
        etJson = findViewById(R.id.etJson)
        tvSaveResult = findViewById(R.id.tvSaveResult)
        tvSetelanSub = findViewById(R.id.tvSetelanSub)
        tvSetelanVersion = findViewById(R.id.tvSetelanVersion)
    }

    private fun setupListeners() {
        bottomNav.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        swEnabled.setOnCheckedChangeListener { _, checked ->
            if (suppressSwitch) return@setOnCheckedChangeListener
            val c = ConfigStore.get()
            if (c.enabled != checked) {
                ConfigStore.update(c.copy(enabled = checked))
                if (checked) AgentService.start(this) else AgentService.start(this, AgentService.ACTION_STOP)
                toast(if (checked) "Agent diaktifkan" else "Agent dijeda")
            }
        }
        findViewById<View>(R.id.btnRefresh).setOnClickListener {
            AgentService.start(this, AgentService.ACTION_REFRESH)
            toast("Pemulihan koneksi dimasukkan ke antrean")
        }
        findViewById<View>(R.id.btnTestInternet).setOnClickListener { testInternet() }
        findViewById<View>(R.id.btnDoctorShort).setOnClickListener {
            startActivity(Intent(this, DoctorActivity::class.java))
        }
        findViewById<View>(R.id.btnStartService).setOnClickListener {
            AgentService.start(this)
            toast("Agent dijalankan")
        }
        findViewById<View>(R.id.btnStopService).setOnClickListener {
            AgentService.start(this, AgentService.ACTION_STOP)
            toast("Agent dihentikan")
        }
        findViewById<View>(R.id.btnGrantPerm).setOnClickListener { requestPerms() }
        findViewById<View>(R.id.btnExportLog).setOnClickListener { exportLog() }
        findViewById<View>(R.id.cardNetwork).setOnClickListener {
            startActivity(Intent(this, NetworkSignalActivity::class.java))
        }
        findViewById<View>(R.id.cardApn).setOnClickListener {
            startActivity(Intent(this, ApnActivity::class.java))
        }
        findViewById<View>(R.id.cardReadiness).setOnClickListener {
            startActivity(Intent(this, com.modemagent.ui.manager.DoctorActivity::class.java))
        }

        // ---------------- Pengaturan: layanan & kredensial ----------------
        findViewById<View>(R.id.rowTgToken).setOnClickListener {
            ManagerDialogs.edit(
                this,
                "Token Bot Telegram",
                ConfigStore.get().telegramBotToken,
                "123456:ABC...",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            ) { v -> saveConfig { it.copy(telegramBotToken = v) } }
        }
        findViewById<View>(R.id.rowTgChat).setOnClickListener {
            ManagerDialogs.edit(
                this,
                "Chat ID Telegram",
                ConfigStore.get().telegramChatId,
                "123456789",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            ) { v -> saveConfig { it.copy(telegramChatId = v) } }
        }
        findViewById<View>(R.id.rowAiBase).setOnClickListener {
            ManagerDialogs.edit(
                this,
                "Alamat Layanan AI",
                ConfigStore.get().aiBaseUrl,
                "https://api.openai.com/v1",
                InputType.TYPE_CLASS_TEXT,
                validator = { v -> if (v.isNotBlank() && !v.startsWith("http")) "Alamat harus diawali http:// atau https://" else null }
            ) { v -> saveConfig { it.copy(aiBaseUrl = v) } }
        }
        findViewById<View>(R.id.rowAiKey).setOnClickListener {
            ManagerDialogs.edit(
                this,
                "Kunci API AI",
                ConfigStore.get().aiApiKey,
                "sk-...",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            ) { v -> saveConfig { it.copy(aiApiKey = v) } }
        }
        findViewById<View>(R.id.rowAiModel).setOnClickListener {
            ManagerDialogs.edit(
                this,
                "Model AI",
                ConfigStore.get().aiModel,
                "gpt-4o-mini",
                InputType.TYPE_CLASS_TEXT
            ) { v -> saveConfig { it.copy(aiModel = v) } }
        }
        findViewById<View>(R.id.rowApiToken).setOnClickListener {
            ManagerDialogs.choose(
                this,
                "Token API",
                listOf("Salin token", "Buat ulang token"),
                -1
            ) { idx ->
                if (idx == 0) {
                    val token = ConfigStore.get().httpApiToken
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Token API", token))
                    toast("Token disalin")
                } else {
                    confirmRegenToken()
                }
            }
        }
        findViewById<View>(R.id.btnSettingsTestTelegram).setOnClickListener {
            toast("Mengirim tes Telegram…")
            Thread {
                val ok = Notifier.test()
                runOnUiThread { toast(if (ok) "Tes Telegram terkirim" else "Gagal mengirim — periksa token dan Chat ID") }
            }.start()
        }
        findViewById<View>(R.id.btnSettingsRegenToken).setOnClickListener { confirmRegenToken() }

        // ---------------- Pengaturan: aplikasi ----------------
        swTechMode.setOnCheckedChangeListener { _, checked ->
            if (suppressTech) return@setOnCheckedChangeListener
            val ok = saveConfigSilent { it.copy(techMode = checked) }
            if (ok) {
                toast(if (checked) "Mode Teknis aktif — buka ulang halaman manager" else "Mode Teknis nonaktif")
                refreshStatus()
            } else {
                suppressTech = true
                swTechMode.isChecked = !checked
                suppressTech = false
            }
        }
        findViewById<View>(R.id.rowLogMaxBytes).setOnClickListener {
            val currentKb = (ConfigStore.get().logMaxBytes / 1024L).toInt().coerceAtLeast(16)
            ManagerDialogs.edit(
                this,
                "Batas Ukuran Aktivitas (KB)",
                currentKb.toString(),
                "16 sampai 10240",
                InputType.TYPE_CLASS_NUMBER,
                validator = { v ->
                    val n = v.toIntOrNull()
                    if (n == null || n !in 16..10_240) "Harus 16–10240 KB" else null
                }
            ) { v ->
                val kb = v.toIntOrNull() ?: 512
                if (saveConfig { it.copy(logMaxBytes = kb * 1024L) }) AgentLog.setMaxBytes(kb * 1024L)
            }
        }
        findViewById<View>(R.id.rowBootDelay).setOnClickListener {
            val currentSec = (ConfigStore.get().bootDelayMs / 1000L).toInt()
            ManagerDialogs.edit(
                this,
                "Jeda Boot (detik)",
                currentSec.toString(),
                "0–300",
                InputType.TYPE_CLASS_NUMBER,
                validator = { v ->
                    val n = v.toIntOrNull()
                    if (n == null || n !in 0..300) "Harus 0–300 detik" else null
                }
            ) { v ->
                val sec = v.toIntOrNull() ?: 20
                saveConfig { it.copy(bootDelayMs = sec * 1000L) }
            }
        }

        // ---------------- Pengaturan: cadangan & konfigurasi ----------------
        findViewById<View>(R.id.rowExportConfig).setOnClickListener {
            try {
                exportLauncher.launch("modemagent-config.json")
            } catch (t: Throwable) {
                toast("Tidak bisa membuka pemilih file: ${t.message}")
            }
        }
        findViewById<View>(R.id.rowImportConfig).setOnClickListener {
            try {
                importLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
            } catch (t: Throwable) {
                toast("Tidak bisa membuka pemilih file: ${t.message}")
            }
        }
        findViewById<View>(R.id.btnJsonLoad).setOnClickListener {
            etJson.setText(ConfigStore.get().toJson().toString(2))
            toast("Konfigurasi dimuat ke editor")
        }
        findViewById<View>(R.id.btnJsonSave).setOnClickListener { saveJsonEditor() }
        findViewById<View>(R.id.btnJsonDefault).setOnClickListener {
            etJson.setText(Config.DEFAULTS.toJson().toString(2))
            toast("Nilai bawaan dimuat — tekan Simpan")
        }
        findViewById<View>(R.id.rowResetConfig).setOnClickListener {
            ManagerDialogs.confirm(
                this,
                "Kembalikan ke pengaturan bawaan?",
                "Semua pengaturan fitur dikembalikan ke nilai awal. Token API akan dibuat ulang otomatis.",
                "Kembalikan",
                destructive = true
            ) {
                val next = Config.DEFAULTS.sanitized()
                val errors = next.validate()
                if (errors.isNotEmpty()) {
                    toast(errors.first())
                } else {
                    ConfigStore.update(next)
                    etJson.setText(ConfigStore.get().toJson().toString(2))
                    tvSaveResult.text = "Pengaturan dikembalikan ke nilai bawaan."
                    toast("Pengaturan dikembalikan ke nilai bawaan")
                    refreshStatus()
                }
            }
        }

        findViewById<View>(R.id.rowAboutUpdate).setOnClickListener {
            startActivity(Intent(this, UpdateManagerActivity::class.java))
        }
    }

    private fun confirmRegenToken() {
        ManagerDialogs.confirm(
            this,
            "Buat ulang Token API?",
            "Token lama langsung tidak berlaku. Dashboard dan otomasi harus memakai token baru.",
            "Buat Ulang",
            destructive = true
        ) {
            if (saveConfigSilent { it.copy(httpApiToken = ConfigStore.randomToken()) }) {
                toast("Token API baru dibuat")
                refreshStatus()
            }
        }
    }

    private fun saveConfig(update: (Config) -> Config): Boolean {
        val ok = saveConfigSilent(update)
        if (ok) toast("Pengaturan tersimpan")
        return ok
    }

    private fun saveConfigSilent(update: (Config) -> Config): Boolean {
        val next = update(ConfigStore.get()).sanitized()
        val errors = next.validate()
        if (errors.isNotEmpty()) {
            toast(errors.first())
            return false
        }
        ConfigStore.update(next)
        refreshStatus()
        return true
    }

    private fun saveJsonEditor() {
        try {
            val obj = JSONObject(etJson.text.toString())
            val cfg = Config.fromJson(obj, ConfigStore.get()).sanitized()
            val errors = cfg.validate()
            if (errors.isNotEmpty()) {
                tvSaveResult.text = "JSON tidak valid:\n" + errors.joinToString("\n") { "• $it" }
                toast(errors.first())
                return
            }
            ConfigStore.update(cfg)
            etJson.setText(cfg.toJson().toString(2))
            tvSaveResult.text = "Konfigurasi JSON tersimpan."
            toast("Konfigurasi tersimpan")
            refreshStatus()
        } catch (t: Throwable) {
            tvSaveResult.text = "Gagal membaca JSON: ${t.message}"
            toast("Format JSON tidak valid")
        }
    }

    private fun importConfigFrom(uri: Uri) {
        tvSaveResult.text = "Mengimpor konfigurasi…"
        Thread {
            val err = try {
                val stream = contentResolver.openInputStream(uri)
                val text = if (stream == null) null else stream.use { ConfigStore.readTextBounded(it) }
                if (text == null) {
                    "File konfigurasi tidak bisa dibaca atau terlalu besar (maks ${ConfigStore.MAX_IMPORT_BYTES / 1024} KB)"
                } else {
                    val obj = JSONObject(text)
                    val cfg = Config.fromJson(obj, ConfigStore.get()).sanitized()
                    val errors = cfg.validate()
                    if (errors.isNotEmpty()) {
                        "Tidak valid: " + errors.joinToString("; ")
                    } else {
                        ConfigStore.update(cfg)
                        null
                    }
                }
            } catch (t: Throwable) {
                "Gagal impor: ${t.message}"
            }
            runOnUiThread {
                if (err == null) {
                    etJson.setText(ConfigStore.get().toJson().toString(2))
                    tvSaveResult.text = "Konfigurasi berhasil diimpor."
                    toast("Konfigurasi diimpor")
                    refreshStatus()
                } else {
                    tvSaveResult.text = err
                    toast(err)
                }
            }
        }.start()
    }

    private fun exportConfigTo(uri: Uri) {
        tvSaveResult.text = "Mengekspor konfigurasi…"
        Thread {
            val ok = try {
                contentResolver.openOutputStream(uri)?.use {
                    it.write(ConfigStore.get().toJson().toString(2).toByteArray(Charsets.UTF_8))
                }
                true
            } catch (t: Throwable) {
                false
            }
            runOnUiThread {
                tvSaveResult.text = if (ok) "Konfigurasi diekspor ke file." else "Gagal ekspor konfigurasi."
                toast(if (ok) "Konfigurasi diekspor" else "Gagal ekspor konfigurasi")
            }
        }.start()
    }

    // --------------------------------------------------------------- managers

    private sealed class ManagerRow {
        data class Header(val title: String) : ManagerRow()
        data class Tile(
            val title: String,
            val icon: Int,
            val target: Class<out AppCompatActivity>,
            val status: () -> String
        ) : ManagerRow()
    }

    private fun managerRows(): List<ManagerRow> = listOf(
        ManagerRow.Header("KONEKSI & MODEM"),
        ManagerRow.Tile("Modem & Pemulihan", R.drawable.ic_refresh, ConnectionManagerActivity::class.java) {
            val c = ConfigStore.get()
            val st = AgentState
            when {
                !st.serviceRunning -> if (c.enabled) "Belum berjalan" else "Dijeda"
                st.internetOk == true -> "Terhubung · cek ${c.probeIntervalMs / 1000} dtk"
                st.internetOk == false -> "Terputus · memulihkan"
                else -> "Memeriksa koneksi…"
            }
        },
        ManagerRow.Tile("Jaringan & Sinyal", R.drawable.ic_wifi, NetworkSignalActivity::class.java) {
            val st = AgentState
            if (st.operatorName.isBlank() && st.networkType.isBlank()) "Belum ada data jaringan"
            else {
                val band = if (st.lteBand.isNotBlank()) " · Band ${st.lteBand}" else ""
                "${st.operatorName.ifBlank { "Operator —" }} · ${networkLabel(st.networkType)}$band"
            }
        },
        ManagerRow.Tile("Kunci Band LTE", R.drawable.ic_signal, BandLockActivity::class.java) {
            val c = ConfigStore.get()
            val st = AgentState
            BandLock.menuStatus(c.bandLockEnabled, c.bandLockBands, st.bandLockState, st.bandLockBackend)
        },
        ManagerRow.Tile("APN", R.drawable.ic_link, ApnActivity::class.java) {
            val st = AgentState
            if (st.apnCount >= 0) "${st.apnOperator.ifBlank { "Operator" }} · ${st.apnCount} APN"
            else "Belum terbaca"
        },
        ManagerRow.Header("PERANGKAT & REMOTE"),
        ManagerRow.Tile("Sharing USB (Tethering)", R.drawable.ic_usb, TetheringManagerActivity::class.java) {
            val st = AgentState
            val t = when (st.tetheringOn) { true -> "Aktif"; false -> "Mati"; null -> "Belum diketahui" }
            "$t · ${if (ConfigStore.get().autoTether) "otomatis" else "manual"}"
        },
        ManagerRow.Tile("ADB & Remote", R.drawable.ic_remote, AdbRemoteActivity::class.java) {
            val st = AgentState
            val adb = if (st.adbEnabled == true && st.adbdRunning == true) "Aktif" else "Belum aktif"
            "$adb · port ${ConfigStore.get().adbTcpPort}"
        },
        ManagerRow.Tile("Baterai & Suhu", R.drawable.ic_battery, PowerManagerActivity::class.java) {
            val st = AgentState
            val bat = if (st.batteryPct >= 0) "${st.batteryPct}%" else "—"
            val cpu = st.cpuTempC?.let { String.format(Locale.US, "%.0f°C", it) } ?: "—"
            "$bat · suhu CPU $cpu"
        },
        ManagerRow.Tile("Akses API & Dashboard", R.drawable.ic_cloud, ApiManagerActivity::class.java) {
            val c = ConfigStore.get()
            if (c.httpApiEnabled) "Aktif · port ${c.httpApiPort}" else "Nonaktif"
        },
        ManagerRow.Header("NOTIFIKASI & KEAMANAN"),
        ManagerRow.Tile("Notifikasi", R.drawable.ic_bell, NotificationManagerActivity::class.java) {
            val c = ConfigStore.get()
            val tg = if (Telegram.isConfigured(c.telegramBotToken, c.telegramChatId)) "Telegram siap" else "Telegram belum diatur"
            "$tg · ${if (c.telegramNotifyEnabled) "aktif" else "nonaktif"}"
        },
        ManagerRow.Tile("Keamanan & Konflik", R.drawable.ic_shield, SecurityManagerActivity::class.java) {
            val c = ConfigStore.get()
            val blokir = if (c.rejectCalls) "Blokir panggilan aktif" else "Blokir panggilan nonaktif"
            "$blokir · AI ${if (c.aiApiKey.isNotBlank()) "siap" else "belum diatur"}"
        },
        ManagerRow.Header("SISTEM"),
        ManagerRow.Tile("Pembaruan Aplikasi", R.drawable.ic_update, UpdateManagerActivity::class.java) {
            "Versi ${Updater.currentVersionName()}"
        },
        ManagerRow.Tile("Cek Kesehatan Perangkat", R.drawable.ic_check_circle, DoctorActivity::class.java) {
            val st = AgentState
            val root = when (st.rootAvailable) {
                true -> "Root tersedia"
                false -> "Tanpa root"
                null -> "Root belum diketahui"
            }
            "$root · ${phaseLabel(st.phase)}"
        }
    )

    private fun setupManagers() {
        managerAdapter.submit(managerRows())
    }

    private inner class ManagerAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private var rows: List<ManagerRow> = emptyList()

        fun submit(list: List<ManagerRow>) {
            rows = list
            notifyDataSetChanged()
        }

        fun isHeader(position: Int): Boolean = rows.getOrNull(position) is ManagerRow.Header

        fun refreshStatuses() {
            for (i in rows.indices) {
                if (rows[i] is ManagerRow.Tile) notifyItemChanged(i)
            }
        }

        override fun getItemViewType(position: Int): Int = if (rows[position] is ManagerRow.Header) 0 else 1

        override fun getItemCount(): Int = rows.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return if (viewType == 0) {
                HeaderVH(inf.inflate(R.layout.item_manager_header, parent, false))
            } else {
                TileVH(inf.inflate(R.layout.item_manager_tile, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = rows[position]) {
                is ManagerRow.Header -> (holder as HeaderVH).title.text = row.title
                is ManagerRow.Tile -> {
                    val h = holder as TileVH
                    h.title.text = row.title
                    h.icon.setImageResource(row.icon)
                    h.sub.text = try {
                        row.status()
                    } catch (_: Throwable) {
                        "—"
                    }
                    h.itemView.setOnClickListener {
                        try {
                            it.context.startActivity(Intent(it.context, row.target))
                        } catch (t: Throwable) {
                            Toast.makeText(it.context, "Gagal membuka: ${t.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }

        inner class HeaderVH(view: View) : RecyclerView.ViewHolder(view) {
            val title: TextView = view.findViewById(R.id.tvManagerHeader)
        }

        inner class TileVH(view: View) : RecyclerView.ViewHolder(view) {
            val icon: android.widget.ImageView = view.findViewById(R.id.ivManagerIcon)
            val title: TextView = view.findViewById(R.id.tvManagerTitle)
            val sub: TextView = view.findViewById(R.id.tvManagerSub)
        }
    }

    // ------------------------------------------------------------------- tabs

    private fun showTab(id: Int) {
        tabHome.visibility = if (id == R.id.nav_home) View.VISIBLE else View.GONE
        tabManager.visibility = if (id == R.id.nav_manager) View.VISIBLE else View.GONE
        tabLog.visibility = if (id == R.id.nav_log) View.VISIBLE else View.GONE
        tabSetelan.visibility = if (id == R.id.nav_settings) View.VISIBLE else View.GONE
        if (id == R.id.nav_log) refreshLogs()
        if (id == R.id.nav_manager) managerAdapter.refreshStatuses()
    }

    // --------------------------------------------------------------- UI update

    private fun tint(view: View, colorRes: Int) {
        view.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, colorRes))
    }

    private fun color(colorRes: Int): Int = ContextCompat.getColor(this, colorRes)

    private fun phaseLabel(phase: String): String = when (phase.uppercase()) {
        "IDLE" -> "Siap"
        "MONITOR" -> "Memantau"
        "MONITOR-NOROOT" -> "Memantau tanpa root"
        "QUIET" -> "Jam tenang"
        "THERMAL" -> "Suhu panas"
        "REFRESHING" -> "Memulihkan"
        "REBOOTING" -> "Sedang mulai ulang"
        "PAUSED" -> "Dijeda"
        "STOPPED" -> "Berhenti"
        else -> phase
    }

    private fun networkLabel(type: String): String = when (type.trim().uppercase()) {
        "LTE" -> "4G (LTE)"
        "LTE+" -> "4G+ (LTE)"
        "H+" -> "3G+ (H+)"
        "3G" -> "3G"
        "EDGE", "2G" -> "2G"
        "EVDO", "1X", "EHRPD" -> "3G (CDMA)"
        "?" -> "—"
        else -> type.ifBlank { "—" }
    }

    private fun triggerLabel(trigger: String): String = when (trigger) {
        "auto" -> "otomatis"
        "manual" -> "manual"
        "api" -> "API"
        "apn-guard" -> "pemulihan APN"
        else -> trigger.ifBlank { "-" }
    }

    private fun maskSecret(s: String, keep: Int = 4): String {
        val t = s.trim()
        if (t.isEmpty()) return "(kosong)"
        if (t.length <= keep * 2) return "•".repeat(t.length)
        return "${t.take(keep)}…${t.takeLast(keep)}"
    }

    private fun setPrimary(btn: com.google.android.material.button.MaterialButton, primary: Boolean) {
        btn.backgroundTintList = ColorStateList.valueOf(color(if (primary) R.color.primary_dark else R.color.surface_variant))
        btn.setTextColor(color(if (primary) R.color.on_primary else R.color.on_surface))
        btn.strokeColor = ColorStateList.valueOf(color(if (primary) R.color.primary_dark else R.color.outline))
        btn.strokeWidth = if (primary) 0 else Math.max(1, resources.displayMetrics.density.toInt())
    }

    private fun signalLabel(level: Int): String = when (level) {
        4 -> "Sinyal sangat baik"
        3 -> "Sinyal baik"
        2 -> "Sinyal cukup"
        1 -> "Sinyal lemah"
        0 -> "Tidak ada sinyal"
        else -> "Sinyal belum terbaca"
    }

    private fun bytesLabel(bytes: Long): String = RadioInfo.formatBytes(bytes).replace('.', ',')

    private fun thousands(v: Long): String = String.format(Locale("id", "ID"), "%,d", v)

    private fun refreshStatus() {
        val cfg = ConfigStore.get()
        val st = AgentState
        val running = st.serviceRunning
        val active = running && cfg.enabled

        val statusColor = when {
            !running || !cfg.enabled -> R.color.muted
            st.internetOk == true -> R.color.success
            st.internetOk == false -> R.color.error
            else -> R.color.warning
        }
        tint(statusDot, statusColor)
        tvTopSub.text = when {
            !running -> if (cfg.enabled) "Belum berjalan" else "Dijeda"
            !cfg.enabled -> "Dijeda"
            st.internetOk == true -> "Terhubung · ${st.lastProbeLatencyMs} ms"
            st.internetOk == false -> "Terputus"
            else -> "Memeriksa koneksi…"
        }

        if (swEnabled.isChecked != active) {
            suppressSwitch = true
            swEnabled.isChecked = active
            suppressSwitch = false
        }

        when {
            !running -> {
                tvHeroStatus.text = "Belum berjalan"
                tint(heroDot, R.color.warning)
                tvHeroSub.text = if (cfg.enabled) "Tekan Jalankan Agent untuk memulai" else "Agent sedang dijeda"
            }
            !cfg.enabled -> {
                tvHeroStatus.text = "Dijeda"
                tint(heroDot, R.color.muted)
                tvHeroSub.text = "Aktifkan sakelar di kanan atas untuk melanjutkan"
            }
            st.internetOk == true -> {
                tvHeroStatus.text = "Terhubung"
                tint(heroDot, R.color.success)
                val host = st.lastProbeHost.ifBlank { cfg.hosts.firstOrNull() ?: "-" }
                tvHeroSub.text = if (cfg.techMode) "$host · ${st.lastProbeLatencyMs} ms · diperiksa ${timeAgo(st.lastProbeAt)}"
                else "${st.lastProbeLatencyMs} ms · diperiksa ${timeAgo(st.lastProbeAt)}"
            }
            st.internetOk == false -> {
                tvHeroStatus.text = "Terputus"
                tint(heroDot, R.color.error)
                val detail = st.lastProbeDetail.ifBlank { timeAgo(st.lastProbeAt) }
                tvHeroSub.text = if (cfg.techMode) "Gagal ${st.consecutiveFailures}/${cfg.failuresBeforeRefresh} · $detail"
                else "Sedang mencoba memulihkan koneksi"
            }
            else -> {
                tvHeroStatus.text = "Memeriksa…"
                tint(heroDot, R.color.warning)
                tvHeroSub.text = "Belum ada hasil pemeriksaan koneksi"
            }
        }

        chipPhase.text = phaseLabel(st.phase)
        chipPhase.visibility = if (running) View.VISIBLE else View.GONE
        chipRoot.text = when (st.rootAvailable) {
            true -> "Root aktif"
            false -> "Tanpa root"
            null -> "Cek akses root"
        }

        // One primary action at a time: Pulihkan Koneksi while running, Jalankan Agent when stopped.
        val btnRefresh = findViewById<com.google.android.material.button.MaterialButton>(R.id.btnRefresh)
        val btnStart = findViewById<com.google.android.material.button.MaterialButton>(R.id.btnStartService)
        val btnStop = findViewById<com.google.android.material.button.MaterialButton>(R.id.btnStopService)
        val refreshing = st.phase.equals("REFRESHING", ignoreCase = true)
        btnRefresh.isEnabled = !refreshing
        btnRefresh.text = if (refreshing) "Memulihkan…" else "Pulihkan Koneksi"
        setPrimary(btnRefresh, active && !refreshing)
        setPrimary(btnStart, !running)
        btnStart.visibility = if (running) View.GONE else View.VISIBLE
        btnStop.visibility = if (running) View.VISIBLE else View.GONE
        setPrimary(btnStop, false)

        when (st.tetheringOn) {
            true -> {
                tvTether.text = "Aktif"
                tvTether.setTextColor(color(R.color.success))
                tvTetherSub.text = "Perangkat terhubung"
            }
            false -> {
                tvTether.text = "Mati"
                tvTether.setTextColor(color(R.color.on_surface))
                tvTetherSub.text = "Belum tersambung"
            }
            null -> {
                tvTether.text = "—"
                tvTether.setTextColor(color(R.color.on_surface))
                tvTetherSub.text = "Belum diketahui"
            }
        }

        when (st.airplaneOn) {
            true -> {
                tvAirplane.text = "Berjalan"
                tvAirplane.setTextColor(color(R.color.warning))
                tvAirplaneSub.text = "Sedang memulihkan"
            }
            false -> {
                tvAirplane.text = "Mati"
                tvAirplane.setTextColor(color(R.color.on_surface))
                tvAirplaneSub.text = "Siap saat koneksi putus"
            }
            null -> {
                tvAirplane.text = "—"
                tvAirplane.setTextColor(color(R.color.on_surface))
                tvAirplaneSub.text = "Belum diketahui"
            }
        }

        if (st.batteryPct >= 0) {
            tvBattery.text = "${st.batteryPct}%"
            tvBattery.setTextColor(color(R.color.on_surface))
            val state = when (st.chargingPaused) {
                true -> "Cas dijeda"
                false -> if (st.batteryPlugged == false) "Tidak dicas" else "Dicas"
                null -> if (st.batteryPlugged == false) "Tidak dicas" else "Status cas —"
            }
            val temp = if (st.batteryTempTenthsC >= 0) " · ${st.batteryTempTenthsC / 10}°C" else ""
            tvBatterySub.text = state + temp
        } else {
            tvBattery.text = "—"
            tvBattery.setTextColor(color(R.color.on_surface))
            tvBatterySub.text = "Baterai belum terbaca"
        }

        when {
            st.adbEnabled == true && st.adbdRunning == true -> {
                tvAdb.text = "Aktif"
                tvAdb.setTextColor(color(R.color.success))
                tvAdbSub.text = if (st.adbTcpListening == true) "USB dan jaringan siap" else "Lewat USB"
            }
            st.adbEnabled == false -> {
                tvAdb.text = "Nonaktif"
                tvAdb.setTextColor(color(R.color.on_surface))
                tvAdbSub.text = "ADB tidak aktif"
            }
            else -> {
                tvAdb.text = "—"
                tvAdb.setTextColor(color(R.color.on_surface))
                tvAdbSub.text = if (st.rootAvailable == false) "Perlu akses root" else "Belum diketahui"
            }
        }

        tvLastRefresh.text = when {
            st.refreshCount == 0 -> "Belum pernah dipulihkan"
            st.lastRefreshOk == true -> "Berhasil · ${timeAgo(st.lastRefreshAt)}"
            st.lastRefreshOk == false -> "Gagal · ${timeAgo(st.lastRefreshAt)}"
            else -> timeAgo(st.lastRefreshAt)
        }
        if (cfg.techMode && st.refreshCount > 0) {
            tvLastRefresh.text = "${tvLastRefresh.text} · #${st.refreshCount} · ${triggerLabel(st.lastRefreshTrigger)}"
        }
        if (st.lastError.isBlank() || !cfg.techMode) {
            tvLastError.visibility = View.GONE
        } else {
            tvLastError.visibility = View.VISIBLE
            tvLastError.text = st.lastError
        }

        val hourly = Stats.hourly()
        val hasStats = Stats.refreshTotal > 0 || Stats.refreshOk > 0 || Stats.refreshFail > 0 ||
            Stats.outageTotal > 0 || Stats.rebootTotal > 0 || hourly.any { it.latencyAvgMs > 0 }
        cardStats.visibility = if (hasStats) View.VISIBLE else View.GONE
        boxStats.visibility = if (hasStats) View.VISIBLE else View.GONE
        tvStatsEmpty.visibility = View.GONE
        tvStatRefresh.text = "${Stats.refreshTotal}×"
        tvStatOk.text = "${Stats.refreshOk}×"
        tvStatFail.text = "${Stats.refreshFail}×"
        tvStatOutage.text = "${Stats.outageTotal}×"
        latencyChart.setData(hourly)

        val noNetwork = st.operatorName.isBlank() && st.networkType.isBlank()
        tvNetEmpty.visibility = if (noNetwork) View.VISIBLE else View.GONE
        boxNetContent.visibility = if (noNetwork) View.GONE else View.VISIBLE
        if (!noNetwork) {
            tvNet1.text = st.operatorName.ifBlank { "Operator belum terbaca" }
            tvNetType.text = networkLabel(st.networkType)
            tvNetBand.visibility = if (st.lteBand.isNotBlank()) View.VISIBLE else View.GONE
            tvNetBand.text = "Band ${st.lteBand}"
            tvNetSignal.text = signalLabel(st.signalLevel)
            val ipText = when {
                st.mobileIp.isBlank() -> "Alamat IP belum terbaca"
                st.ipChangedAt > 0 -> "Alamat IP ${st.mobileIp} · berubah ${timeAgo(st.ipChangedAt)}"
                else -> "Alamat IP ${st.mobileIp}"
            }
            val techNet = if (cfg.techMode) buildString {
                if (st.signalRsrp != Int.MIN_VALUE) append(" · RSRP ${st.signalRsrp} dBm")
                if (st.lteEarfcn != Int.MIN_VALUE) append(" · EARFCN ${st.lteEarfcn}")
            } else ""
            tvNet2.text = ipText + techNet
            tvNet3.text = if (st.tetherRxBytes < 0 || st.tetherTxBytes < 0) "Trafik Sharing USB belum tersedia"
            else "Trafik Sharing USB: masuk ${bytesLabel(st.tetherRxBytes)} · keluar ${bytesLabel(st.tetherTxBytes)}"
            if (st.dataUsageBytes < 0) {
                tvNet4.text = "—"
                progressData.visibility = View.GONE
            } else {
                if (cfg.dataQuotaMb > 0) {
                    val quotaBytes = cfg.dataQuotaMb.toLong() * 1024L * 1024L
                    val pct = if (quotaBytes > 0) ((st.dataUsageBytes * 100L + quotaBytes / 2) / quotaBytes).toInt() else 0
                    val usedMb = st.dataUsageBytes / (1024L * 1024L)
                    tvNet4.text = "${thousands(usedMb)} / ${thousands(cfg.dataQuotaMb.toLong())} MB ($pct%)"
                    progressData.visibility = View.VISIBLE
                    progressData.progress = pct.coerceIn(0, 100)
                } else {
                    tvNet4.text = bytesLabel(st.dataUsageBytes)
                    progressData.visibility = View.GONE
                }
            }
        }

        if (st.apnCount >= 0) {
            tvApnTitle.text = st.apnPreferredName.ifBlank { "APN utama belum dipilih" }
            val guard = when (st.apnGuardState) {
                "ok" -> "Pemulihan otomatis siap"
                "missing" -> "APN target belum aktif"
                "waiting" -> "Menunggu SIM"
                "error" -> "Pemulihan otomatis bermasalah"
                else -> "Pemulihan otomatis nonaktif"
            }
            tvApnSummary.text = "${st.apnCount} APN · $guard"
        } else {
            tvApnTitle.text = "APN belum terbaca"
            tvApnSummary.text = if (st.rootAvailable == false) "Perlu akses root untuk membaca APN" else "Ketuk kartu ini untuk membuka pengaturan APN"
        }

        // Pengaturan
        tvTgTokenValue.text = if (cfg.telegramBotToken.isBlank()) "Belum diatur" else "Terisi"
        tvTgTokenValue.setTextColor(color(if (cfg.telegramBotToken.isBlank()) R.color.muted else R.color.on_surface))
        tvTgChatValue.text = if (cfg.telegramChatId.isBlank()) "Belum diatur" else "Terisi"
        tvTgChatValue.setTextColor(color(if (cfg.telegramChatId.isBlank()) R.color.muted else R.color.on_surface))
        tvAiBaseValue.text = cfg.aiBaseUrl.trim().removePrefix("https://").removePrefix("http://").trimEnd('/').ifBlank { "Belum diatur" }
        tvAiKeyValue.text = if (cfg.aiApiKey.isBlank()) "Belum diatur" else "Terisi"
        tvAiKeyValue.setTextColor(color(if (cfg.aiApiKey.isBlank()) R.color.muted else R.color.on_surface))
        tvAiModelValue.text = cfg.aiModel.ifBlank { "Belum diatur" }
        tvApiTokenValue.text = if (cfg.httpApiToken.isBlank()) "Belum diatur" else "Terisi"
        if (swTechMode.isChecked != cfg.techMode) {
            suppressTech = true
            swTechMode.isChecked = cfg.techMode
            suppressTech = false
        }
        tvSetelanSub.text = if (cfg.techMode) "Mode Teknis aktif · detail lanjutan ditampilkan" else "Layanan, kredensial, dan preferensi aplikasi"
        boxJsonEditor.visibility = if (cfg.techMode) View.VISIBLE else View.GONE
        if (cfg.techMode && etJson.text.isNullOrBlank()) {
            etJson.setText(cfg.toJson().toString(2))
        }
        tvLogMaxBytesValue.text = formatSize(cfg.logMaxBytes)
        tvBootDelayValue.text = "${cfg.bootDelayMs / 1000} detik"
        tvSetelanVersion.text = "Modem Agent ${Updater.currentVersionName()}"
    }

    private fun formatSize(bytes: Long): String =
        if (bytes >= 1024L * 1024L) String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        else "${bytes / 1024L} KB"

    private fun refreshLogs() {
        val lines = AgentLog.tail(100)
        val tech = ConfigStore.get().techMode
        logAdapter.submit(lines, tech)
        tvLogInfo.text = if (tech) "${lines.size} baris terakhir · diperbarui otomatis"
        else "Aktivitas terbaru · diperbarui otomatis"
    }

    // --------------------------------------------------------------- actions

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun testInternet() {
        toast("Menguji koneksi…")
        Thread {
            val cfg = ConfigStore.get()
            val pr = NetworkProbe.probeAny(cfg.hosts, cfg.probeTimeoutMs)
            runOnUiThread {
                val msg = if (pr.ok) "Terhubung · ${pr.host} · ${pr.latencyMs} ms" else "Gagal terhubung · ${pr.detail}"
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun requestPerms() {
        val wanted = ArrayList<String>()
        wanted.add(Manifest.permission.RECEIVE_SMS)
        wanted.add(Manifest.permission.READ_PHONE_STATE)
        wanted.add(Manifest.permission.CALL_PHONE)
        if (android.os.Build.VERSION.SDK_INT < 29) wanted.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            toast("Semua izin sudah diberikan")
            return
        }
        requestPermissions(missing.toTypedArray(), 100)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100) {
            val granted = grantResults.count { it == PackageManager.PERMISSION_GRANTED }
            toast("Izin diberikan: $granted/${grantResults.size}")
        }
    }

    private fun exportLog() {
        val dir = logDir()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val dest = File(dir, "agent-export-$stamp.log")
        if (AgentLog.exportTo(dest)) {
            tvLogInfo.text = "Diekspor ke ${dest.absolutePath}"
            toast("Aktivitas diekspor")
        } else {
            tvLogInfo.text = "Gagal ekspor aktivitas ke ${dest.absolutePath}"
            toast("Gagal ekspor aktivitas")
        }
    }

    @SuppressLint("SdCardPath")
    private fun logDir(): File {
        val ext = File("/sdcard/ModemAgent")
        val usable = try {
            if (!ext.exists()) ext.mkdirs()
            ext.isDirectory && ext.canWrite()
        } catch (_: Throwable) {
            false
        }
        return if (usable) ext else File(filesDir, "ModemAgent").also { it.mkdirs() }
    }

    private fun timeAgo(epochMs: Long): String {
        if (epochMs <= 0) return "-"
        val d = System.currentTimeMillis() - epochMs
        return when {
            d < 60_000L -> "${d / 1000} detik lalu"
            d < 3_600_000L -> "${d / 60_000} menit lalu"
            d < 86_400_000L -> "${d / 3_600_000} jam lalu"
            else -> SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")).format(Date(epochMs))
        }
    }

    // --------------------------------------------------------------- log adapter

    private class LogAdapter(private val ctx: Context) : RecyclerView.Adapter<LogAdapter.VH>() {
        data class Item(val time: String, val level: String, val text: String)
        private data class Raw(
            val timeFull: String,
            val timeShort: String,
            val level: String,
            val tag: String,
            val msg: String
        )

        private val items = ArrayList<Item>()
        private var tech = false

        fun submit(lines: List<String>, techMode: Boolean) {
            tech = techMode
            items.clear()
            for (l in lines.reversed()) {
                val raw = parseRaw(l)
                if (tech) {
                    items.add(Item(raw.timeFull, raw.level, if (raw.tag.isEmpty()) raw.msg else "[${raw.tag}] ${raw.msg}"))
                } else {
                    val friendly = com.modemagent.core.LogFormatter.friendly(raw.tag, raw.msg) ?: continue
                    items.add(Item(raw.timeShort, raw.level, friendly))
                }
            }
            if (!tech && items.isEmpty()) items.add(Item("", "INFO", "Belum ada aktivitas tercatat."))
            notifyDataSetChanged()
        }

        private fun parseRaw(line: String): Raw {
            val parts = line.split(" | ", limit = 4)
            return if (parts.size == 4) {
                val stamp = parts[0].trim()
                val timeFull = stamp.substringAfter(' ', "").take(8)
                val timeShort = when {
                    stamp.length >= 16 -> "${stamp.substring(8, 10)}/${stamp.substring(5, 7)} ${stamp.substring(11, 16)}"
                    else -> timeFull
                }
                Raw(timeFull, timeShort, parts[1].trim(), parts[2].trim(), parts[3])
            } else {
                Raw("", "", "INFO", "", line)
            }
        }

        class VH(view: View) : RecyclerView.ViewHolder(view) {
            val dot: View = view.findViewById(R.id.logDot)
            val msg: TextView = view.findViewById(R.id.tvLogMsg)
            val time: TextView = view.findViewById(R.id.tvLogTime)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_log, parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val it = items[position]
            holder.time.text = it.time
            holder.msg.text = it.text
            holder.msg.typeface = if (tech) android.graphics.Typeface.MONOSPACE else android.graphics.Typeface.DEFAULT
            holder.msg.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, if (tech) 12f else 14f)
            val c = when (it.level) {
                "ERROR" -> R.color.error
                "WARN" -> R.color.warning
                "EVENT" -> R.color.primary
                else -> R.color.muted
            }
            holder.dot.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, c))
            holder.msg.setTextColor(ContextCompat.getColor(ctx, if (it.level == "ERROR") R.color.error else R.color.on_surface))
        }
    }
}
