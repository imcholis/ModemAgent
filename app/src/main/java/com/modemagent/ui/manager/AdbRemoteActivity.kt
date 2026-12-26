package com.modemagent.ui.manager

import android.text.InputType
import com.modemagent.core.AgentState
import com.modemagent.core.ConfigStore
import com.modemagent.net.HttpRouter
import com.modemagent.sys.AdbHealth
import com.modemagent.sys.RadioInfo
import com.google.android.material.button.MaterialButton

/** Manager ADB & Remote: perbaikan ADB, ADB lewat jaringan, kunci akses, scrcpy. */
class AdbRemoteActivity : BaseManagerActivity() {
    private var btnTcp: MaterialButton? = null

    override fun title(): String = "ADB & Remote"

    override fun refreshLive() {
        val on = AgentState.adbTcpListening == true
        btnTcp?.let {
            it.text = if (on) "ADB TCP Aktif" else "Aktifkan ADB TCP"
            it.isEnabled = !on
        }
    }

    override fun subtitle(): String {
        val st = AgentState
        val adb = when {
            st.adbEnabled == true && st.adbdRunning == true -> "ADB aktif"
            st.adbEnabled == false -> "ADB nonaktif"
            else -> "ADB belum diketahui"
        }
        val port = ConfigStore.get().adbTcpPort
        return "$adb · " + if (port > 0) "port $port" else "tanpa port jaringan"
    }

    override fun buildContent() {
        val c = ConfigStore.get()
        val status = card("Status ADB")
        detailRow(status, "ADB Lewat USB") {
            val st = AgentState
            when {
                st.adbEnabled == true && st.adbdRunning == true -> "Aktif"
                st.adbEnabled == false -> "Nonaktif"
                else -> "Belum diketahui"
            }
        }
        detailRow(status, "ADB Lewat Jaringan") {
            val port = ConfigStore.get().adbTcpPort
            when {
                port <= 0 -> "Nonaktif"
                AgentState.adbTcpListening == true && AgentState.adbTcpPort == port -> "Port $port · siap diakses"
                else -> "Port $port · belum aktif"
            }
        }
        if (techMode()) {
            infoRow(status, "Detail teknis", mono = true) {
                val st = AgentState
                "adb_enabled=${st.adbEnabled?.toString() ?: "?"} · adbd=${st.adbdRunning?.toString() ?: "?"}\n" +
                    "usbFunctions=${st.usbFunctions.ifBlank { "-" }} · listening=${st.adbTcpListening?.toString() ?: "?"}"
            }
        }
        val adbButtons = addButtonRow(
            status,
            listOf(
                Triple("Perbaiki ADB", true) {
                    if (requireRoot()) {
                        runTask(label = "Memperbaiki ADB…", block = {
                            val ok = AdbHealth.ensure()
                            val s = AdbHealth.state()
                            if (ok && s.enabled && s.adbdRunning) "ADB berhasil diperbaiki"
                            else "ADB belum sehat — coba lagi atau periksa Mode Teknis"
                        }, onDone = { msg -> toast(msg) })
                    }
                },
                Triple("Aktifkan ADB TCP", false) {
                    if (requireRoot()) {
                        val port = ConfigStore.get().adbTcpPort
                        if (port <= 0) {
                            toast("Atur Port ADB TCP terlebih dahulu (bukan 0)")
                        } else {
                            runTask(label = "Mengaktifkan ADB lewat jaringan…", block = {
                                val ok = AdbHealth.ensureTcpAdb(port)
                                if (ok) "ADB lewat jaringan aktif di port $port" else "Gagal mengaktifkan ADB di port $port"
                            }, onDone = { msg -> toast(msg) })
                        }
                    }
                }
            )
        )
        btnTcp = adbButtons.getOrNull(1)
        refreshLive()

        val cfg = card("Penjagaan & Port")
        switchSave(cfg, "Jaga ADB Tetap Aktif", "Pulihkan ADB otomatis bila terputus", c.adbWatchdog) { cfg, on ->
            cfg.copy(adbWatchdog = on)
        }
        row(cfg, "Port ADB TCP", "Port untuk ADB lewat jaringan", {
            val p = ConfigStore.get().adbTcpPort
            if (p == 0) "Nonaktif" else "$p"
        }) {
            editDialog(
                title = "Port ADB TCP",
                initial = ConfigStore.get().adbTcpPort.toString(),
                hint = "5555 (0 = nonaktif)",
                inputType = InputType.TYPE_CLASS_NUMBER,
                validator = { v ->
                    val n = v.toIntOrNull()
                    if (n == null || (n != 0 && n !in 1024..65_535)) "Harus 0 atau 1024–65535" else null
                }
            ) { v ->
                val newPort = v.toIntOrNull() ?: 5555
                if (saveConfig { it.copy(adbTcpPort = newPort) }) {
                    applyPortFromUi(newPort)
                }
            }
        }

        val key = card("Kunci Akses ADB", "Kunci publik laptop agar ADB TCP tanpa dialog izin.")
        addButton(key, "Pasang Kunci Publik", primary = false) {
            if (!requireRoot()) return@addButton
            editDialog(
                title = "Kunci Publik ADB",
                initial = "",
                hint = "ssh-ed25519 AAAA... nama-laptop",
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                multiline = true,
                validator = { v -> if (!HttpRouter.isValidPubkey(v)) "Format kunci publik tidak valid" else null }
            ) { v ->
                runTask(label = "Memasang kunci publik…", block = { AdbHealth.installKey(v) }, onDone = { ok ->
                    toast(if (ok) "Kunci publik berhasil dipasang" else "Gagal memasang kunci publik (butuh root)")
                })
            }
        }
        if (techMode()) {
            infoRow(key, "Alternatif lewat API", mono = true) { "POST /adbkey dengan header X-Password dan isi kunci publik satu baris" }
        }

        val scr = card("Kontrol Layar dari Laptop", "Kontrol HP dari laptop lewat STB.")
        detailRow(scr, "Host") { RadioInfo.lanIp() }
        detailRow(scr, "Port") {
            ConfigStore.get().adbTcpPort.takeIf { it > 0 }?.toString() ?: "Nonaktif"
        }
        infoRow(scr, "Perintah di Laptop", mono = true) { laptopCommands() }
        sectionLabel(scr, "Catatan")
        detailRow(scr, "Tailscale STB", accentValue = true) { "Wajib OFF (route 192.168.42.0/24)" }
        detailRow(scr, "ADB USB") { "Putus sementara saat TCP" }
        detailRow(scr, "Unauthorized") { "Izin di HP / pasang kunci" }
        addButton(scr, "Salin Perintah ADB", primary = false) {
            copyText("Perintah ADB", laptopCommands())
        }
        if (techMode()) {
            infoRow(scr, "Route", mono = true) {
                val port = ConfigStore.get().adbTcpPort
                if (port > 0) "Laptop -> STB -> HP:${RadioInfo.lanIp()}:$port"
                else "Laptop -> STB -> HP (port ADB TCP nonaktif)"
            }
        }
    }

    private fun laptopCommands(): String {
        val port = ConfigStore.get().adbTcpPort
        if (port <= 0) return "ADB TCP nonaktif (Port 0).\nAtur port 1024–65535 di atas untuk memakai scrcpy."
        val host = RadioInfo.lanIp()
        return "adb connect $host:$port\nscrcpy -s $host:$port --force-adb-forward"
    }

    /** Terapkan perubahan port ADB TCP segera; port 0 mematikan listener lewat AdbHealth.disableTcp. */
    private fun applyPortFromUi(newPort: Int) {
        if (rootAvailable != true) {
            if (rootAvailable == false) toast("Butuh root untuk menerapkan port ADB TCP")
            else toast("Memeriksa akses root… port diterapkan oleh service")
            return
        }
        val label = if (newPort == 0) "Mematikan ADB TCP…" else "Mengatur ADB TCP port $newPort…"
        runTask(label = label, block = {
            if (newPort == 0) {
                val ok = AdbHealth.disableTcp()
                AgentState.adbTcpPort = 0
                if (ok) AgentState.adbTcpListening = false else AgentState.adbTcpListening = true
                ok
            } else {
                val ok = AdbHealth.ensureTcpAdb(newPort)
                AgentState.adbTcpPort = newPort
                AgentState.adbTcpListening = ok
                ok
            }
        }, onDone = { ok ->
            toast(
                if (ok) {
                    if (newPort == 0) "ADB TCP dimatikan" else "ADB TCP port $newPort aktif"
                } else {
                    "Gagal menerapkan port ADB TCP"
                }
            )
        })
    }
}
