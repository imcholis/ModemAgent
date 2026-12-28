package com.modemagent.ui.manager
import com.modemagent.ui.Copy

import android.content.Intent
import com.google.android.material.switchmaterial.SwitchMaterial
import com.modemagent.core.AgentState
import com.modemagent.core.ConfigStore
import com.modemagent.sys.RadioInfo
import com.modemagent.sys.StbRouting
import com.modemagent.sys.Tethering

/** Manager Sharing USB & Internet via STB: status, trafik, Auto Tethering, Auto Restart. */
class TetheringManagerActivity : BaseManagerActivity() {
    override fun title(): String = Copy.SHARING_USB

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
                        runTask(label = "Menyalakan sharing USB…", block = {
                            val ok = Tethering.ensure(this, wait)
                            if (ok && ConfigStore.get().stbRoutingEnabled) {
                                applyStbResult(StbRouting.reapply(this))
                            }
                            ok
                        }, onDone = { ok ->
                            toast(if (ok) "Sharing USB aktif" else "Gagal menyalakan sharing USB")
                        })
                    }
                },
                Triple("Mulai Ulang", false) {
                    if (requireRoot()) {
                        val wait = ConfigStore.get().tetherWaitMs
                        runTask(label = "Memulai ulang sharing USB…", block = {
                            val ok = Tethering.restart(this, wait)
                            if (ok && ConfigStore.get().stbRoutingEnabled) {
                                applyStbResult(StbRouting.reapply(this))
                            }
                            ok
                        }, onDone = { ok ->
                            toast(if (ok) "Sharing USB dimulai ulang" else "Gagal memulai ulang sharing USB")
                        })
                    }
                }
            )
        )

        val auto = card("Pengaturan Otomatis")
        switchSave(auto, "Auto Tethering", "Nyalakan saat recovery dan jaga tetap aktif", c.autoTether) { cfg, on ->
            cfg.copy(autoTether = on)
        }
        row(auto, "Waktu Tunggu Sharing USB", "Lama menunggu koneksi USB siap", {
            durationLabel(ConfigStore.get().tetherWaitMs)
        }) {
            intDialog("Waktu Tunggu Sharing USB (detik)", (ConfigStore.get().tetherWaitMs / 1000).coerceAtLeast(1).toInt(), 1..60) { n ->
                saveConfig { it.copy(tetherWaitMs = n * 1000L) }
            }
        }
        switchSave(auto, "Auto Restart Jika Macet", "Mulai ulang sharing USB bila data tidak bergerak", c.tetherStallRecover) { cfg, on ->
            cfg.copy(tetherStallRecover = on)
        }
        row(auto, "Lama Macet Sebelum Dipulihkan", "Batas waktu tanpa perubahan data", {
            "${ConfigStore.get().tetherStallMin} menit"
        }) {
            intDialog("Lama Macet Sebelum Dipulihkan (menit)", ConfigStore.get().tetherStallMin, 1..120) { n ->
                saveConfig { it.copy(tetherStallMin = n) }
            }
        }
        row(auto, "Peringatan Tethering Macet", "Ikuti fitur Auto Restart di atas", { "Atur" }, accentValue = true) {
            startActivity(Intent(this, NotificationManagerActivity::class.java))
        }

        val stb = card(
            Copy.INTERNET_VIA_STB,
            "Route hanya app ini lewat STB."
        )
        detailRow(stb, "Tailscale STB", accentValue = true) { "Wajib OFF (route 192.168.42.0/24)" }
        detailRow(stb, "Syarat") { "Root · Sharing USB · Inject STB" }
        detailRow(stb, "Ubah STB") { "Tidak" }
        var stbSuppress = false
        lateinit var stbSwitch: SwitchMaterial
        stbSwitch = switchRow(
            stb,
            "Aktifkan Internet via STB",
            "Hanya app ini; app lain tetap seluler",
            c.stbRoutingEnabled
        ) { checked ->
            if (stbSuppress) return@switchRow
            if (!checked) {
                if (saveConfigSilent { it.copy(stbRoutingEnabled = false) }) {
                    disableStbFromUi()
                } else {
                    stbSuppress = true
                    stbSwitch.isChecked = true
                    stbSuppress = false
                }
            } else {
                confirmDialog(
                    title = "Aktifkan Internet via STB?",
                    message = "• Hanya app ini yang lewat STB\n" +
                        "• Butuh root, Sharing USB, inject STB\n" +
                        "• Matikan Tailscale STB (route 192.168.42.0/24)\n" +
                        "• Tidak mengubah pengaturan STB",
                    positive = "Aktifkan",
                    onCancel = {
                        stbSuppress = true
                        stbSwitch.isChecked = false
                        stbSuppress = false
                    }
                ) {
                    if (saveConfigSilent { it.copy(stbRoutingEnabled = true) }) {
                        enableStbFromUi()
                    } else {
                        stbSuppress = true
                        stbSwitch.isChecked = false
                        stbSuppress = false
                    }
                }
            }
        }
        stbSwitch.contentDescription = "Aktifkan Internet via STB"
        detailRow(stb, "Status") {
            val cfg = ConfigStore.get()
            when {
                !cfg.stbRoutingEnabled -> "Nonaktif"
                AgentState.tetheringOn != true -> "Menunggu Sharing USB"
                AgentState.stbRouteActive == true -> "Aktif"
                AgentState.stbRouteError.isNotBlank() -> "Gagal"
                AgentState.stbRouteActive == false -> "Belum aktif"
                else -> "Memeriksa…"
            }
        }
        detailRow(stb, "IP STB") { AgentState.stbRoutePeerIp.ifBlank { "—" } }
        detailRow(stb, "Interface") { AgentState.stbRouteInterface.ifBlank { "—" } }
        detailRow(stb, "Rule") { if (AgentState.stbRouteActive == true) "Aktif (table 100)" else "Nonaktif" }
        infoRow(stb, "Error") { AgentState.stbRouteError.ifBlank { "—" } }
        addButtonRow(
            stb,
            listOf(
                Triple("Terapkan Ulang", false) { reapplyStbFromUi() },
                Triple("Bersihkan", false) { cleanupStbFromUi() }
            )
        )
    }

    private fun enableStbFromUi() {
        if (AgentState.tetheringOn != true) {
            val noRoot = rootAvailable == false
            setStbState(false, "", "", if (noRoot) "Butuh root" else "")
            toast(
                if (noRoot) "Butuh root — rule belum dapat dipasang"
                else "Menunggu Sharing USB aktif — rule belum dipasang"
            )
            return
        }
        if (rootAvailable != true) {
            val noRoot = rootAvailable == false
            if (noRoot) setStbState(false, "", "", "Butuh root")
            toast(if (noRoot) "Butuh root untuk Internet via STB" else "Memeriksa akses root… coba lagi sebentar")
            return
        }
        runTask(label = "Menerapkan Internet via STB…", block = { StbRouting.reapply(this) }, onDone = { res ->
            applyStbResult(res)
            toast(
                if (res.ok) "Internet via STB aktif via ${res.status.peerIp.ifBlank { "STB" }}"
                else "Internet via STB gagal: ${stbError(res)}"
            )
        })
    }

    private fun disableStbFromUi() {
        if (rootAvailable == false) {
            val msg = "Butuh root — rule mungkin masih aktif"
            setStbState(false, "", "", msg)
            toast(msg)
            return
        }
        runTask(label = "Membersihkan Internet via STB…", block = { StbRouting.cleanup() }, onDone = { res ->
            applyStbResult(res)
            toast(if (res.ok) "Internet via STB dinonaktifkan" else "Gagal membersihkan: ${stbError(res)}")
        })
    }

    private fun reapplyStbFromUi() {
        if (!ConfigStore.get().stbRoutingEnabled) {
            toast("Aktifkan sakelar Internet via STB terlebih dahulu")
            return
        }
        if (AgentState.tetheringOn != true) {
            toast("Menunggu Sharing USB aktif — rule tidak diterapkan")
            return
        }
        if (!requireRoot()) return
        runTask(label = "Menerapkan ulang Internet via STB…", block = { StbRouting.reapply(this) }, onDone = { res ->
            applyStbResult(res)
            toast(
                if (res.ok) "Internet via STB diterapkan ulang via ${res.status.peerIp.ifBlank { "STB" }}"
                else "Gagal: ${stbError(res)}"
            )
        })
    }

    private fun cleanupStbFromUi() {
        if (!requireRoot()) return
        val willReapply = ConfigStore.get().stbRoutingEnabled
        runTask(label = "Membersihkan rule Internet via STB…", block = { StbRouting.cleanup() }, onDone = { res ->
            applyStbResult(res)
            val okMsg = if (willReapply) "Rule STB dibersihkan (akan diterapkan ulang otomatis)" else "Rule STB dibersihkan"
            toast(if (res.ok) okMsg else "Gagal: ${stbError(res)}")
        })
    }

    private fun applyStbResult(res: StbRouting.Result) {
        val st = res.status
        setStbState(st.active, st.peerIp, st.iface, if (res.ok) "" else res.error.ifBlank { st.error })
    }

    private fun setStbState(active: Boolean, peer: String, iface: String, error: String) {
        AgentState.stbRouteActive = active
        AgentState.stbRoutePeerIp = peer
        AgentState.stbRouteInterface = iface
        AgentState.stbRouteError = error
    }

    private fun stbError(res: StbRouting.Result): String =
        res.error.ifBlank { res.status.error }.ifBlank { "kesalahan tidak diketahui" }

    private fun bytes(v: Long): String = RadioInfo.formatBytes(v).replace('.', ',')
}
