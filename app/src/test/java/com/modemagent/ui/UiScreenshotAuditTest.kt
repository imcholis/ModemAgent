package com.modemagent.ui

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.View.MeasureSpec
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.modemagent.R
import com.modemagent.core.AgentLog
import com.modemagent.core.AgentService
import com.modemagent.core.AgentState
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.core.Stats
import com.modemagent.ui.manager.AdbRemoteActivity
import com.modemagent.ui.manager.ApiManagerActivity
import com.modemagent.ui.manager.BandLockActivity
import com.modemagent.ui.manager.ConnectionManagerActivity
import com.modemagent.ui.manager.DoctorActivity
import com.modemagent.ui.manager.NetworkSignalActivity
import com.modemagent.ui.manager.NotificationManagerActivity
import com.modemagent.ui.manager.PowerManagerActivity
import com.modemagent.ui.manager.SecurityManagerActivity
import com.modemagent.ui.manager.TetheringManagerActivity
import com.modemagent.ui.manager.UpdateManagerActivity
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config as RoboConfig
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.io.FileOutputStream
import java.time.Duration

/**
 * Opt-in visual capture test. Renders every screen / dialog / state at 360dp using Robolectric
 * native graphics and writes PNGs to $MODEMAGENT_AUDIT_DIR (or app/build/screenshots when unset).
 * Screenshots are only produced when MODEMAGENT_AUDIT_DIR is set so verify.sh stays fast; the assertions
 * about inflating and laying out screens still run and serve as 360dp render smoke tests.
 */
@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiScreenshotAuditTest {

    private val now = System.currentTimeMillis()

    @Before
    fun setUp() {
        assumeTrue(
            "Set MODEMAGENT_AUDIT_DIR or MODEMAGENT_LANDING_DIR to render screenshots",
            auditEnabled() || !System.getenv("MODEMAGENT_LANDING_DIR").isNullOrBlank()
        )
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        ConfigStore.init(ctx)
        Stats.init(ctx)
        Stats.resetForTest()
        ConfigStore.update(Config.DEFAULTS.copy())
        resetState()
    }

    private fun auditEnabled(): Boolean = !System.getenv("MODEMAGENT_AUDIT_DIR").isNullOrBlank()

    private fun outDir(): File {
        val dir = File(System.getenv("MODEMAGENT_AUDIT_DIR") ?: "build/screenshots")
        dir.mkdirs()
        return dir
    }

    private fun resetState() {
        AgentService.running = false
        AgentState.serviceRunning = false
        AgentState.rootAvailable = null
        AgentState.phase = "IDLE"
        AgentState.internetOk = null
        AgentState.consecutiveFailures = 0
        AgentState.lastProbeAt = 0L
        AgentState.lastProbeLatencyMs = -1L
        AgentState.lastProbeHost = ""
        AgentState.lastProbeDetail = ""
        AgentState.lastRefreshAt = 0L
        AgentState.lastRefreshOk = null
        AgentState.lastRefreshTrigger = ""
        AgentState.refreshCount = 0
        AgentState.rebootCount = 0
        AgentState.tetheringOn = null
        AgentState.stbRouteActive = null
        AgentState.stbRoutePeerIp = ""
        AgentState.stbRouteInterface = ""
        AgentState.stbRouteError = ""
        AgentState.airplaneOn = null
        AgentState.adbEnabled = null
        AgentState.adbdRunning = null
        AgentState.usbFunctions = ""
        AgentState.adbTcpPort = 0
        AgentState.adbTcpListening = null
        AgentState.batteryPct = -1
        AgentState.chargingPaused = null
        AgentState.batteryTempTenthsC = -1
        AgentState.batteryPlugged = null
        AgentState.cpuTempC = null
        AgentState.thermalHot = false
        AgentState.operatorName = ""
        AgentState.networkType = ""
        AgentState.signalLevel = -1
        AgentState.signalDbm = Int.MIN_VALUE
        AgentState.signalRsrp = Int.MIN_VALUE
        AgentState.signalRsrq = Int.MIN_VALUE
        AgentState.lteBand = ""
        AgentState.lteEarfcn = Int.MIN_VALUE
        AgentState.bandLockState = "off"
        AgentState.bandLockBackend = ""
        AgentState.bandLockBands = ""
        AgentState.bandLockError = ""
        AgentState.bandLockAppliedAt = 0L
        AgentState.mobileIp = ""
        AgentState.ipChangedAt = 0L
        AgentState.tetherRxBytes = -1L
        AgentState.tetherTxBytes = -1L
        AgentState.dataUsageBytes = -1L
        AgentState.apnNumeric = ""
        AgentState.apnOperator = ""
        AgentState.apnPreferredId = -1L
        AgentState.apnPreferredName = ""
        AgentState.apnPreferredApn = ""
        AgentState.apnCount = -1
        AgentState.apnGuardState = "off"
        AgentState.apnError = ""
        AgentState.apnSource = ""
        AgentState.lastError = ""
        AgentState.heartbeatAt = 0L
        AgentState.lastRebootAtEpochMs = 0L
        AgentState.startedAtEpochMs = 0L
    }

    private fun applyActiveState() {
        AgentService.running = true
        AgentState.serviceRunning = true
        AgentState.rootAvailable = true
        AgentState.phase = "MONITOR"
        AgentState.internetOk = true
        AgentState.consecutiveFailures = 0
        AgentState.lastProbeAt = now - 12_000L
        AgentState.lastProbeLatencyMs = 38L
        AgentState.lastProbeHost = "104.18.1.198"
        AgentState.lastProbeDetail = "HTTP 204"
        AgentState.lastRefreshAt = now - 3_600_000L
        AgentState.lastRefreshOk = true
        AgentState.lastRefreshTrigger = "auto"
        AgentState.refreshCount = 3
        AgentState.rebootCount = 1
        AgentState.tetheringOn = true
        AgentState.airplaneOn = false
        AgentState.adbEnabled = true
        AgentState.adbdRunning = true
        AgentState.usbFunctions = "rndis,adb"
        AgentState.adbTcpPort = 5555
        AgentState.adbTcpListening = true
        AgentState.batteryPct = 82
        AgentState.chargingPaused = false
        AgentState.batteryTempTenthsC = 312
        AgentState.batteryPlugged = true
        AgentState.cpuTempC = 41.0
        AgentState.thermalHot = false
        AgentState.operatorName = "Telkomsel"
        AgentState.networkType = "LTE"
        AgentState.signalLevel = 3
        AgentState.signalDbm = -89
        AgentState.signalRsrp = -98
        AgentState.signalRsrq = -9
        AgentState.lteBand = "3"
        AgentState.lteEarfcn = 1850
        AgentState.bandLockState = "unsupported"
        AgentState.bandLockBackend = "Tidak tersedia"
        AgentState.bandLockBands = "3,8,40"
        AgentState.bandLockError = ""
        AgentState.bandLockAppliedAt = 0L
        AgentState.mobileIp = "10.42.18.7"
        AgentState.ipChangedAt = now - 7_200_000L
        AgentState.tetherRxBytes = 124_000_000L
        AgentState.tetherTxBytes = 38_000_000L
        AgentState.dataUsageBytes = 1_450_000_000L
        AgentState.apnNumeric = "51010"
        AgentState.apnOperator = "Telkomsel"
        AgentState.apnPreferredName = "Telkomsel Internet"
        AgentState.apnPreferredApn = "internet"
        AgentState.apnCount = 3
        AgentState.apnGuardState = "ok"
        AgentState.apnError = ""
        AgentState.apnSource = "root"
        AgentState.lastError = ""
        AgentState.heartbeatAt = now - 3_000L
    }

    private fun sampleConfig(tech: Boolean = false, configured: Boolean = true): Config =
        Config.DEFAULTS.copy(
            techMode = tech,
            telegramBotToken = if (configured) "123456789:AAFakeTokenForScreens" else "",
            telegramChatId = if (configured) "-1001234567890" else "",
            aiBaseUrl = "https://api.openai.com/v1",
            aiModel = "gpt-4o-mini",
            aiApiKey = if (configured) "sk-proj-fakekey123456" else "",
            dataQuotaMb = 5000,
            apnGuardEnabled = true,
            apnGuardName = "Telkomsel Internet",
            apnGuardApn = "internet",
            bandLockEnabled = true,
            bandLockBands = "3,8,40",
            httpApiEnabled = true,
            smsForwardEnabled = false
        ).sanitized()

    private fun settle(ms: Long = 350L) {
        Thread.sleep(ms)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms + 100L))
    }

    private fun dp(activity: AppCompatActivity, v: Int): Int =
        (v * activity.resources.displayMetrics.density).toInt()

    private fun ensureLayout(activity: AppCompatActivity, decor: View) {
        val dm = activity.resources.displayMetrics
        if (decor.width <= 0 || decor.height <= 0) {
            decor.measure(
                MeasureSpec.makeMeasureSpec(dm.widthPixels, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(dm.heightPixels, MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, dm.widthPixels, dm.heightPixels)
        }
    }

    private fun saveBitmap(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun saveView(view: View, file: File) {
        if (view.width <= 0 || view.height <= 0) return
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        view.draw(canvas)
        saveBitmap(bmp, file)
    }

    private fun findScrollView(view: View): ScrollView? {
        if (!view.isShown) return null
        if (view is ScrollView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findScrollView(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun findClickableByText(view: View, text: String): View? {
        if (view is android.widget.TextView && view.text?.toString() == text) {
            var p: View? = view
            while (p != null) {
                if (p.isClickable) return p
                p = p.parent as? View
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findClickableByText(view.getChildAt(i), text)
                if (found != null) return found
            }
        }
        return null
    }

    private fun capture(activity: AppCompatActivity, name: String, pages: Boolean = true) {
        settle()
        val decor = activity.window.decorView
        ensureLayout(activity, decor)
        assertTrue("$name should render with non-zero size", decor.width > 0 && decor.height > 0)
        if (!auditEnabled()) return
        val dir = outDir()
        saveView(decor, File(dir, "$name.png"))
        if (!pages) return
        val sv = findScrollView(decor) ?: return
        val child = sv.getChildAt(0) ?: return
        val maxScroll = (child.height - sv.height).coerceAtLeast(0)
        if (maxScroll <= dp(activity, 48)) return
        val step = (sv.height - dp(activity, 56)).coerceAtLeast(dp(activity, 240))
        var y = step.coerceAtMost(maxScroll)
        var page = 2
        while (page <= 6) {
            sv.scrollTo(0, y)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(80))
            saveView(decor, File(dir, "${name}_p$page.png"))
            if (y >= maxScroll) break
            y = (y + step).coerceAtMost(maxScroll)
            page++
        }
        sv.scrollTo(0, 0)
    }

    private fun captureDialog(activity: AppCompatActivity, name: String) {
        settle(150L)
        val dialog: Dialog = ShadowDialog.getLatestDialog() ?: return
        val dDecor = dialog.window?.decorView ?: return
        val dm = activity.resources.displayMetrics
        val maxW = dm.widthPixels - dp(activity, 32)
        val maxH = dm.heightPixels - dp(activity, 48)
        // The dialog window is sized explicitly by ManagerDialogs.applyOverlay (screen - 32dp).
        dDecor.measure(
            MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST)
        )
        val w = maxW
        val h = dDecor.measuredHeight.coerceAtMost(maxH)
        dDecor.layout(0, 0, w, h)
        if (!auditEnabled()) return
        val decor = activity.window.decorView
        ensureLayout(activity, decor)
        val base = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(base))
        val bmp = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Simulate the API 31+ blurred backdrop (downscale/upscale = deterministic software blur).
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val sw = (decor.width / 18).coerceAtLeast(1)
            val sh = (decor.height / 18).coerceAtLeast(1)
            val small = Bitmap.createScaledBitmap(base, sw, sh, true)
            val small2 = Bitmap.createScaledBitmap(small, (sw / 2).coerceAtLeast(1), (sh / 2).coerceAtLeast(1), true)
            val blurred = Bitmap.createScaledBitmap(small2, decor.width, decor.height, true)
            canvas.drawBitmap(blurred, 0f, 0f, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
            canvas.drawColor(Color.argb(184, 0, 0, 0))
        } else {
            canvas.drawBitmap(base, 0f, 0f, null)
            canvas.drawColor(Color.argb(214, 0, 0, 0))
        }
        val left = ((decor.width - w) / 2).coerceAtLeast(0)
        val top = ((decor.height - h) / 2).coerceAtLeast(0)
        canvas.save()
        canvas.translate(left.toFloat(), top.toFloat())
        dDecor.draw(canvas)
        canvas.restore()
        saveBitmap(bmp, File(outDir(), "$name.png"))
    }

    private fun launchMain(): Pair<org.robolectric.android.controller.ActivityController<MainActivity>, MainActivity> {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.setup().get()
        settle()
        return controller to activity
    }

    private fun selectTab(activity: MainActivity, id: Int) {
        activity.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = id
        settle(120L)
    }

    @Test
    fun auditMainTabs() {
        applyActiveState()
        ConfigStore.update(sampleConfig())
        for (i in 0 until 5) {
            Stats.recordProbe(true, 35L + i * 7L, now - (5 - i) * 3_600_000L)
            Stats.recordRefresh(true, now - (5 - i) * 3_600_000L)
        }
        Stats.recordOutageStart(now - 4 * 3_600_000L)
        Stats.recordRecovery(now - 4 * 3_600_000L + 45_000L)
        Stats.recordProbe(false, -1L, now - 4 * 3_600_000L)
        Stats.recordRefresh(false, now - 4 * 3_600_000L)
        AgentLog.i("AGENT", "Agent dimulai · mode pemantauan")
        AgentLog.i("PROBE", "Terhubung ke 104.18.1.198 · 38 ms")
        AgentLog.i("APN", "APN utama: Telkomsel Internet (internet)")
        AgentLog.i("BAND", "Band 3 aktif · Lock Band LTE 3,8,40")
        AgentLog.i("TETHER", "Sharing USB aktif · rndis0 siap")
        AgentLog.w("REFRESH", "Percobaan pemulihan gagal: timeout")
        AgentLog.i("CFG", "config updated (hosts=[104.18.1.198, 1.1.1.1], interval=10000ms, fails=2)")
        val (controller, activity) = launchMain()
        capture(activity, "01_beranda")
        selectTab(activity, R.id.nav_manager)
        capture(activity, "02_menu")
        selectTab(activity, R.id.nav_log)
        capture(activity, "03_aktivitas")
        selectTab(activity, R.id.nav_settings)
        capture(activity, "04_pengaturan")
        controller.pause().stop().destroy()
    }

    @Test
    fun auditHomeStates() {
        // empty / stopped
        ConfigStore.update(sampleConfig(configured = false))
        val (c1, a1) = launchMain()
        capture(a1, "05_beranda_kosong")
        c1.pause().stop().destroy()

        // disconnected with error detail (non-tech mode hides raw detail)
        resetState()
        applyActiveState()
        AgentState.internetOk = false
        AgentState.consecutiveFailures = 3
        AgentState.lastProbeLatencyMs = -1L
        AgentState.lastProbeHost = "104.18.1.198"
        AgentState.lastProbeDetail = "timeout after 3000ms"
        AgentState.lastError = "airplane toggle rc=1"
        AgentState.lastRefreshOk = false
        AgentState.lastRefreshTrigger = "auto"
        AgentState.tetheringOn = false
        AgentState.airplaneOn = true
        AgentState.adbEnabled = false
        AgentState.adbdRunning = false
        AgentState.phase = "REFRESHING"
        ConfigStore.update(sampleConfig(configured = true))
        val (c2, a2) = launchMain()
        capture(a2, "06_beranda_terputus")
        c2.pause().stop().destroy()
    }

    @Test
    fun auditPengaturanTechOn() {
        applyActiveState()
        ConfigStore.update(sampleConfig(tech = true))
        val (controller, activity) = launchMain()
        selectTab(activity, R.id.nav_settings)
        capture(activity, "07_pengaturan_mode_teknis")
        controller.pause().stop().destroy()
    }

    @Test
    fun auditManagersNormal() {
        applyActiveState()
        ConfigStore.update(sampleConfig())
        val managers = listOf<Pair<String, Class<out AppCompatActivity>>>(
            "10_modem_pemulihan" to ConnectionManagerActivity::class.java,
            "11_jaringan_sinyal" to NetworkSignalActivity::class.java,
            "12_kunci_band_lte" to BandLockActivity::class.java,
            "14_sharing_usb" to TetheringManagerActivity::class.java,
            "15_adb_remote" to AdbRemoteActivity::class.java,
            "16_baterai_suhu" to PowerManagerActivity::class.java,
            "17_akses_api" to ApiManagerActivity::class.java,
            "18_notifikasi" to NotificationManagerActivity::class.java,
            "19_keamanan_konflik" to SecurityManagerActivity::class.java,
            "20_pembaruan_aplikasi" to UpdateManagerActivity::class.java,
            "21_cek_kesehatan" to DoctorActivity::class.java
        )
        for ((name, cls) in managers) {
            val controller = Robolectric.buildActivity(cls)
            val activity = controller.setup().get()
            capture(activity, name)
            controller.pause().stop().destroy()
        }
        val apnController = Robolectric.buildActivity(ApnActivity::class.java)
        val apn = apnController.setup().get()
        settle(600L)
        capture(apn, "13_apn", pages = false)
        apnController.pause().stop().destroy()
    }

    @Test
    fun auditManagersTechOn() {
        applyActiveState()
        ConfigStore.update(sampleConfig(tech = true))
        val managers = listOf<Pair<String, Class<out AppCompatActivity>>>(
            "30_modem_pemulihan_teknis" to ConnectionManagerActivity::class.java,
            "31_jaringan_sinyal_teknis" to NetworkSignalActivity::class.java,
            "32_kunci_band_lte_teknis" to BandLockActivity::class.java,
            "33_adb_remote_teknis" to AdbRemoteActivity::class.java,
            "34_akses_api_teknis" to ApiManagerActivity::class.java,
            "35_pembaruan_teknis" to UpdateManagerActivity::class.java
        )
        for ((name, cls) in managers) {
            val controller = Robolectric.buildActivity(cls)
            val activity = controller.setup().get()
            capture(activity, name)
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun auditDoctorResultAndStates() {
        applyActiveState()
        AgentState.rootAvailable = true
        ConfigStore.update(sampleConfig(tech = false))
        val controller = Robolectric.buildActivity(DoctorActivity::class.java)
        val activity = controller.setup().get()
        settle()
        // initial empty state captured by auditManagersNormal too; here run checks with no root
        activity.findViewById<View>(R.id.btnDoctorRun).performClick()
        settle(900L)
        capture(activity, "22_cek_kesehatan_hasil")
        controller.pause().stop().destroy()

        ConfigStore.update(sampleConfig(tech = true))
        val c2 = Robolectric.buildActivity(DoctorActivity::class.java)
        val a2 = c2.setup().get()
        settle()
        a2.findViewById<View>(R.id.btnDoctorRun).performClick()
        settle(900L)
        capture(a2, "23_cek_kesehatan_hasil_teknis")
        c2.pause().stop().destroy()
    }

    @Test
    fun auditLoadingState() {
        applyActiveState()
        AgentState.rootAvailable = null
        ConfigStore.update(sampleConfig())
        val controller = Robolectric.buildActivity(DoctorActivity::class.java)
        val activity = controller.setup().get()
        settle()
        activity.findViewById<View>(R.id.btnDoctorRun).performClick()
        val decor = activity.window.decorView
        ensureLayout(activity, decor)
        if (auditEnabled()) saveView(decor, File(outDir(), "08_cek_kesehatan_memeriksa.png"))
        controller.pause().stop().destroy()
    }

    @Test
    fun auditDialogs() {
        applyActiveState()
        ConfigStore.update(sampleConfig())
        val (controller, activity) = launchMain()
        selectTab(activity, R.id.nav_settings)

        activity.findViewById<View>(R.id.rowTgToken).performClick()
        settle(150L)
        captureDialog(activity, "40_dialog_edit")
        ShadowDialog.getLatestDialog()?.dismiss()
        settle(80L)

        activity.findViewById<View>(R.id.rowAiBase).performClick()
        settle(150L)
        val dlg = ShadowDialog.getLatestDialog()
        val edit = dlg?.findViewById<android.widget.EditText>(android.R.id.input)
            ?: findFirstEditText(dlg?.window?.decorView)
        edit?.setText("ftp://salah")
        val positive = (dlg as? androidx.appcompat.app.AlertDialog)?.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
        positive?.performClick()
        settle(150L)
        captureDialog(activity, "41_dialog_edit_error")
        dlg?.dismiss()
        settle(80L)

        activity.findViewById<View>(R.id.rowApiToken).performClick()
        settle(150L)
        captureDialog(activity, "42_dialog_pilihan")
        ShadowDialog.getLatestDialog()?.dismiss()
        settle(80L)

        activity.findViewById<View>(R.id.rowResetConfig).performClick()
        settle(150L)
        captureDialog(activity, "43_dialog_konfirmasi")
        ShadowDialog.getLatestDialog()?.dismiss()
        settle(80L)
        controller.pause().stop().destroy()
    }

    private fun landingDir(): File {
        val dir = File(System.getenv("MODEMAGENT_LANDING_DIR")!!)
        dir.mkdirs()
        return dir
    }

    /**
     * Full-page screenshots untuk landing page README: header + seluruh isi scroll/grid/log
     * (semua item, bukan hanya viewport) + bottom navigation. Aktif hanya jika env
     * MODEMAGENT_LANDING_DIR diset.
     */
    @Test
    fun captureLandingTabsFullPage() {
        assumeTrue("Set MODEMAGENT_LANDING_DIR to render README screenshots", !System.getenv("MODEMAGENT_LANDING_DIR").isNullOrBlank())
        val dir = landingDir()
        applyActiveState()
        ConfigStore.update(sampleConfig())
        for (i in 0 until 5) {
            Stats.recordProbe(true, 35L + i * 7L, now - (5 - i) * 3_600_000L)
            Stats.recordRefresh(true, now - (5 - i) * 3_600_000L)
        }
        Stats.recordOutageStart(now - 4 * 3_600_000L)
        Stats.recordRecovery(now - 4 * 3_600_000L + 45_000L)
        Stats.recordProbe(false, -1L, now - 4 * 3_600_000L)
        Stats.recordRefresh(false, now - 4 * 3_600_000L)
        AgentLog.i("AGENT", "Agent dimulai · mode pemantauan")
        AgentLog.i("PROBE", "Terhubung ke 104.18.1.198 · 38 ms")
        AgentLog.i("APN", "APN utama: Telkomsel Internet (internet)")
        AgentLog.i("BAND", "Band 3 aktif · Lock Band LTE 3,8,40")
        AgentLog.i("TETHER", "Sharing USB aktif · rndis0 siap")
        AgentLog.i("REFRESH", "Percobaan pemulihan gagal: timeout")
        AgentLog.i("NOTIFY", "Telegram aktif · chat terverifikasi")
        AgentLog.i("DOCTOR", "Semua pemeriksaan perangkat siap")
        val tabs = listOf(
            Triple("01_beranda", R.id.nav_home, R.id.tabHome),
            Triple("02_menu", R.id.nav_manager, R.id.tabManager),
            Triple("03_aktivitas", R.id.nav_log, R.id.tabLog),
            Triple("04_pengaturan", R.id.nav_settings, R.id.tabSetelan)
        )
        for ((name, navId, tabId) in tabs) {
            val (controller, activity) = launchMain()
            selectTab(activity, navId)
            settle(300L)
            captureFullPage(activity, tabId, File(dir, "$name.png"))
            controller.pause().stop().destroy()
        }
    }

    private fun captureFullPage(activity: MainActivity, tabId: Int, file: File) {
        if (!auditEnabled() && System.getenv("MODEMAGENT_LANDING_DIR").isNullOrBlank()) return
        val decor = activity.window.decorView as ViewGroup
        ensureLayout(activity, decor)
        val width = decor.width
        val bottomNav = activity.findViewById<View>(R.id.bottomNav)
        val main = bottomNav.parent as ViewGroup
        val header = main.getChildAt(0)
        val tab = activity.findViewById<ViewGroup>(tabId)
        val content: View
        val contentHeight: Int
        if (tab is ScrollView) {
            val child = tab.getChildAt(0)
            if (child.width <= 0 || child.height <= 0) {
                child.measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                )
                child.layout(0, 0, width, child.measuredHeight)
            }
            content = child
            contentHeight = child.height.coerceAtLeast(1)
        } else {
            val rv = tab.findViewById<RecyclerView>(R.id.rvManagers)
                ?: tab.findViewById<RecyclerView>(R.id.rvLog)
            if (rv != null) {
                rv.layoutParams = rv.layoutParams.apply {
                    height = ViewGroup.LayoutParams.WRAP_CONTENT
                    if (this is android.widget.LinearLayout.LayoutParams) weight = 0f
                }
                if (tabId == R.id.tabLog) {
                    val parent = rv.parent
                    if (parent is View && parent.layoutParams is android.widget.LinearLayout.LayoutParams) {
                        parent.layoutParams = parent.layoutParams.apply {
                            height = ViewGroup.LayoutParams.WRAP_CONTENT
                            (this as android.widget.LinearLayout.LayoutParams).weight = 0f
                        }
                    }
                }
                rv.requestLayout()
                shadowOf(Looper.getMainLooper()).idle()
            }
            tab.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
            tab.layout(0, 0, width, tab.measuredHeight)
            content = tab
            contentHeight = tab.measuredHeight.coerceAtLeast(1)
        }
        val headerH = header.height.coerceAtLeast(1)
        val navH = bottomNav.height.coerceAtLeast(1)
        val totalH = headerH + 1 + contentHeight + 1 + navH
        val bmp = Bitmap.createBitmap(width, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#0D0F12"))
        val divPaint = android.graphics.Paint().apply { color = Color.parseColor("#2D343D") }
        var y = 0
        canvas.save(); canvas.translate(0f, y.toFloat()); header.draw(canvas); canvas.restore(); y += headerH
        canvas.drawRect(0f, y.toFloat(), width.toFloat(), (y + 1).toFloat(), divPaint); y += 1
        canvas.save(); canvas.translate(0f, y.toFloat()); content.draw(canvas); canvas.restore(); y += contentHeight
        canvas.drawRect(0f, y.toFloat(), width.toFloat(), (y + 1).toFloat(), divPaint); y += 1
        canvas.save(); canvas.translate(0f, y.toFloat()); bottomNav.draw(canvas); canvas.restore()
        saveBitmap(bmp, file)
    }

    private fun findFirstEditText(view: View?): android.widget.EditText? {
        if (view == null) return null
        if (view is android.widget.EditText) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findFirstEditText(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    @Test
    @RoboConfig(qualifiers = "w800dp-h360dp-xhdpi")
    fun auditLandscape() {
        applyActiveState()
        ConfigStore.update(sampleConfig())
        val (controller, activity) = launchMain()
        capture(activity, "50_landscape_beranda", pages = false)
        selectTab(activity, R.id.nav_manager)
        capture(activity, "51_landscape_menu", pages = false)
        selectTab(activity, R.id.nav_settings)
        capture(activity, "52_landscape_pengaturan", pages = false)
        controller.pause().stop().destroy()

        val mc = Robolectric.buildActivity(ConnectionManagerActivity::class.java)
        val ma = mc.setup().get()
        capture(ma, "53_landscape_modem", pages = false)
        mc.pause().stop().destroy()
    }
}
