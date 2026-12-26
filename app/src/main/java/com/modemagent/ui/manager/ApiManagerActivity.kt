package com.modemagent.ui.manager

import android.content.Intent
import android.net.Uri
import com.modemagent.core.AgentState
import com.modemagent.core.ConfigStore
import com.modemagent.ui.PasswordDialogs

/** Manager Akses API & Dashboard lokal. */
class ApiManagerActivity : BaseManagerActivity() {
    override fun title(): String = "Akses API & Dashboard"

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
        val api = card("Server API Lokal")
        switchSave(api, "Aktifkan Server API Lokal", "Server lokal untuk dashboard dan otomasi di jaringan yang sama", c.httpApiEnabled) { cfg, on ->
            cfg.copy(httpApiEnabled = on)
        }
        row(api, "Port", "Port server untuk dashboard dan API", { ConfigStore.get().httpApiPort.toString() }) {
            intDialog("Port Server API", ConfigStore.get().httpApiPort, 1024..65_535) { n ->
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

        val password = card("Password API", "Semua akses API wajib menyertakan password ini lewat header X-Password. Default 123456; ubah dari sini atau dashboard.")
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

        val ep = card("Daftar Alamat API")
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
            row(ep, "Daftar Alamat API", "Aktifkan Mode Teknis untuk melihat daftar alamat API", { "Buka" }, accentValue = true) {
                openSettings()
            }
        }
    }
}
