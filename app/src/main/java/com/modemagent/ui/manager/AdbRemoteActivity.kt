package com.modemagent.ui.manager

import android.text.InputType
import com.modemagent.core.AgentState
import com.modemagent.core.ConfigStore
import com.modemagent.net.HttpRouter
import com.modemagent.sys.AdbHealth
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
            val st = AgentState
            val port = st.adbTcpPort.takeIf { it > 0 } ?: ConfigStore.get().adbTcpPort
            when {
                port <= 0 -> "Nonaktif"
                st.adbTcpListening == true -> "Port $port · siap diakses"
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
                saveConfig { it.copy(adbTcpPort = v.toIntOrNull() ?: 5555) }
            }
        }

        val key = card("Kunci Akses ADB", "Tambahkan kunci publik laptop agar ADB lewat jaringan langsung terhubung tanpa dialog izin.")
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

        val scr = card("Kontrol Layar dari Laptop", "Jalankan perintah ini di laptop yang terhubung ke jaringan HP.")
        infoRow(scr, "Perintah di Laptop", mono = true) {
            val port = ConfigStore.get().adbTcpPort.takeIf { it > 0 } ?: 5555
            val host = com.modemagent.sys.RadioInfo.lanIp()
            "adb connect $host:$port\nscrcpy --tcpip=$host:$port"
        }
        addButton(scr, "Salin Perintah ADB", primary = false) {
            val port = ConfigStore.get().adbTcpPort.takeIf { it > 0 } ?: 5555
            val host = com.modemagent.sys.RadioInfo.lanIp()
            copyText("Perintah ADB", "adb connect $host:$port\nscrcpy --tcpip=$host:$port")
        }
        if (techMode()) {
            infoRow(scr, "Skrip bantuan", mono = true) { "scripts/scrcpy-manager.ps1 di komputer/laptop" }
        }
    }
}
