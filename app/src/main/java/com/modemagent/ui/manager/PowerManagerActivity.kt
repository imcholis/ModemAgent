package com.modemagent.ui.manager
import com.modemagent.ui.Copy

import android.content.Intent
import com.modemagent.core.AgentState
import com.modemagent.core.ConfigStore
import com.modemagent.sys.BatteryLimiter
import java.util.Locale

/** Manager Baterai & Suhu: Auto Cut Charger, perlindungan suhu, hemat daya. */
class PowerManagerActivity : BaseManagerActivity() {
    private var chargeNode: String = "memeriksa…"

    override fun title(): String = Copy.POWER_TEMP

    override fun subtitle(): String {
        val st = AgentState
        val battery = if (st.batteryPct >= 0) "${st.batteryPct}%" else "—"
        val cpu = st.cpuTempC?.let { String.format(Locale.US, "%.0f°C", it) } ?: "—"
        return "Baterai $battery · Suhu CPU $cpu"
    }

    override fun onRootKnown(root: Boolean) {
        if (root) {
            runTask(block = { BatteryLimiter.node()?.path ?: "tidak ditemukan" }, onDone = { chargeNode = it })
        } else {
            chargeNode = "butuh root"
        }
    }

    override fun buildContent() {
        val c = ConfigStore.get()
        val status = card("Status Baterai & Suhu")
        detailRow(status, "Baterai") {
            val st = AgentState
            if (st.batteryPct < 0) "Belum terbaca"
            else {
                val plug = when (st.batteryPlugged) {
                    true -> "dicas"
                    false -> "tidak dicas"
                    null -> "status cas belum diketahui"
                }
                "${st.batteryPct}% · $plug"
            }
        }
        detailRow(status, "Pengisian") {
            when (AgentState.chargingPaused) {
                true -> "Dijeda (batas tercapai)"
                false -> "Normal"
                null -> "Belum diketahui"
            }
        }
        detailRow(status, "Suhu Baterai") {
            val t = AgentState.batteryTempTenthsC
            if (t >= 0) tempLabel(t / 10.0) else "Belum terbaca"
        }
        detailRow(status, "Suhu CPU") {
            val t = AgentState.cpuTempC
            if (t != null) tempLabel(t) else "Belum terbaca"
        }
        detailRow(status, "Kondisi Suhu") {
            if (AgentState.thermalHot) "Panas — pemulihan otomatis dijeda" else "Normal"
        }
        detailRow(status, "Sensor Pengisian") {
            when {
                chargeNode == "memeriksa…" -> "Memeriksa…"
                chargeNode == "butuh root" -> "Perlu akses root"
                chargeNode == "tidak ditemukan" -> "Tidak tersedia di perangkat ini"
                techMode() -> chargeNode
                else -> "Terdeteksi"
            }
        }

        val limiter = card("Auto Cut Charger", "Menghentikan pengisian saat baterai penuh dan melanjutkannya lagi saat turun, agar baterai tidak terus-menerus dicas.")
        switchSave(limiter, "Aktifkan Auto Cut Charger", "Kelola batas pengisian otomatis", c.batteryLimitEnabled) { cfg, on ->
            cfg.copy(batteryLimitEnabled = on)
        }
        row(limiter, "Hentikan Pengisian Di", "Saat baterai mencapai persen ini", { "${ConfigStore.get().batteryHighPct}%" }) {
            intDialog("Hentikan Pengisian Di (%)", ConfigStore.get().batteryHighPct, 20..100) { n ->
                saveConfig { it.copy(batteryHighPct = n) }
            }
        }
        row(limiter, "Mulai Mengisi Lagi Di", "Saat baterai turun ke persen ini", { "${ConfigStore.get().batteryLowPct}%" }) {
            intDialog("Mulai Mengisi Lagi Di (%)", ConfigStore.get().batteryLowPct, 5..95) { n ->
                saveConfig { it.copy(batteryLowPct = n) }
            }
        }
        row(limiter, "Interval Cek Baterai", "Seberapa sering baterai diperiksa", {
            durationLabel(ConfigStore.get().batteryCheckIntervalMs)
        }) {
            intDialog("Interval Cek Baterai (detik)", (ConfigStore.get().batteryCheckIntervalMs / 1000).toInt(), 5..3600) { n ->
                saveConfig { it.copy(batteryCheckIntervalMs = n * 1000L) }
            }
        }

        val protect = card("Perlindungan Suhu & Daya")
        row(protect, "Batas Suhu CPU", "Peringatan saat suhu melewati batas", { "${ConfigStore.get().thermalLimitC}°C" }) {
            intDialog("Batas Suhu CPU (°C)", ConfigStore.get().thermalLimitC, 40..95) { n ->
                saveConfig { it.copy(thermalLimitC = n) }
            }
        }
        switchSave(protect, "Jeda Pemulihan Saat Panas", "Tahan pemulihan otomatis saat suhu CPU melewati batas", c.thermalPause) { cfg, on ->
            cfg.copy(thermalPause = on)
        }
        switchSave(protect, "Hemat Daya Saat Menyala", "Matikan Wi-Fi, Bluetooth, dan lokasi sekali saat perangkat menyala", c.powerSaverOnBoot) { cfg, on ->
            cfg.copy(powerSaverOnBoot = on)
        }
        row(protect, "Peringatan Baterai & Suhu", "Aktif/nonaktif dan batasnya diatur di menu Notifikasi", { "Atur" }, accentValue = true) {
            startActivity(Intent(this, NotificationManagerActivity::class.java))
        }
    }

    private fun tempLabel(c: Double): String {
        val rounded = Math.round(c * 10.0) / 10.0
        return if (rounded == Math.floor(rounded)) String.format(Locale.US, "%.0f°C", rounded)
        else String.format(Locale.US, "%.1f°C", rounded).replace('.', ',')
    }
}
