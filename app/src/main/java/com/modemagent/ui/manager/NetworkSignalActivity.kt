package com.modemagent.ui.manager
import com.modemagent.ui.Copy

import android.content.Intent
import com.modemagent.core.AgentState
import com.modemagent.core.BandRat
import com.modemagent.core.ConfigStore
import com.modemagent.core.DataUsage
import com.modemagent.core.IpTracker
import com.modemagent.sys.BandManager
import com.modemagent.sys.RadioInfo

/** Manager informasi jaringan, mode jaringan (2G/3G/4G), SIM data, kuota, dan riwayat IP. */
class NetworkSignalActivity : BaseManagerActivity() {
    override fun title(): String = Copy.NETWORK_SIGNAL

    override fun subtitle(): String {
        val st = AgentState
        return if (st.operatorName.isBlank() && st.networkType.isBlank()) "Data jaringan belum tersedia"
        else "Informasi jaringan seluler"
    }

    override fun buildContent() {
        val c = ConfigStore.get()

        val info = card("Ringkasan Jaringan")
        detailRow(info, "Operator") { AgentState.operatorName.ifBlank { "Belum tersedia" } }
        detailRow(info, "Jenis Jaringan") {
            val t = AgentState.networkType
            if (t.isBlank()) "Belum tersedia" else netLabel(t)
        }
        detailRow(info, "Band") {
            val b = AgentState.lteBand
            if (b.isBlank()) "Belum tersedia" else b
        }
        detailRow(info, "Kekuatan Sinyal") {
            val level = AgentState.signalLevel
            when (level) {
                4 -> "Sangat baik (4/4)"
                3 -> "Baik (3/4)"
                2 -> "Cukup (2/4)"
                1 -> "Lemah (1/4)"
                0 -> "Tidak ada sinyal"
                else -> "Belum terbaca"
            }
        }
        detailRow(info, "Alamat IP") { AgentState.mobileIp.ifBlank { "Belum tersedia" } }
        if (techMode()) {
            infoRow(info, "Detail teknis", mono = true) {
                val st = AgentState
                val earfcn = if (st.lteEarfcn != Int.MIN_VALUE) st.lteEarfcn.toString() else "-"
                val rsrp = if (st.signalRsrp != Int.MIN_VALUE) "${st.signalRsrp} dBm" else "-"
                val rsrq = if (st.signalRsrq != Int.MIN_VALUE) "${st.signalRsrq} dB" else "-"
                "tipe=${st.networkType.ifBlank { "-" }} · EARFCN=$earfcn · RSRP=$rsrp · RSRQ=$rsrq\n" +
                    "IP_berubah=${st.ipChangedAt} · operator=${st.operatorName.ifBlank { "-" }}"
            }
        }

        val rat = card("Mode Jaringan & SIM")
        row(
            rat,
            "Mode Jaringan",
            "Jenis jaringan yang dipakai modem",
            {
                BandRat.label(ConfigStore.get().ltePreferredMode)
            }
        ) {
            val labels = BandRat.OPTIONS.map { it.second }
            val cur = BandRat.OPTIONS.indexOfFirst { it.first == ConfigStore.get().ltePreferredMode }
            chooseDialog("Pilih Mode Jaringan", labels, cur) { idx ->
                applyRat(BandRat.OPTIONS[idx].first)
            }
        }
        switchSave(rat, "LTE Guard", "Jaga mode jaringan sesuai pilihan", c.lteGuardEnabled) { cfg, on ->
            cfg.copy(lteGuardEnabled = on)
        }
        row(rat, "SIM untuk Data", "Slot SIM yang dipakai untuk internet", {
            when (ConfigStore.get().dataSimIndex) {
                -1 -> "Otomatis"
                0 -> "SIM 1"
                1 -> "SIM 2"
                else -> "Otomatis"
            }
        }) {
            val opts = listOf("Otomatis", "SIM 1", "SIM 2")
            val cur = ConfigStore.get().dataSimIndex + 1
            chooseDialog("Pilih SIM untuk Data", opts, cur) { idx ->
                saveConfig { it.copy(dataSimIndex = idx - 1) }
            }
        }

        val data = card("Pemakaian Data & Kuota")
        detailRow(data, "Pemakaian") {
            val cfg = ConfigStore.get()
            val du = DataUsage.current()
            val used = if (du.usedBytes > 0) du.usedBytes else AgentState.dataUsageBytes
            if (used < 0) "Belum tersedia"
            else if (cfg.dataQuotaMb > 0) {
                val quota = cfg.dataQuotaMb.toLong() * 1024L * 1024L
                val pct = if (quota > 0) (used * 100L + quota / 2) / quota else 0L
                val usedMb = used / (1024L * 1024L)
                "${thousands(usedMb)} / ${thousands(cfg.dataQuotaMb.toLong())} MB ($pct%)"
            } else bytes(used)
        }
        row(data, "Kuota Bulanan", "Batas pemakaian bulanan", {
            val q = ConfigStore.get().dataQuotaMb
            if (q == 0) "Tanpa batas" else "${thousands(q.toLong())} MB"
        }) {
            intDialog("Kuota Data Bulanan (MB, 0 = tanpa batas)", ConfigStore.get().dataQuotaMb, 0..1_000_000) { n ->
                saveConfig { it.copy(dataQuotaMb = n) }
            }
        }
        row(data, "Peringatan Kuota", "Atur aktif/nonaktif di menu Notifikasi", { "Atur" }, accentValue = true) {
            startActivity(Intent(this, NotificationManagerActivity::class.java))
        }

        val ip = card("Riwayat Alamat IP")
        detailRow(ip, "IP Terakhir") {
            val s = IpTracker.summaryText()
            if (s.startsWith("belum")) {
                if (AgentState.mobileIp.isNotBlank()) "Belum ada perubahan IP" else "Belum ada riwayat"
            } else s
        }
    }

    private fun bytes(v: Long): String = RadioInfo.formatBytes(v).replace('.', ',')

    private fun thousands(v: Long): String = String.format(java.util.Locale("id", "ID"), "%,d", v)

    private fun applyRat(mode: Int) {
        if (!requireRoot()) return
        runTask(label = "Mengubah mode jaringan…", block = {
            BandManager.setRatMode(this, mode, reconnect = true)
        }, onDone = { res ->
            if (res.ok) {
                saveConfigSilent { it.copy(ltePreferredMode = mode, lteGuardEnabled = true) }
                toast("Mode jaringan diubah ke ${BandRat.label(mode)}")
            } else {
                toast(res.error)
            }
        })
    }
}
