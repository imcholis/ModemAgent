package com.modemagent.ui.manager

import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.modemagent.R
import com.modemagent.core.Check
import com.modemagent.core.Doctor
import com.modemagent.core.DeviceReadiness
import com.modemagent.sys.DeviceProvisioner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Halaman Cek Kesehatan Perangkat (Doctor), dengan label awam dan detail teknis opsional. */
class DoctorActivity : BaseManagerActivity() {
    private var checks: List<Check> = emptyList()
    private var summaryText = "Belum dijalankan"
    private lateinit var resultBox: LinearLayout
    private var runBtn: MaterialButton? = null
    private var ran = false
    private var ticks = 0
    private var batteryIgnoring = false
    private var runtimeOk = false
    private var runtimeText = "Belum diperiksa"
    private var canWrite = false
    private var appopsOk = false
    private var launcherInstalled = false
    private var unknownOk = false
    private var dataSaverText = "Belum diperiksa"
    private var btnRootFix: MaterialButton? = null
    private var btnLauncher: MaterialButton? = null

    override fun title(): String = "Cek Kesehatan Perangkat"

    override fun subtitle(): String = summaryText

    override fun onResume() {
        super.onResume()
        refreshReadiness()
    }

    override fun onRootKnown(root: Boolean) {
        refreshReadiness()
    }

    override fun refreshLive() {
        ticks++
        if (ticks >= 5) {
            ticks = 0
            refreshReadiness()
        }
    }

    private fun refreshReadiness() {
        batteryIgnoring = DeviceProvisioner.isIgnoringBatteryOptimizations(this)
        val rt = DeviceProvisioner.runtimePermissionStatus(this)
        runtimeOk = rt.values.all { it }
        runtimeText = DeviceReadiness.runtimeSummary(rt)
        canWrite = DeviceProvisioner.canWriteSettings(this)
        appopsOk = DeviceProvisioner.writeSettingsAppOpAllowed(this)
        launcherInstalled = DeviceProvisioner.serviceLauncherInstalled()
        unknownOk = DeviceProvisioner.unknownSourcesAllowed(this)
        dataSaverText = DeviceProvisioner.dataSaverLabel(this)
        val root = rootAvailable == true
        btnRootFix?.isEnabled = root
        btnLauncher?.isEnabled = root && !launcherInstalled
    }

    private fun readinessSummary(): String = DeviceReadiness.buildReadiness(
        DeviceReadiness.ReadinessInput(
            batteryWhitelisted = batteryIgnoring, runtimeOk = runtimeOk,
            writeSecureOk = canWrite, appopsOk = appopsOk, serviceLauncherOk = launcherInstalled,
            unknownSourcesOk = unknownOk, dataSaverRestricted = DeviceProvisioner.dataSaverRestricted(this)
        )
    ).summary

    private fun rootStatusText(): String = when (rootAvailable) {
        true -> "Tersedia"
        false -> "Tidak tersedia — tombol root dinonaktifkan, gunakan langkah ADB"
        else -> "Memeriksa akses root…"
    }

    private fun buildReadinessCard() {
        refreshReadiness()
        val card = card("Kesiapan Perangkat", "Status izin dan layanan untuk perangkat target (Android 7.1, Magisk).")
        detailRow(card, "Optimasi baterai") {
            if (batteryIgnoring) "Aktif" else "Nonaktif — bisa dibatasi"
        }
        infoRow(card, "Izin aplikasi") { runtimeText }
        detailRow(card, "Izin sistem tulis") {
            if (techMode()) "Izin tulis: ${if (canWrite) "siap" else "belum"} · appops: ${if (appopsOk) "diizinkan" else "ditolak"}"
            else if (canWrite && appopsOk) "Siap" else "Belum aktif"
        }
        detailRow(card, "Launcher boot") {
            if (launcherInstalled) "Terpasang & executable"
            else if (techMode()) "Belum terpasang di service.d"
            else "Belum terpasang"
        }
        detailRow(card, "Izin pasang aplikasi") {
            if (unknownOk) "Diizinkan" else "Belum diizinkan"
        }
        detailRow(card, "Penghemat data") {
            if (DeviceProvisioner.dataSaverRestricted(this)) "Aktif — membatasi"
            else if (dataSaverText == "Nonaktif") "Nonaktif — tidak membatasi" else dataSaverText
        }
        infoRow(card, "Akses root") { rootStatusText() }
        infoRow(card, "Ringkasan") { readinessSummary() }
        val row1 = addButtonRow(
            card,
            listOf(
                Triple("Optimasi Baterai", false) {
                    if (!DeviceProvisioner.openBatteryWhitelist(this)) {
                        toast("Buka Pengaturan › Baterai › Optimasi baterai")
                    }
                },
                Triple("Aktifkan via Root", false) { grantViaRoot() }
            )
        )
        btnRootFix = row1.getOrNull(1)
        btnRootFix?.isEnabled = false
        val row2 = addButtonRow(
            card,
            listOf(
                Triple("Pasang Launcher", false) { installLauncher() },
                Triple("Buka Izin", false) {
                    if (!DeviceProvisioner.openUnknownSourcesSettings(this)) {
                        toast("Buka Pengaturan › Keamanan › Sumber tidak dikenal")
                    }
                }
            )
        )
        btnLauncher = row2.getOrNull(0)
        btnLauncher?.isEnabled = false
        addButton(card, "Minta Izin Aplikasi", primary = false) {
            val perms = DeviceReadiness.RUNTIME_PERMISSIONS.map { it.name }.toTypedArray()
            requestPermissions(perms, 202)
        }
        refreshReadiness()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshReadiness()
    }

    private fun grantViaRoot() {
        if (!requireRoot()) return
        runTask(label = "Mengaktifkan izin via root…", block = {
            DeviceProvisioner.grantPrivilegedViaRoot(this)
        }, onDone = { ok ->
            toast(if (ok) "Izin khusus diaktifkan" else "Sebagian izin gagal — periksa langkah ADB di Mode Teknis")
            refreshReadiness()
        })
    }

    private fun installLauncher() {
        if (!requireRoot()) return
        runTask(label = "Memasang launcher boot…", block = {
            DeviceProvisioner.installServiceLauncher(this)
        }, onDone = { ok ->
            toast(if (ok) "Launcher service.d terpasang" else "Gagal memasang launcher — periksa akses root")
            refreshReadiness()
        })
    }

    override fun buildContent() {
        buildReadinessCard()
        val top = card("Pemeriksaan Perangkat", "Memeriksa kesiapan perangkat, izin, jaringan, dan fitur agent.")
        val btn = addButton(top, "Jalankan Pemeriksaan", primary = true) { runDoctor() }
        btn.id = R.id.btnDoctorRun
        runBtn = btn
        val result = card("Hasil Pemeriksaan")
        resultBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            id = R.id.doctorResultList
        }
        result.addView(
            resultBox,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        )
        resultBox.addView(TextView(this).apply {
            text = "Belum ada hasil. Tekan Jalankan Pemeriksaan untuk memeriksa kesiapan perangkat."
            setTextColor(color(R.color.muted))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
            setLineSpacing(dp(2).toFloat(), 1.15f)
            setPadding(0, dp(8), 0, dp(8))
        })
    }

    private fun setRunBusy(busy: Boolean) {
        val b = runBtn ?: return
        b.isEnabled = !busy
        b.text = if (busy) "Memeriksa…" else if (ran) "Periksa Ulang" else "Jalankan Pemeriksaan"
        if (busy) {
            b.backgroundTintList = android.content.res.ColorStateList.valueOf(color(R.color.surface_variant))
            b.setTextColor(color(R.color.muted))
            b.strokeColor = android.content.res.ColorStateList.valueOf(color(R.color.outline))
            b.strokeWidth = dp(1)
        } else {
            b.backgroundTintList = android.content.res.ColorStateList.valueOf(color(R.color.primary_dark))
            b.setTextColor(color(R.color.on_primary))
            b.strokeWidth = 0
        }
    }

    private fun runDoctor() {
        summaryText = "Memproses…"
        toolbar.subtitle = summaryText
        setRunBusy(true)
        resultBox.removeAllViews()
        val progress = com.google.android.material.progressindicator.LinearProgressIndicator(this).apply {
            isIndeterminate = true
            trackThickness = dp(6)
            trackCornerRadius = dp(3)
            setIndicatorColor(color(R.color.primary_dark))
            setTrackColor(color(R.color.surface_variant))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
                bottomMargin = dp(4)
            }
        }
        resultBox.addView(progress)
        resultBox.addView(TextView(this).apply {
            text = "Pemeriksaan sedang berjalan. Hasil akan muncul di sini."
            setTextColor(color(R.color.muted))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(8), 0, dp(8))
        })
        runTask(block = { Doctor.runAll(this) }, onDone = { list ->
            checks = list
            ran = true
            val off = list.count { it.optionalOff }
            val checked = list.size - off
            val pass = list.count { it.pass && !it.optionalOff }
            summaryText = if (off > 0) "$pass dari $checked siap · $off opsional nonaktif · ${timeShort(System.currentTimeMillis())}"
            else "$pass dari ${list.size} siap · ${timeShort(System.currentTimeMillis())}"
            toolbar.subtitle = summaryText
            setRunBusy(false)
            render(list)
        })
    }

    private fun render(list: List<Check>) {
        resultBox.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val detail = techMode()
        val failed = list.filter { !it.pass && !it.optionalOff }
        val passed = list.filter { it.pass && !it.optionalOff }
        val off = list.filter { it.optionalOff }
        fun addSection(title: String, items: List<Check>, offSection: Boolean = false) {
            if (items.isEmpty()) return
            resultBox.addView(TextView(this).apply {
                text = "$title (${items.size})"
                setTextColor(color(R.color.muted))
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(0, dp(10), 0, dp(2))
            })
            for (c in items) {
                val row = inflater.inflate(R.layout.item_check, resultBox, false)
                val icon = row.findViewById<ImageView>(R.id.ivCheck)
                icon.setImageResource(if (c.pass || offSection) R.drawable.ic_check_circle else R.drawable.ic_error)
                icon.setColorFilter(color(when { offSection -> R.color.muted; c.pass -> R.color.success; else -> R.color.error }))
                row.findViewById<TextView>(R.id.tvCheckName).text = friendlyName(c.name)
                val detailText = when {
                    detail -> c.detail
                    offSection -> "Nonaktif (opsional)"
                    c.pass -> if (c.name == "band-backend") "Pemeriksaan selesai" else "Siap"
                    else -> friendlyDetail(c.detail)
                }
                row.findViewById<TextView>(R.id.tvCheckDetail).text = detailText
                resultBox.addView(row)
            }
        }
        addSection("Perlu perhatian", failed)
        addSection("Siap", passed)
        addSection("Nonaktif (opsional)", off, offSection = true)
        if (list.isEmpty()) {
            resultBox.addView(TextView(this).apply {
                text = "Tidak ada pemeriksaan yang dijalankan."
                setTextColor(color(R.color.muted))
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(0, dp(8), 0, dp(8))
            })
        }
    }

    private fun friendlyDetail(raw: String): String {
        val d = raw.lowercase()
        return when {
            d.contains("whitelistbaterai=tidak") || d.contains("whitelistbaterai=false") -> "Optimasi baterai belum dikecualikan — buka Kesiapan Perangkat"
            d.contains("belum lengkap") -> "Izin aplikasi belum lengkap"
            d.contains("canwrite=false") || d.contains("writesecure=false") -> "Izin sistem tulis belum aktif"
            d.contains("android:write_settings=ditolak") -> "Appops penulisan pengaturan ditolak"
            d.contains("service.d/01-modem-agent.sh") -> "Launcher boot belum terpasang atau tidak executable"
            d.contains("pasangaplikasitidakdikenal=ditolak") -> "Izin pasang aplikasi tidak dikenal belum aktif"
            d.contains("restrictbackgroundstatus=3") || d.contains("(aktif — batasi latar belakang)") -> "Penghemat data membatasi latar belakang"
            d.contains("receive_sms") -> "Izin SMS belum diberikan"
            d.contains("read_phone_state") || d.contains("call_phone") -> "Izin panggilan dan telepon belum diberikan"
            d.contains("su tidak tersedia") -> "Tidak tersedia — perlu akses root (Magisk)"
            d.contains("provider menolak") || d.contains("butuh root") -> "Perlu akses root"
            d.contains("tidak ditemukan") -> "Tidak tersedia di perangkat ini"
            d.contains("timeout") || d.contains("gagal") -> "Tidak dapat diakses saat pemeriksaan"
            else -> "Belum siap — aktifkan Mode Teknis untuk detail"
        }
    }

    private fun friendlyName(key: String): String = when (key) {
        "root" -> "Akses root"
        "device" -> "Perangkat"
        "airplane" -> "Auto Mode Pesawat"
        "tethering" -> "Sharing USB"
        "radio" -> "Jaringan Seluler"
        "mobile-ip" -> "Alamat IP Modem"
        "thermal" -> "Suhu CPU"
        "adb" -> "ADB Lewat USB"
        "adb-tcp" -> "ADB Lewat Jaringan"
        "battery-node" -> "Kontrol Pengisian Baterai"
        "internet" -> "Koneksi Internet"
        "sms-permission" -> "Izin SMS"
        "phone-permission" -> "Izin Panggilan & Telepon"
        "sms-forward" -> "Teruskan SMS ke Telegram"
        "http-api" -> "Server API Lokal"
        "net-guard" -> "Kunci Mode Jaringan"
        "apn" -> "Pengaturan APN"
        "apn-guard" -> "Pemulihan APN Otomatis"
        "band" -> "Info Band & Jaringan"
        "band-backend" -> "Deteksi Metode Kunci Band"
        "band-lock" -> "Kunci Band LTE"
        "conflicts" -> "Konflik Pengaturan Lama"
        "battery-opt" -> "Optimasi Baterai"
        "perm-runtime" -> "Izin Aplikasi"
        "perm-write-secure" -> "Izin Sistem Tulis"
        "appops-write-settings" -> "Penulisan Pengaturan"
        "service-launcher" -> "Launcher Boot Magisk"
        "unknown-sources" -> "Izin Pasang Aplikasi"
        "data-saver" -> "Penghemat Data"
        "service" -> "Layanan Agent"
        "version" -> "Versi Aplikasi"
        else -> key
    }

    private fun timeShort(epochMs: Long): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date(epochMs))
}
