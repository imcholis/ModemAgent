# Changelog

## Belum Dirilis

- **Internet via STB (khusus app):** routing traffic UID app ini sendiri lewat STB OpenWRT memakai table 100 + `ip rule uidrange` priority 12000 (sebelum rule fwmark netd 13000/19000), deteksi otomatis `rndis0` + IP peer STB dinamis dari neighbor/ARP, toggle default nonaktif di **Sharing USB** dengan dialog konfirmasi dan peringatan Tailscale, status live + error, integrasi lifecycle `AgentService` (ensure berkala, cleanup saat off/tethering mati, reapply setelah tethering). Butuh root, Sharing USB aktif, dan inject STB; tidak mengubah konfigurasi STB.
- **Remote scrcpy via ADB TCP lewat STB:** perintah di menu **ADB & Remote** memakai host `RadioInfo.lanIp()` (rndis0 `192.168.42.129`) + port config (`adbTcpPort`, default 5555): `adb connect <host>:<port>` lalu `scrcpy -s <host>:<port> --force-adb-forward` (adb reverse tidak berfungsi di Android 7.1.2 ini). Keterangan Tailscale STB off, ADB USB putus sementara, dan authorization pertama; perubahan port ke 0 langsung mematikan listener via `AdbHealth.disableTcp`; referensi skrip lama dihapus; dokumentasi alur laptop → STB → HP:5555 ditambahkan.
- **Kualitas:** unit test parser routing STB, test field config, Robolectric test kartu STB dan UI ADB & Remote (`TetheringStbUiTest`, `AdbRemoteUiTest`).

## 0.1.7 (2026-12-25)

- **Root:** deteksi ulang akses root otomatis tanpa restart app — service mengecek ulang tiap 30 detik, Doctor selalu cek fresh, layar manager cek ulang saat resume dan sinkron dengan state service; izin Magisk yang diberikan setelah app start langsung terbaca.
- **Kualitas:** 258 unit/Robolectric test, 0 lint error.

## 0.1.6.11 (2026-12-24) — Stabil

- **Rebrand:** aplikasi menjadi **Modem Agent** dengan `applicationId` `com.modemagent`; seluruh embel-embel perangkat dihapus kecuali bagian *Tested on device*. Panduan porting diganti dengan [CONTRIBUTING.md](CONTRIBUTING.md) (penyesuaian perangkat dilakukan langsung di repo, tanpa versi porting terpisah).
- **Fitur:** pemulihan koneksi otomatis + Mode Pemulihan, APN Manager, Kunci Mode Jaringan, Kunci Band LTE (eksperimental), USB tethering + pemulihan macet, baterai & suhu, notifikasi Telegram/SMS, HTTP API + dashboard, Keamanan & Konflik + AI Scan, OTA, Backup & Config, Kesiapan Perangkat.
- **Audit & hardening:** deteksi root tahan warning linker Android 7.1; APN Manager memakai `getContentProviderExternal`; timeout perintah `settings` 10 dtk; deteksi konflik script berbasis isi; `adbTcpPort=0` benar-benar mematikan listener; power saver sekali per boot + cek layar; import APN dan respons AI dibatasi; OTA staging di background; HTTP API token header-only, `GET /config` tanpa secret, token minimal 16 karakter; URL dashboard/scrcpy memakai IP LAN/USB; fallback tethering menjaga `adb`; spawn `su` dikurangi; validasi config import.
- **Landing page & dokumentasi:** README ditulis ulang sebagai landing page (logo, 4 screenshot full-page Beranda/Menu/Aktivitas/Pengaturan, daftar fitur lengkap, quick start, struktur project), lisensi MIT, dan pembersihan dokumen.
- **Kualitas:** 258 unit/Robolectric test, 0 lint error. Ditandatangani release key baru `signing/modem-agent-release.jks` (CN=Modem Agent, RSA 4096) untuk identitas `com.modemagent`.
