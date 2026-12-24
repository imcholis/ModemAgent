package com.modemagent.ui.manager

import android.content.Intent
import com.modemagent.core.AgentState
import com.modemagent.core.ConfigStore
import com.modemagent.sys.RadioInfo
import com.modemagent.sys.Tethering

/** Manager Sharing USB (Tethering): status, trafik, otomatis, dan pemulihan macet. */
class TetheringManagerActivity : BaseManagerActivity() {
    override fun title(): String = "Sharing USB (Tethering)"

    override fun subtitle(): String {
        val st = AgentState
        val state = when (st.tetheringOn) {
            true -> "Aktif"
            false -> "Mati"
            null -> "Belum diketahui"
        }
        return "Sharing USB $state"
    }

    override fun buildContent() {
        val c = ConfigStore.get()
        val status = card("Status Sharing USB")
        detailRow(status, "Status") {
            when (AgentState.tetheringOn) {
                true -> "Aktif"
                false -> "Mati"
                null -> "Belum diketahui"
            }
        }
        infoRow(status, "Keterangan") {
            when (AgentState.tetheringOn) {
                true -> "Perangkat lain bisa memakai internet HP"
                false -> "Belum tersambung ke perangkat lain"
                null -> "Status belum bisa dibaca"
            }
        }
        infoRow(status, "Trafik Data USB") {
            val st = AgentState
            if (st.tetherRxBytes < 0 || st.tetherTxBytes < 0) "Belum tersedia"
            else "Masuk ${bytes(st.tetherRxBytes)} · keluar ${bytes(st.tetherTxBytes)}"
        }
        addButtonRow(
            status,
            listOf(
                Triple("Pastikan Aktif", true) {
                    if (requireRoot()) {
                        val wait = ConfigStore.get().tetherWaitMs
                        runTask(label = "Menyalakan sharing USB…", block = { Tethering.ensure(this, wait) }, onDone = { ok ->
                            toast(if (ok) "Sharing USB aktif" else "Gagal menyalakan sharing USB")
                        })
                    }
                },
                Triple("Mulai Ulang", false) {
                    if (requireRoot()) {
                        val wait = ConfigStore.get().tetherWaitMs
                        runTask(label = "Memulai ulang sharing USB…", block = { Tethering.restart(this, wait) }, onDone = { ok ->
                            toast(if (ok) "Sharing USB dimulai ulang" else "Gagal memulai ulang sharing USB")
                        })
                    }
                }
            )
        )

        val auto = card("Pengaturan Otomatis")
        switchSave(auto, "Sharing USB Otomatis", "Nyalakan saat pemulihan koneksi dan jaga tetap aktif", c.autoTether) { cfg, on ->
            cfg.copy(autoTether = on)
        }
        row(auto, "Waktu Tunggu Tethering", "Lama menunggu koneksi USB siap", {
            durationLabel(ConfigStore.get().tetherWaitMs)
        }) {
            intDialog("Waktu Tunggu Tethering (detik)", (ConfigStore.get().tetherWaitMs / 1000).coerceAtLeast(1).toInt(), 1..60) { n ->
                saveConfig { it.copy(tetherWaitMs = n * 1000L) }
            }
        }
        switchSave(auto, "Pulihkan Otomatis Jika Macet", "Mulai ulang sharing USB bila data tidak bergerak", c.tetherStallRecover) { cfg, on ->
            cfg.copy(tetherStallRecover = on)
        }
        row(auto, "Lama Macet Sebelum Dipulihkan", "Batas waktu tanpa perubahan data", {
            "${ConfigStore.get().tetherStallMin} menit"
        }) {
            intDialog("Lama Macet Sebelum Dipulihkan (menit)", ConfigStore.get().tetherStallMin, 1..120) { n ->
                saveConfig { it.copy(tetherStallMin = n) }
            }
        }
        row(auto, "Peringatan Tethering Macet", "Ikuti fitur Pulihkan Otomatis di atas", { "Atur" }, accentValue = true) {
            startActivity(Intent(this, NotificationManagerActivity::class.java))
        }
    }

    private fun bytes(v: Long): String = RadioInfo.formatBytes(v).replace('.', ',')
}
