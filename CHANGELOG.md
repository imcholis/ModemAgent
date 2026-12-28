# Changelog

## 0.2.0 (2026-12-28)

- **HTTP API & Dashboard Web full-remote:** Dashboard Web self-contained 13 tab (Beranda, Jaringan, APN, Band, Sharing USB & STB, ADB & Remote, Baterai, Notifikasi, Keamanan, Pembaruan, Sistem & Doctor, Log, Pengaturan) tanpa aset eksternal. Endpoint baru setara fitur APK: recovery/preset, service/agent, network, APN preset/backup/import/guard, band engineer, tethering/STB, ADB TCP, power, notifications, security/AI, update, config export/import/reset, doctor, log humanis/export, system.
- **Keamanan API:** password API `X-Password` ber-hash PBKDF2-HMAC-SHA1 + salt; wajib password lama untuk ganti, reset hanya lewat APK; rate limit 240/menit/IP, body 8 KB/300 KB, secret tidak dipantulkan, `Cache-Control: no-store` untuk export/config.
- **Hardening:** update config atomik (`ConfigStore.mutateChecked`), verifikasi readback `NetworkGuard`, validasi respons `AiScanner` + redaksi kunci, error Telegram/APN jujur, status `403` konsisten untuk kegagalan root, cache `Takeover` hanya membuang item sukses, update APN tanpa password tidak mengosongkan password saat snapshot gagal.
- **Internet via STB:** hanya traffic UID app ini lewat STB OpenWRT (table 100 + `ip rule uidrange` priority 12000), deteksi otomatis `rndis0` + IP peer STB dari neighbor/ARP, toggle default nonaktif di **Sharing USB**, status live + error, cleanup saat off/Sharing USB mati, reapply setelah Sharing USB. Butuh root, Sharing USB aktif, dan inject STB.
- **Remote scrcpy:** perintah di **ADB & Remote** memakai `RadioInfo.lanIp()` + `adbTcpPort` (default 5555): `adb connect <host>:<port>` lalu `scrcpy -s <host>:<port> --force-adb-forward`. Port `0` mematikan listener via `AdbHealth.disableTcp`.
- **Kualitas:** 335 unit/Robolectric test, 0 lint error; test parser Internet via STB, field config, UI ADB & Remote, API/dashboard, dan atomisitas config.

## 0.1.7 (2026-12-25)

- **Root:** deteksi ulang akses root otomatis tanpa restart app — service cek ulang tiap 30 detik, Doctor cek fresh, layar manager cek ulang saat resume dan sinkron dengan state service; izin Magisk setelah app start langsung terbaca.
- **Kualitas:** 258 unit/Robolectric test, 0 lint error.

## 0.1.6.11 (2026-12-24) — Stabil

- **Rebrand:** aplikasi menjadi **Modem Agent** dengan `applicationId` `com.modemagent`; embel-embel perangkat dihapus kecuali bagian *Tested on device*. Panduan porting diganti dengan [CONTRIBUTING.md](CONTRIBUTING.md) (penyesuaian perangkat dilakukan langsung di repo, tanpa versi porting terpisah).
- **Fitur:** Auto Recovery + Mode Pemulihan, APN Manager, LTE Guard, Lock Band LTE (eksperimental), USB tethering + Auto Restart, baterai & suhu, notifikasi Telegram/SMS, HTTP API + Dashboard Web, Keamanan & Konflik + AI Scan, OTA, Backup & Config, Doctor.
- **Audit & hardening:** deteksi root tahan warning linker Android 7.1; APN Manager memakai `getContentProviderExternal`; timeout perintah `settings` 10 dtk; deteksi konflik script berbasis isi; `adbTcpPort=0` mematikan listener; power saver sekali per boot + cek layar; import APN dan respons AI dibatasi; OTA staging di background; HTTP API token header-only, `GET /config` tanpa secret; URL dashboard/scrcpy memakai IP LAN/USB; fallback tethering menjaga `adb`; spawn `su` dikurangi; validasi config import.
- **Dokumentasi:** README ditulis ulang dengan logo, 4 screenshot full-page, daftar fitur, mulai cepat, struktur proyek, lisensi MIT.
- **Signing:** release key baru `signing/modem-agent-release.jks` (CN=Modem Agent, RSA 4096) untuk identitas `com.modemagent`; release key lama untuk package lama.
