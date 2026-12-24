package com.modemagent.ui.manager

import android.content.Intent
import android.net.Uri
import android.text.InputType
import com.google.android.material.button.MaterialButton
import com.modemagent.core.ApkInstall
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.core.Updater
import com.modemagent.sys.DeviceProvisioner

/** Manager Pembaruan Aplikasi. */
class UpdateManagerActivity : BaseManagerActivity() {
    private var lastUpdateUrl = ""
    private var updateResult = "Belum dicek — tekan Cek Pembaruan"
    private var otaDownloadId = -1L
    private var otaExpectedVersionCode = -1
    private var btnOpenRelease: MaterialButton? = null
    private var btnInstall: MaterialButton? = null

    private val otaWatcher = object : Runnable {
        override fun run() {
            val id = otaDownloadId
            if (id < 0 || isFinishing || isDestroyed) return
            if (ApkInstall.isComplete(this@UpdateManagerActivity, id)) {
                otaDownloadId = -1L
                if (!DeviceProvisioner.unknownSourcesAllowed(this@UpdateManagerActivity)) {
                    updateResult = "Izin pasang aplikasi belum aktif — buka Pengaturan Izin Pasang lalu ulangi."
                    openUnknownSources()
                    return
                }
                updateResult = "Unduhan selesai — menyalin & verifikasi APK…"
                val activity = this@UpdateManagerActivity
                val expectedCode = otaExpectedVersionCode
                runTask(
                    block = {
                        val downloaded = ApkInstall.downloadedFile(activity)
                        val staged = ApkInstall.stageForInstall(activity, downloaded)
                        try {
                            downloaded.delete()
                        } catch (_: Throwable) {
                        }
                        val file = staged.first
                        if (file == null) {
                            null to "APK ditolak: ${staged.second ?: "gagal menyalin APK"}"
                        } else {
                            val verifyError = ApkInstall.verifyDownloadedApk(activity, file, expectedCode)
                            if (verifyError != null) {
                                try {
                                    file.delete()
                                } catch (_: Throwable) {
                                }
                                null to "APK ditolak: $verifyError"
                            } else {
                                file to null
                            }
                        }
                    },
                    onDone = { staged ->
                        val file = staged.first
                        if (file == null) {
                            updateResult = staged.second ?: "APK ditolak"
                        } else {
                            updateResult = "APK terverifikasi — membuka penginstal aplikasi…"
                            if (!ApkInstall.installVerified(activity, file)) {
                                updateResult = "Gagal membuka penginstal — buka Pengaturan Izin Pasang lalu coba lagi"
                            }
                        }
                    }
                )
            } else if (ApkInstall.isFailed(this@UpdateManagerActivity, id)) {
                otaDownloadId = -1L
                updateResult = "Unduhan gagal — coba tombol Buka Rilis."
            } else {
                main.postDelayed(this, 1_000L)
            }
        }
    }

    override fun title(): String = "Pembaruan Aplikasi"

    override fun subtitle(): String = "Cek versi terbaru dan pembaruan"

    override fun buildContent() {
        val info = card("Versi Aplikasi")
        detailRow(info, "Versi Terpasang") { Updater.currentVersionName() }
        if (techMode()) {
            detailRow(info, "Kode Versi") { Updater.currentVersionCode().toString() }
            row(info, "Alamat Pembaruan", "Ketuk untuk mengubah alamat", { ConfigStore.get().updateUrl.ifBlank { "Belum diatur" } }) {
                editDialog(
                    title = "Alamat Pembaruan",
                    initial = ConfigStore.get().updateUrl,
                    hint = "https://.../update.json",
                    inputType = InputType.TYPE_CLASS_TEXT,
                    validator = { v -> if (v.isNotBlank() && !Config.isValidHttpUrl(v)) "Alamat harus http:// atau https:// yang valid" else null }
                ) { v -> saveConfig { it.copy(updateUrl = v) } }
            }
        }
        detailRow(info, "Izin Pasang Aplikasi") {
            if (DeviceProvisioner.unknownSourcesAllowed(this@UpdateManagerActivity)) "Diizinkan" else "Belum diizinkan"
        }
        infoRow(info, "Status Pembaruan") { updateResult }
        addButton(info, "Cek Pembaruan", primary = true) { checkUpdate() }
        val actions = addButtonRow(
            info,
            listOf(
                Triple("Buka Rilis", false) { openUpdateLink() },
                Triple("Unduh & Pasang", false) { otaInstall() }
            )
        )
        btnOpenRelease = actions.getOrNull(0)
        btnInstall = actions.getOrNull(1)
        btnOpenRelease?.isEnabled = false
        btnInstall?.isEnabled = false
        addButton(info, "Pengaturan Izin Pasang", primary = false) { openUnknownSources() }
        infoRow(info, "Catatan") { "Pembaruan diunduh ke penyimpanan aplikasi lalu penginstal Android akan dibuka." }
    }

    private fun openUnknownSources() {
        if (!DeviceProvisioner.openUnknownSourcesSettings(this)) {
            toast("Buka Pengaturan › Keamanan › Sumber tidak dikenal")
        }
    }

    private fun checkUpdate() {
        val url = ConfigStore.get().updateUrl.trim()
        if (url.isBlank()) {
            updateResult = "Alamat pembaruan kosong."
            return
        }
        updateResult = "Memeriksa pembaruan…"
        runTask(block = { Updater.fetch(url) }, onDone = { fetched ->
            if (fetched == null) {
                updateResult = "Gagal memeriksa pembaruan — alamat tidak bisa diakses."
            } else if (Updater.isNewer(Updater.currentVersionCode(), fetched.versionCode)) {
                lastUpdateUrl = if (fetched.apkUrl.isNotBlank()) fetched.apkUrl else url
                otaExpectedVersionCode = fetched.versionCode
                val notes = if (fetched.notes.isNotBlank()) "\n${fetched.notes}" else ""
                updateResult = "Pembaruan tersedia: versi ${fetched.versionName}$notes"
                btnOpenRelease?.isEnabled = true
                btnInstall?.isEnabled = true
            } else {
                otaExpectedVersionCode = -1
                updateResult = "Sudah memakai versi terbaru (${Updater.currentVersionName()})."
            }
        })
    }

    private fun openUpdateLink() {
        var url = lastUpdateUrl
        if (url.isBlank()) url = ConfigStore.get().updateUrl.trim()
        if (url.isBlank()) {
            toast("Alamat pembaruan kosong")
            return
        }
        if (!ApkInstall.isHttpUrl(url)) {
            toast("Alamat rilis tidak valid")
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (t: Throwable) {
            toast("Tidak ada browser: ${t.message}")
        }
    }

    private fun otaInstall() {
        val url = lastUpdateUrl
        val path = url.substringBefore('?').substringBefore('#')
        if (!ApkInstall.isHttpUrl(url) || !path.endsWith(".apk", ignoreCase = true)) {
            updateResult = "Tekan Cek Pembaruan terlebih dahulu untuk mendapatkan tautan APK."
            return
        }
        main.removeCallbacks(otaWatcher)
        val id = ApkInstall.download(this, url)
        if (id < 0) {
            updateResult = "Gagal memulai unduhan — coba tombol Buka Rilis."
            return
        }
        otaDownloadId = id
        updateResult = "Mengunduh pembaruan… (lihat notifikasi di status bar)"
        main.postDelayed(otaWatcher, 1_000L)
    }
}
