<img src="docs/assets/logo.png" alt="Logo Modem Agent" width="96" align="right" />

# Modem Agent

**Pemulihan koneksi modem otomatis & otomasi perangkat Android berbasis root/Magisk.** Menggantikan MacroDroid dan script modem lama dalam satu aplikasi: pemulihan koneksi, kontrol jaringan, tethering USB, APN Manager, notifikasi Telegram/SMS, HTTP API lokal + dashboard web full-remote, OTA, dan Doctor.

<p>
  <img src="https://img.shields.io/badge/versi-0.2.0%20(stabil)-2F7DF6?style=flat-square" alt="Versi stabil 0.2.0" />
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%E2%80%9325)-3DDC84?style=flat-square" alt="Android 7.0+ (API 24-25)" />
  <img src="https://img.shields.io/badge/License-MIT-yellow.svg?style=flat-square" alt="Lisensi MIT" />
</p>

> Hanya perangkat yang tercantum di bagian **Tested on device** yang telah diuji.

## Tangkapan layar

| Beranda | Menu |
|:---:|:---:|
| <img src="docs/screenshots/01_beranda.png" alt="Tab Beranda: status terhubung, aksi cepat, kartu ringkas, dan statistik" width="330"> | <img src="docs/screenshots/02_menu.png" alt="Tab Menu: grid lengkap fitur Modem Agent" width="330"> |
| **Aktivitas** | **Pengaturan** |
| <img src="docs/screenshots/03_aktivitas.png" alt="Tab Aktivitas: log aktivitas terbaru yang mudah dibaca" width="330"> | <img src="docs/screenshots/04_pengaturan.png" alt="Tab Pengaturan: layanan, kredensial, aplikasi, cadangan, dan konfigurasi" width="330"> |

**Dashboard web (API)**

<img src="docs/screenshots/05_dashboard_api.png" alt="Dashboard web Modem Agent tab Sistem dan Doctor: informasi sistem, kesiapan perangkat 6/6, dan tombol aksi Doctor" width="720">

## Fitur lengkap

- **Pemulihan koneksi otomatis & Mode Pemulihan** — probe host kustom (ICMP/TCP 443), preset **Seimbang / Cepat Tanggap / Hemat**, Auto Mode Pesawat V1/V2, durasi hold, tunggu data, retry/backoff, eskalasi reboot, jadwal reboot harian, jam tenang, grafik latensi & statistik 24 jam, Quick Settings tile **Refresh**.
- **Jaringan & Sinyal** — operator, jenis jaringan, band, EARFCN, RSRP/RSRQ, LTE guard & Kunci Mode Jaringan, pemilihan SIM data, riwayat alamat IP, pemakaian data & peringatan kuota, **Kunci Band LTE** eksperimental (AT/EngineerMode).
- **APN Manager** — daftar, tambah/edit/hapus/pilih + terapkan ulang koneksi, preset operator, backup/restore/ekspor/impor (maks 256 KB / 1000 entri), guard pemulihan APN otomatis.
- **Sharing USB (Tethering)** — aktif otomatis saat pemulihan, pemulihan tethering macet (batas menit), monitor trafik data USB.
- **Internet via STB (khusus app)** — route hanya traffic app ini lewat STB OpenWRT (table 100 + rule UID, IP peer STB dinamis), default nonaktif, butuh root/Sharing USB/inject STB, Tailscale STB wajib off; tidak mengubah pengaturan STB.
- **ADB & Remote** — perbaiki ADB/watchdog, ADB lewat TCP (default port 5555), pasang kunci publik ADB, perintah `adb connect` + `scrcpy --force-adb-forward` untuk kontrol layar dari laptop lewat STB, kontrol broadcast ADB (`REFRESH`/`STATUS`/`START`/`STOP`).
- **Baterai & Suhu** — Auto Cut Charger dengan hysteresis (batas atas/bawah + interval), batas suhu CPU & jeda pemulihan saat panas, hemat daya saat boot (sekali per boot), peringatan baterai rendah/charger dicabut.
- **Notifikasi Telegram & SMS** — event internet putus/pulih, pemulihan gagal, reboot, IP berubah, kuota, baterai/termal, fallback jaringan, tethering macet, APN/band guard; teruskan SMS ke Telegram; tes notifikasi; sakelar alert terpusat.
- **Akses API & Dashboard** — server HTTP JSON lokal berpassword (`X-Password`, default `123456`, hash PBKDF2-HMAC-SHA1 + salt), dashboard web self-contained 13 tab tanpa CDN/font eksternal, rate limit 240 request/menit per IP; ubah password via dashboard/APK dengan konfirmasi password lama, reset hanya via APK; endpoint lama (status, config, log, stats, version, refresh, reboot, airplane-test, adbkey, APN, band) plus endpoint full-remote (recovery/preset, service/agent, network, APN preset/backup/import/guard, band engineer, tethering/STB, ADB TCP, power, notifications, security/AI, update, config export/import/reset, doctor, log humanis/export, system). Detail di [docs/API.md](docs/API.md).
- **Keamanan & Konflik** — blokir panggilan masuk, deteksi konflik script/modul Magisk/aplikasi/setting, backup + ambil alih, **AI Scan** (BYOK OpenAI-compatible) dengan validasi whitelist.
- **Pembaruan Aplikasi (OTA)** — cek `update.json`, unduh via DownloadManager, verifikasi nama paket/versionCode/sertifikat, staging privat, lalu buka penginstal sistem.
- **Backup & Config** — ekspor/impor konfigurasi JSON (dibatasi), editor JSON di Mode Teknis, reset ke pengaturan bawaan.
- **Kesiapan Perangkat & Doctor** — cek root, izin runtime, `WRITE_SECURE_SETTINGS`/appops, optimasi baterai, launcher Magisk `service.d`, izin pasang aplikasi OTA, Data Saver, serta diagnosis APN/band/konflik.
- **UI/UX** — tema netral gelap, Bahasa Indonesia, 4 tab (Beranda / Menu / Aktivitas / Pengaturan), log aktivitas humanis + log mentah di Mode Teknis.

## Requirement

- Android **7.0+** (API 24; target saat ini API 25), root/Magisk.
- PC + ADB untuk instalasi awal dan pemberian izin istimewa.
- Untuk membangun dari source: **JDK 17+** dan **Android SDK 34**.

## Instalasi & build

```bash
# build APK debug + jalankan unit test
./scripts/build.sh

# verifikasi lengkap: unit/Robolectric test + assembleDebug + lint
./scripts/verify.sh

# install APK debug + grant izin + kecualikan optimasi baterai + start service
./scripts/install-adb.sh

# build APK release (perlu signing/keystore.properties lokal)
./scripts/build.sh :app:assembleRelease
```

Launcher boot Magisk (`01-modem-agent.sh`) dapat dipasang dari **Doctor → Kesiapan Perangkat → Pasang Launcher**. Detail signing & build rilis ada di [docs/RELEASE_SIGNING.md](docs/RELEASE_SIGNING.md).

## Quick start

1. Build dan pasang APK dengan `./scripts/install-adb.sh` (atau pasang APK release).
2. Buka **Modem Agent**, lalu buka **Doctor → Kesiapan Perangkat** dan selesaikan pemeriksaan (izin aplikasi, izin sistem tulis, optimasi baterai, launcher boot, izin pasang aplikasi).
3. Berikan akses root Magisk saat diminta. Tanpa root, aplikasi tetap berjalan dalam mode monitor + UI/HTTP.
4. Atur fitur di tab **Menu** sesuai kebutuhan (pemulihan, APN, band, tethering, ADB, baterai, notifikasi, API).
5. Tekan **Pulihkan Koneksi** di Beranda untuk uji manual, atau aktifkan agent agar pemulihan berjalan otomatis.
6. Sebelum membuka akses dari jaringan lain, ubah password API default `123456` lewat **Menu → Akses API & Dashboard → Password API** (atau dashboard → **Pengaturan → Ubah Password API**). Server memakai HTTP plaintext; gunakan hanya di LAN/USB tether tepercaya.

## Konfigurasi

Semua pengaturan dapat diubah dari UI **Pengaturan** atau file `filesDir/config.json` (ekspor/impor lewat menu Backup & Config; editor JSON tersedia di Mode Teknis). Kelompok field utama: `enabled`, `hosts`, `probeIntervalMs`, `probeTimeoutMs`, `failuresBeforeRefresh`, `airplaneMode`, `airplaneHoldMs`, `dataWaitMs`, `refreshAttempts`, `postRefreshBackoffMs`, `escalateReboot`, `rebootCooldownMs`, `rebootHour`, `autoReboot`, `quietHours*`, `lteGuardEnabled`, `ltePreferredMode`, `dataSimIndex`, `dataQuotaMb`, `dataAlert*`, `apnGuard*`, `bandLock*`, `bandAt*`, `autoTether`, `tether*`, `stbRoutingEnabled`, `adbWatchdog`, `adbTcpPort`, `battery*`, `thermal*`, `powerSaverOnBoot`, `rejectCalls`, `signalAlertEnabled`, `telegram*`, `smsForwardEnabled`, `httpApi*`, `aiBaseUrl`, `aiApiKey`, `aiModel`, `updateUrl`, `logMaxBytes`, `bootDelayMs`, `techMode`. Daftar lengkap field, default, dan validasinya ada di [docs/FEATURES.md](docs/FEATURES.md). Token Telegram, API key AI, dan password API disimpan di penyimpanan privat aplikasi; password API disimpan sebagai hash + salt dan tidak ditulis ke log/repo.

## API & dashboard

Dashboard web tersedia di `http://<ip-perangkat>:8080/` (port `httpApiPort`, toggle `httpApiEnabled`). Halaman self-contained tanpa CDN/font eksternal dan berisi 13 tab remote untuk status, jaringan, APN, band, tethering/STB, ADB/remote, baterai, notifikasi, keamanan, pembaruan, sistem/Doctor, log, dan pengaturan.

Password default `123456`; semua endpoint selain `GET /`, `/dashboard`, dan `/health` memerlukan header `X-Password`. Ubah password lewat dashboard (**Pengaturan → Ubah Password API**) atau APK dengan konfirmasi password lama; reset ke default hanya via APK. Body request dibatasi 8 KB (umum) / 300 KB (config & import), rate limit 240 request/menit per IP, dan secret (hash password, token Telegram, API key AI, password APN) tidak pernah dikembalikan respons. Server memakai HTTP plaintext di LAN — gunakan hanya di jaringan tepercaya. Ringkasan endpoint, kode status, dan risiko residual ada di [docs/API.md](docs/API.md).

## Struktur project

| Path | Isi |
|---|---|
| `app/src/main/java/com/modemagent/` | Source Kotlin: `core/` (service, config, stats, OTA, keamanan), `sys/` (root/aksi sistem), `net/` (HTTP API, full-remote `AgentApi`, dashboard web), `ui/` (activity/manager), `receiver/` |
| `app/src/main/res/` | Layout, drawable, string, tema |
| `app/src/test/java/com/modemagent/` | Unit & Robolectric test (termasuk harness screenshot) |
| `docs/` | Dokumentasi fitur, arsitektur, API, troubleshooting, checklist uji, screenshot |
| `scripts/` | `build.sh`, `verify.sh`, `install-adb.sh`, `01-modem-agent.sh` |
| `design-system/` | Token & panduan desain dashboard web |
| `branding/` | Logo sumber |
| `update.json` | Metadata pembaruan aplikasi |

## Tested on device

Samsung Galaxy J2 Prime (SM-G532G) — LineageOS 14.1 / Android 7.1.2, Build 5 MOD + boot.img auto-boot + 4G fix, Magisk.

## Dokumentasi

- [docs/FEATURES.md](docs/FEATURES.md) — fitur, konfigurasi, dan perilaku
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — arsitektur & alur kerja agent
- [docs/API.md](docs/API.md) — HTTP API, dashboard web & kontrol ADB
- [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) — masalah umum & solusi
- [docs/TEST_CHECKLIST.md](docs/TEST_CHECKLIST.md) — checklist uji manual
- [docs/RELEASE_SIGNING.md](docs/RELEASE_SIGNING.md) — release signing & build rilis
- [CONTRIBUTING.md](CONTRIBUTING.md) — panduan kontribusi & penyesuaian perangkat
- [CHANGELOG.md](CHANGELOG.md) — riwayat perubahan

## Kontribusi

Kontribusi terbuka lewat fork + pull request. Tidak ada versi/branch khusus per perangkat: sesuaikan bagian device-specific langsung di repo. Detail ada di [CONTRIBUTING.md](CONTRIBUTING.md).

## Lisensi

[MIT](LICENSE) © 2026 imcholis
