package com.modemagent.ui.manager

import android.content.Intent
import android.net.Uri
import com.modemagent.core.AgentState
import com.modemagent.core.ConfigStore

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

        val token = card("Token API", "Semua akses API wajib menyertakan token ini. Token dan pembuatannya diatur di Pengaturan › Layanan & Kredensial.")
        detailRow(token, "Token") {
            val t = ConfigStore.get().httpApiToken
            if (t.isBlank()) "Belum diatur" else "Tersimpan"
        }
        addButtonRow(
            token,
            listOf(
                Triple("Salin Token", false) { copyText("Token API", ConfigStore.get().httpApiToken) },
                Triple("Buka Pengaturan", false) { openSettings(credentials = true) }
            )
        )

        val ep = card("Daftar Alamat API")
        if (techMode()) {
            infoRow(ep, "Daftar Endpoint", mono = true) {
                "GET  /\nGET  /dashboard\nGET  /health\nGET  /status\n" +
                    "GET  /version\nGET  /stats\nGET  /config\nGET  /log\n" +
                    "GET  /apn\nGET  /band\n" +
                    "POST /refresh\nPOST /reboot\nPOST /airplane-test\n" +
                    "POST /adbkey\nPOST /config\n" +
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
