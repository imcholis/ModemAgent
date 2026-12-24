package com.modemagent.ui.manager

import android.Manifest
import android.content.Intent
import com.modemagent.core.ConfigStore
import com.modemagent.core.Doctor
import com.modemagent.core.Notifier
import com.modemagent.core.Telegram
import com.modemagent.ui.ApnActivity

/** Pusat notifikasi: semua pengaturan alert Telegram dan SMS dikumpulkan di sini. */
class NotificationManagerActivity : BaseManagerActivity() {
    override fun title(): String = "Notifikasi"

    override fun subtitle(): String {
        val cfg = ConfigStore.get()
        val tg = if (Telegram.isConfigured(cfg.telegramBotToken, cfg.telegramChatId)) "Telegram siap" else "Telegram belum diatur"
        return "$tg · ${if (cfg.telegramNotifyEnabled) "aktif" else "nonaktif"}"
    }

    override fun buildContent() {
        val c = ConfigStore.get()

        val service = card("Layanan Telegram")
        detailRow(service, "Status") {
            val cfg = ConfigStore.get()
            if (Telegram.isConfigured(cfg.telegramBotToken, cfg.telegramChatId)) "Siap mengirim notifikasi"
            else "Token bot dan Chat ID belum lengkap"
        }
        row(service, "Atur Token & Chat ID", "Buka Layanan & Kredensial di Pengaturan", { "Buka" }, accentValue = true) {
            openSettings(credentials = true)
        }

        val general = card("Umum")
        switchSave(general, "Aktifkan Notifikasi Telegram", "Sakelar utama untuk semua notifikasi", c.telegramNotifyEnabled) { cfg, on ->
            cfg.copy(telegramNotifyEnabled = on)
        }
        addButton(general, "Kirim Tes Notifikasi", primary = false) {
            runTask(block = { Notifier.test() }, onDone = { ok ->
                toast(if (ok) "Tes notifikasi terkirim" else "Gagal mengirim — periksa token dan Chat ID di Pengaturan")
            })
        }

        val internet = card("Internet & Pemulihan", "Dikirim otomatis saat notifikasi Telegram aktif.")
        row(internet, "Internet Terputus", "Saat koneksi terdeteksi putus", { "" })
        row(internet, "Internet Pulih", "Saat koneksi kembali normal", { "" })
        row(internet, "Pemulihan Gagal", "Saat percobaan pemulihan gagal", { "" })
        row(internet, "Perangkat Mulai Ulang", "Saat perangkat dinyalakan ulang otomatis", { "" })
        row(internet, "Alamat IP Berubah", "Saat alamat IP modem berubah", { "" })

        val power = card("Baterai & Suhu")
        switchSave(power, "Baterai Rendah & Charger Dicabut", "Kirim notifikasi saat baterai rendah atau charger dicabut", c.batteryAlertEnabled) { cfg, on ->
            cfg.copy(batteryAlertEnabled = on)
        }
        row(power, "Batas Baterai Rendah", "Persen baterai untuk peringatan", { "${ConfigStore.get().batteryAlertLowPct}%" }) {
            intDialog("Ambang Baterai Rendah (%)", ConfigStore.get().batteryAlertLowPct, 5..95) { n ->
                saveConfig { it.copy(batteryAlertLowPct = n) }
            }
        }
        switchSave(power, "Suhu CPU Panas / Normal", "Kirim notifikasi saat suhu CPU melewati batas di menu Baterai & Suhu", c.thermalAlertEnabled) { cfg, on ->
            cfg.copy(thermalAlertEnabled = on)
        }

        val network = card("Jaringan & Data")
        switchSave(network, "Jaringan Turun ke 3G/2G", "Kirim notifikasi saat modem turun dari 4G ke 3G/2G", c.signalAlertEnabled) { cfg, on ->
            cfg.copy(signalAlertEnabled = on)
        }
        switchSave(network, "Peringatan Kuota Data", "Kirim notifikasi saat pemakaian data mendekati atau melewati kuota", c.dataAlertEnabled) { cfg, on ->
            cfg.copy(dataAlertEnabled = on)
        }
        row(network, "Batas Peringatan Kuota", "Persen dari kuota bulanan", { "${ConfigStore.get().dataAlertPct}%" }) {
            intDialog("Ambang Peringatan Kuota (%)", ConfigStore.get().dataAlertPct, 10..95) { n ->
                saveConfig { it.copy(dataAlertPct = n) }
            }
        }
        row(network, "Tethering Macet", "Ikuti fitur Pulihkan Otomatis di Sharing USB", { "Atur" }, accentValue = true) {
            startActivity(Intent(this, TetheringManagerActivity::class.java))
        }
        row(network, "APN Dipulihkan", "Ikuti fitur Pulihkan APN Otomatis", { "Atur" }, accentValue = true) {
            startActivity(Intent(this, ApnActivity::class.java))
        }
        row(network, "Kunci Band LTE", "Ikuti fitur Pulihkan Kunci Otomatis", { "Atur" }, accentValue = true) {
            startActivity(Intent(this, BandLockActivity::class.java))
        }

        val sms = card("SMS ke Telegram")
        switchSave(sms, "Teruskan SMS ke Telegram", "Kirim SMS yang masuk ke chat Telegram", c.smsForwardEnabled) { cfg, on ->
            cfg.copy(smsForwardEnabled = on)
        }
        infoRow(sms, "Izin SMS") {
            if (Doctor.hasPerm(this, Manifest.permission.RECEIVE_SMS)) "Izin SMS sudah diberikan"
            else "Izin SMS belum diberikan"
        }
        if (!Doctor.hasPerm(this, Manifest.permission.RECEIVE_SMS)) {
            addButton(sms, "Minta Izin SMS", primary = false) {
                requestPermissions(arrayOf(Manifest.permission.RECEIVE_SMS), 201)
            }
        }
    }
}
