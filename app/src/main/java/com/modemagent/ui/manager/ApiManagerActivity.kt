package com.modemagent.ui.manager
import com.modemagent.ui.Copy

import android.content.Intent
import android.net.Uri
import com.modemagent.core.AgentState
import com.modemagent.core.ConfigStore
import com.modemagent.ui.PasswordDialogs

/** Manager HTTP API & Dashboard Web lokal. */
class ApiManagerActivity : BaseManagerActivity() {
    override fun title(): String = Copy.HTTP_API_DASHBOARD

    override fun subtitle(): String {
        val cfg = ConfigStore.get()
        return if (cfg.httpApiEnabled) "Aktif · port ${cfg.httpApiPort}" else "Nonaktif"
    }

    private fun dashboardUrl(): String {
        val cfg = ConfigStore.get()
        val ip = com.modemagent.sys.RadioInfo.lanIp()
        return "http://$ip:${cfg.httpApiPort}/"
    }

    override fun buildContent() {
        val c = ConfigStore.get()
        val api = card("HTTP API Lokal")
        switchSave(api, "Aktifkan HTTP API", "Server untuk Dashboard Web dan otomasi di jaringan yang sama", c.httpApiEnabled) { cfg, on ->
            cfg.copy(httpApiEnabled = on)
        }
        row(api, "Port", "Port server untuk dashboard dan API", { ConfigStore.get().httpApiPort.toString() }) {
            intDialog("Port HTTP API", ConfigStore.get().httpApiPort, 1024..65_535) { n ->
                saveConfig { it.copy(httpApiPort = n) }
            }
        }
        infoRow(api, "Alamat Dashboard", mono = true) { dashboardUrl() }
        addButtonRow(
            api,
            listOf(
                Triple("Buka Dashboard", true) {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dashboardUrl())))
                    } catch (t: Throwable) {
                        toast("Tidak ada browser: ${t.message}")
                    }
                },
                Triple("Salin Alamat", false) {
                    copyText("alamat dashboard", dashboardUrl())
                }
            )
        )

        val password = card("Password API", "Wajib di header X-Password. Default 123456; ubah di sini atau Dashboard Web.")
        detailRow(password, "Status") {
            val h = ConfigStore.get().httpApiPasswordHash
            if (h.isBlank()) "Belum diatur" else "Tersimpan"
        }
        detailRow(password, "Default") { "123456" }
        addButtonRow(
            password,
            listOf(
                Triple("Ubah Password", true) {
                    PasswordDialogs.change(this) { ok ->
                        if (ok) toast("Password API diubah")
                    }
                },
                Triple("Reset Password", false) {
                    PasswordDialogs.reset(this) { ok ->
                        toast(if (ok) "Password API dikembalikan ke 123456" else "Gagal reset password")
                    }
                }
            )
        )

        val ep = card("Daftar Endpoint")
        if (techMode()) {
            infoRow(ep, "Daftar Endpoint", mono = true) {
                "GET  /\nGET  /dashboard\nGET  /health\nGET  /status\n" +
                    "GET  /version\nGET  /stats\nGET  /config\nGET  /log\n" +
                    "GET  /apn\nGET  /band\n" +
                    "POST /refresh\nPOST /reboot\nPOST /airplane-test\n" +
                    "POST /adbkey\nPOST /config\nPOST /password\n" +
                    "POST /apn/save\nPOST /apn/delete\n" +
                    "POST /apn/select\nPOST /apn/restore\n" +
                    "POST /band/lock\nPOST /band/rat\nPOST /band/reset"
            }
        } else {
            row(ep, "Daftar Endpoint", "Aktifkan Mode Teknis untuk melihat daftar endpoint", { "Buka" }, accentValue = true) {
                openSettings()
            }
        }
    }
}
