package com.modemagent.ui.manager

import android.text.InputType
import com.modemagent.core.AgentService
import com.modemagent.core.AgentState
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.core.Preset
import com.modemagent.sys.NetworkProbe
import android.view.View
import com.google.android.material.button.MaterialButton
import java.util.Locale

/** Manager pemulihan koneksi otomatis: jadwal cek, Auto Mode Pesawat, restart, dan jam tenang. */
class ConnectionManagerActivity : BaseManagerActivity() {
    private var btnStartAgent: MaterialButton? = null
    private var btnStopAgent: MaterialButton? = null

    override fun title(): String = "Modem & Pemulihan"

    override fun subtitle(): String {
        val st = AgentState
        val cfg = ConfigStore.get()
        return when {
            !st.serviceRunning -> if (cfg.enabled) "Belum berjalan" else "Dijeda"
            !cfg.enabled -> "Dijeda"
            else -> "Agent aktif"
        }
    }

    override fun refreshLive() {
        val running = AgentState.serviceRunning
        btnStartAgent?.visibility = if (running) View.GONE else View.VISIBLE
        btnStopAgent?.visibility = if (running) View.VISIBLE else View.GONE
    }

    override fun buildContent() {
        val c = ConfigStore.get()

        val status = card("Status Layanan")
        detailRow(status, "Status") {
            val st = AgentState
            val net = when (st.internetOk) {
                true -> "Terhubung"
                false -> "Terputus"
                null -> "Menunggu pemeriksaan"
            }
            "$net · ${phaseLabel(st.phase)}"
        }
        detailRow(status, "Server Pemeriksaan") {
            if (techMode()) AgentState.lastProbeHost.ifBlank { "Belum ada" }
            else "${ConfigStore.get().hosts.size} alamat"
        }
        detailRow(status, "Latensi") {
            val lat = AgentState.lastProbeLatencyMs
            if (lat >= 0) "$lat ms" else "Belum ada"
        }
        detailRow(status, "Akses root") {
            when (AgentState.rootAvailable) {
                true -> "Tersedia"
                false -> "Tidak tersedia"
                null -> "Belum diketahui"
            }
        }
        detailRow(status, "Riwayat") {
            "${AgentState.refreshCount}× pulih · ${AgentState.rebootCount}× mulai ulang"
        }
        addButtonRow(
            status,
            listOf(
                Triple("Pulihkan Koneksi", true) {
                    AgentService.start(this, AgentService.ACTION_REFRESH)
                    toast("Pemulihan koneksi dimasukkan ke antrean")
                },
                Triple("Tes Koneksi", false) { testInternet() }
            )
        )
        val agentButtons = addButtonRow(
            status,
            listOf(
                Triple("Jalankan Agent", false) {
                    AgentService.start(this)
                    toast("Agent dijalankan")
                },
                Triple("Hentikan Agent", false) {
                    AgentService.start(this, AgentService.ACTION_STOP)
                    toast("Agent dihentikan")
                }
            )
        )
        btnStartAgent = agentButtons.getOrNull(0)
        btnStopAgent = agentButtons.getOrNull(1)
        refreshLive()
        if (techMode()) {
            infoRow(status, "Detail teknis", mono = true) {
                val st = AgentState
                "host=${st.lastProbeHost.ifBlank { "-" }} · detail=${st.lastProbeDetail.ifBlank { "-" }}\n" +
                    "refreshing=${st.phase == "REFRESHING"} · heartbeat=${st.heartbeatAt}"
            }
        }

        val presets = card(
            "Mode Pemulihan",
            "Pilih seberapa cepat koneksi dipulihkan. Nilai detail tetap bisa diubah manual di bawah."
        )
        for (p in listOf(Preset.STABIL, Preset.AGRESIF, Preset.HEMAT)) {
            row(presets, "Mode ${p.label}", p.description, { if (presetActive(ConfigStore.get(), p)) "Aktif" else "" }, accentValue = true) {
                confirmDialog(
                    "Terapkan Mode ${p.label}?",
                    "${p.description}.\n\nPengaturan cek koneksi, batas gagal, durasi Auto Mode Pesawat, percobaan pemulihan, jeda, dan mulai ulang otomatis akan disesuaikan.",
                    "Terapkan"
                ) {
                    if (saveConfigSilent { p.apply(it) }) toast("Mode ${p.label} diterapkan")
                }
            }
        }

        val probe = card("Cek Koneksi & Waktu Tunggu")
        row(probe, "Server Pemeriksaan", "Pisahkan beberapa alamat dengan koma", {
            val hosts = ConfigStore.get().hosts
            "${hosts.size} alamat"
        }) {
            editDialog(
                title = "Server Pemeriksaan",
                initial = ConfigStore.get().hosts.joinToString(", "),
                hint = "104.18.1.198, 1.1.1.1",
                validator = { v ->
                    val hosts = v.split(",", " ", ";").map { it.trim() }.filter { it.isNotEmpty() }
                    when {
                        hosts.isEmpty() -> "Alamat server tidak boleh kosong"
                        hosts.any { !Config.HOST_REGEX.matches(it) } -> "Ada alamat server yang tidak valid"
                        else -> null
                    }
                }
            ) { v ->
                val hosts = v.split(",", " ", ";").map { it.trim() }.filter { it.isNotEmpty() }
                saveConfig { it.copy(hosts = hosts) }
            }
        }
        row(probe, "Jeda Cek Koneksi", "Interval pengecekan internet", {
            durationLabel(ConfigStore.get().probeIntervalMs)
        }) {
            intDialog("Jeda Cek Koneksi (detik)", (ConfigStore.get().probeIntervalMs / 1000).toInt(), 1..3600) { n ->
                saveConfig { it.copy(probeIntervalMs = n * 1000L) }
            }
        }
        row(probe, "Batas Waktu Cek", "Batas waktu satu percobaan", {
            durationLabel(ConfigStore.get().probeTimeoutMs.toLong())
        }) {
            intDialog("Batas Waktu Cek (detik)", (ConfigStore.get().probeTimeoutMs / 1000).coerceAtLeast(1), 1..30) { n ->
                saveConfig { it.copy(probeTimeoutMs = n * 1000) }
            }
        }
        row(probe, "Gagal Sebelum Pemulihan", "Kegagalan berturut-turut sebelum memulihkan", {
            "${ConfigStore.get().failuresBeforeRefresh} kali"
        }) {
            intDialog("Gagal Sebelum Pemulihan", ConfigStore.get().failuresBeforeRefresh, 1..20) { n ->
                saveConfig { it.copy(failuresBeforeRefresh = n) }
            }
        }
        row(probe, "Waktu Tunggu Data", "Jeda setelah Auto Mode Pesawat selesai", {
            durationLabel(ConfigStore.get().dataWaitMs)
        }) {
            intDialog("Waktu Tunggu Data (detik)", (ConfigStore.get().dataWaitMs / 1000).coerceAtLeast(1).toInt(), 1..120) { n ->
                saveConfig { it.copy(dataWaitMs = n * 1000L) }
            }
        }
        row(probe, "Percobaan Pemulihan", "Maksimal percobaan per putus", {
            "${ConfigStore.get().refreshAttempts} kali"
        }) {
            intDialog("Percobaan Pemulihan", ConfigStore.get().refreshAttempts, 1..10) { n ->
                saveConfig { it.copy(refreshAttempts = n) }
            }
        }
        row(probe, "Jeda Antar Percobaan", "Jeda sebelum mencoba lagi", {
            durationLabel(ConfigStore.get().postRefreshBackoffMs)
        }) {
            intDialog("Jeda Antar Percobaan (detik)", (ConfigStore.get().postRefreshBackoffMs / 1000).coerceAtLeast(1).toInt(), 1..300) { n ->
                saveConfig { it.copy(postRefreshBackoffMs = n * 1000L) }
            }
        }

        val airplane = card("Auto Mode Pesawat", "Menyalakan Mode Pesawat sebentar agar modem mencari jaringan baru saat koneksi bermasalah.")
        row(
            airplane,
            "Versi Auto Mode Pesawat",
            "Pilih cara menyalakan Mode Pesawat",
            {
                if (ConfigStore.get().airplaneMode == "v2") "V2 (alternatif)"
                else "V1 (standar)"
            }
        ) {
            val opts = listOf(
                "V1 — standar (Android 7 / LineageOS 14.1)",
                "V2 — alternatif (Android 8 ke atas)"
            )
            val cur = if (ConfigStore.get().airplaneMode == "v2") 1 else 0
            chooseDialog("Versi Auto Mode Pesawat", opts, cur) { idx ->
                saveConfig { it.copy(airplaneMode = if (idx == 1) "v2" else "v1") }
            }
        }
        row(airplane, "Durasi Mode Pesawat", "Berapa lama Mode Pesawat menyala", {
            durationLabel(ConfigStore.get().airplaneHoldMs)
        }) {
            intDialog("Durasi Mode Pesawat (detik)", (ConfigStore.get().airplaneHoldMs / 1000).coerceAtLeast(1).toInt(), 1..60) { n ->
                saveConfig { it.copy(airplaneHoldMs = n * 1000L) }
            }
        }

        val sched = card("Mulai Ulang & Jam Tenang")
        switchSave(sched, "Mulai Ulang Otomatis Harian", "Mulai ulang sesuai jadwal di bawah", c.autoReboot) { cfg, on ->
            cfg.copy(autoReboot = on)
        }
        row(sched, "Jadwal Mulai Ulang", "Jam mulai ulang harian", {
            val h = ConfigStore.get().rebootHour
            if (h < 0) "Nonaktif" else String.format(Locale.US, "%02d:00", h)
        }) {
            val opts = listOf("Nonaktif") + (0..23).map { String.format(Locale.US, "%02d:00", it) }
            val cur = if (ConfigStore.get().rebootHour < 0) 0 else ConfigStore.get().rebootHour + 1
            chooseDialog("Jadwal Mulai Ulang Harian", opts, cur) { idx ->
                saveConfig { it.copy(rebootHour = idx - 1) }
            }
        }
        switchSave(sched, "Mulai Ulang Jika Gagal Total", "Mulai ulang otomatis saat semua percobaan pemulihan gagal", c.escalateReboot) { cfg, on ->
            cfg.copy(escalateReboot = on)
        }
        row(sched, "Jeda Antar Mulai Ulang", "Waktu tunggu sebelum boleh mulai ulang lagi", {
            "${ConfigStore.get().rebootCooldownMs / 60_000} menit"
        }) {
            intDialog("Jeda Minimum Antar Mulai Ulang (menit)", (ConfigStore.get().rebootCooldownMs / 60_000).toInt(), 1..1440) { n ->
                saveConfig { it.copy(rebootCooldownMs = n * 60_000L) }
            }
        }
        switchSave(sched, "Jam Tenang", "Tidak memulihkan atau mulai ulang otomatis; pengecekan tetap berjalan", c.quietHoursEnabled) { cfg, on ->
            cfg.copy(quietHoursEnabled = on)
        }
        row(sched, "Jam Tenang Mulai", "Awal jam tenang", {
            String.format(Locale.US, "%02d:00", ConfigStore.get().quietStartHour)
        }) {
            val opts = (0..23).map { String.format(Locale.US, "%02d:00", it) }
            val cur = ConfigStore.get().quietStartHour.coerceIn(0, 23)
            chooseDialog("Jam Tenang Mulai", opts, cur) { idx ->
                saveConfig { it.copy(quietStartHour = idx) }
            }
        }
        row(sched, "Jam Tenang Selesai", "Akhir jam tenang", {
            String.format(Locale.US, "%02d:00", ConfigStore.get().quietEndHour)
        }) {
            val opts = (1..24).map { String.format(Locale.US, "%02d:00", it) }
            val cur = (ConfigStore.get().quietEndHour - 1).coerceIn(0, 23)
            chooseDialog("Jam Tenang Selesai", opts, cur) { idx ->
                saveConfig { it.copy(quietEndHour = idx + 1) }
            }
        }
    }

    private fun presetActive(cfg: Config, p: Preset): Boolean {
        val t = p.apply(cfg)
        return cfg.probeIntervalMs == t.probeIntervalMs &&
            cfg.failuresBeforeRefresh == t.failuresBeforeRefresh &&
            cfg.airplaneHoldMs == t.airplaneHoldMs &&
            cfg.refreshAttempts == t.refreshAttempts &&
            cfg.postRefreshBackoffMs == t.postRefreshBackoffMs &&
            cfg.escalateReboot == t.escalateReboot
    }

    private fun testInternet() {
        runTask(label = "Menguji koneksi…", block = {
            val cfg = ConfigStore.get()
            NetworkProbe.probeAny(cfg.hosts, cfg.probeTimeoutMs)
        }, onDone = { pr ->
            infoDialog("Tes Koneksi", if (pr.ok) "Terhubung · ${pr.host} · ${pr.latencyMs} ms" else "Gagal terhubung · ${pr.detail}")
        })
    }
}
