<img src="docs/assets/logo.png" alt="Logo Modem Agent" width="96" align="right" />

# Modem Agent

**Auto Recovery + otomasi perangkat Android berbasis root/Magisk.** Pengganti MacroDroid dan script modem lama: Auto Recovery, kontrol jaringan, APN Manager, Sharing USB, Internet via STB, notifikasi Telegram/SMS, HTTP API + Dashboard Web, OTA, dan Doctor.

<p>
  <img src="https://img.shields.io/badge/versi-0.2.0%20(stabil)-2F7DF6?style=flat-square" alt="Versi stabil 0.2.0" />
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%E2%80%9325)-3DDC84?style=flat-square" alt="Android 7.0+ (API 24-25)" />
  <img src="https://img.shields.io/badge/License-MIT-yellow.svg?style=flat-square" alt="Lisensi MIT" />
</p>

> Hanya perangkat di bagian **Tested on device** yang sudah diuji.

## Tangkapan layar

| Beranda | Menu |
|:---:|:---:|
| <img src="docs/screenshots/01_beranda.png" alt="Tab Beranda: status terhubung, aksi cepat, kartu ringkas, dan statistik" width="330"> | <img src="docs/screenshots/02_menu.png" alt="Tab Menu: grid fitur Modem Agent" width="330"> |
| **Aktivitas** | **Pengaturan** |
| <img src="docs/screenshots/03_aktivitas.png" alt="Tab Aktivitas: log aktivitas terbaru" width="330"> | <img src="docs/screenshots/04_pengaturan.png" alt="Tab Pengaturan: layanan, kredensial, aplikasi, backup, dan konfigurasi" width="330"> |

**Dashboard Web (HTTP API)**

<img src="docs/screenshots/05_dashboard_api.png" alt="Dashboard Web Modem Agent tab Sistem dan Doctor: informasi sistem, kesiapan perangkat 6/6, dan tombol aksi Doctor" width="720">

## Fitur

- **Auto Recovery & Mode Pemulihan** — Host Probe ICMP/TCP 443, preset **Seimbang / Cepat Tanggap / Hemat**, Auto Mode Pesawat V1/V2, retry/backoff, **Auto Reboot** terjadwal/eskalasi, **Jam Tenang**, grafik latensi & statistik 24 jam, Quick Settings tile **Refresh**.
- **Jaringan & Sinyal** — operator, mode jaringan, band, EARFCN, RSRP/RSRQ, **LTE Guard**, SIM data, riwayat IP, pemakaian data & kuota, **Lock Band LTE** eksperimental (AT/EngineerMode).
- **APN Manager** — daftar, tambah/ubah/hapus, pilih & terapkan, preset operator, backup/restore/ekspor/impor (maks 256 KB / 1000 entri), **Lock APN**.
- **Sharing USB** — **Auto Tethering** saat Auto Recovery, **Auto Restart** jika macet, monitor trafik data USB.
- **Internet via STB** — hanya traffic app ini lewat STB OpenWRT (table 100 + rule UID, peer STB dinamis); default nonaktif; butuh root, Sharing USB, inject STB; Tailscale STB wajib OFF; tidak mengubah pengaturan STB.
- **ADB & Remote** — perbaiki ADB, **Watchdog ADB**, **ADB TCP** (default port 5555), pasang kunci publik ADB, **Remote scrcpy** dari laptop lewat STB, broadcast ADB (`REFRESH`/`STATUS`/`START`/`STOP`).
- **Baterai & Suhu** — **Auto Cut Charger** (hysteresis), **Batas Suhu CPU** + jeda Auto Recovery, hemat daya saat boot, alert baterai rendah/charger dicabut.
- **Notifikasi Telegram & SMS** — event internet putus/pulih, pemulihan gagal, reboot, IP berubah, kuota, baterai/termal, fallback jaringan, tethering macet, Lock APN/Lock Band LTE; teruskan SMS ke Telegram; tes notifikasi.
- **HTTP API & Dashboard Web** — server JSON lokal berpassword (`X-Password`, default `123456`, hash PBKDF2 + salt), Dashboard Web 13 tab self-contained tanpa aset eksternal, rate limit 240 request/menit per IP. Detail endpoint dan batasan ada di [docs/API.md](docs/API.md).
- **Keamanan & Konflik** — blokir panggilan masuk, deteksi konflik script/modul Magisk/aplikasi/setting, backup + takeover, **AI Scan** (BYOK OpenAI-compatible) dengan whitelist.
- **OTA** — cek `update.json`, unduh via DownloadManager, verifikasi paket/versionCode/sertifikat, staging privat, buka penginstal sistem.
- **Backup & Config** — ekspor/impor konfigurasi JSON (dibatasi 256 KB), editor JSON di Mode Teknis, reset ke pengaturan bawaan.
- **Doctor & Kesiapan Perangkat** — cek root, izin runtime, `WRITE_SECURE_SETTINGS`/appops, optimasi baterai, launcher Magisk `service.d`, izin pasang aplikasi OTA, Data Saver, diagnosis APN/band/konflik.
- **UI** — tema gelap netral, Bahasa Indonesia, 4 tab (Beranda / Menu / Aktivitas / Pengaturan), log aktivitas humanis + log mentah di Mode Teknis.

## Kebutuhan

- Android **7.0+** (API 24; target saat ini API 25), root/Magisk.
- PC + ADB untuk instalasi awal dan izin istimewa.
- Build dari source: **JDK 17+** dan **Android SDK 34**.

## Instalasi & build

```bash
# build APK debug + unit test
./scripts/build.sh
# verifikasi lengkap: unit/Robolectric test + assembleDebug + lint
./scripts/verify.sh
# install APK debug + grant izin + kecualikan optimasi baterai + start service
./scripts/install-adb.sh
# build APK release (perlu signing/keystore.properties lokal)
./scripts/build.sh :app:assembleRelease
```

Launcher boot Magisk (`01-modem-agent.sh`) dipasang dari **Doctor → Kesiapan Perangkat → Pasang Launcher**. Detail signing & build rilis ada di [docs/RELEASE_SIGNING.md](docs/RELEASE_SIGNING.md).

## Mulai cepat

1. Pasang APK via `./scripts/install-adb.sh` atau APK rilis.
2. Buka **Doctor → Kesiapan Perangkat** dan selesaikan pemeriksaan (izin aplikasi, izin sistem tulis, optimasi baterai, launcher boot, izin pasang aplikasi).
3. Izinkan akses root Magisk saat diminta. Tanpa root, app berjalan dalam mode monitor + UI/HTTP.
4. Atur fitur di tab **Menu** (Auto Recovery, APN, Lock Band LTE, Sharing USB, ADB, baterai, notifikasi, HTTP API).
5. Tekan **Pulihkan Koneksi** di Beranda untuk uji manual, atau aktifkan agent untuk Auto Recovery otomatis.
6. Ubah password API default `123456` lewat **Menu → HTTP API & Dashboard → Password API** (atau Dashboard Web → **Pengaturan → Ubah Password API**). Server memakai HTTP plaintext; hanya untuk LAN/USB tether tepercaya.

## Konfigurasi

Semua pengaturan bisa diubah dari UI **Pengaturan** atau file `filesDir/config.json` (Backup & Config; editor JSON di Mode Teknis). Daftar field, default, dan validasinya ada di [docs/FEATURES.md](docs/FEATURES.md). Token Telegram, API key AI, dan password API disimpan di penyimpanan privat aplikasi; password API disimpan sebagai hash + salt dan tidak ditulis ke log/repo.

## HTTP API & Dashboard Web

Dashboard Web tersedia di `http://<ip-perangkat>:8080/` (port `httpApiPort`, toggle `httpApiEnabled`). Halaman self-contained tanpa CDN/font eksternal, 13 tab remote: status, jaringan, APN, band, Sharing USB/STB, ADB/remote, baterai, notifikasi, keamanan, pembaruan, sistem/Doctor, log, dan pengaturan.

Password default `123456`; semua endpoint selain `GET /`, `/dashboard`, dan `/health` memerlukan header `X-Password`. Ubah password lewat Dashboard Web atau APK; reset ke default hanya via APK. Body request maksimal 8 KB (umum) / 300 KB (config & import), rate limit 240 request/menit per IP; secret tidak pernah dikembalikan respons. Server memakai HTTP plaintext di LAN. Detail endpoint, kode status, dan risiko residual ada di [docs/API.md](docs/API.md).

## Struktur proyek

| Path | Isi |
|---|---|
| `app/src/main/java/com/modemagent/` | Source Kotlin: `core/` (service, config, stats, OTA, keamanan), `sys/` (root/aksi sistem), `net/` (HTTP API, full-remote `AgentApi`, Dashboard Web), `ui/` (activity/manager), `receiver/` |
| `app/src/main/res/` | Layout, drawable, string, tema |
| `app/src/test/java/com/modemagent/` | Unit & Robolectric test |
| `docs/` | Fitur, arsitektur, API, troubleshooting, checklist uji, screenshot |
| `scripts/` | `build.sh`, `verify.sh`, `install-adb.sh`, `01-modem-agent.sh` |
| `branding/` | Logo sumber |
| `update.json` | Metadata OTA |

## Tested on device

Samsung Galaxy J2 Prime (SM-G532G) — LineageOS 14.1 / Android 7.1.2, Build 5 MOD + boot.img auto-boot + 4G fix, Magisk.

## Dokumentasi

- [docs/FEATURES.md](docs/FEATURES.md) — fitur, konfigurasi, dan perilaku
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — arsitektur & alur kerja agent
- [docs/API.md](docs/API.md) — HTTP API, Dashboard Web & kontrol ADB
- [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) — masalah umum & solusi
- [docs/TEST_CHECKLIST.md](docs/TEST_CHECKLIST.md) — checklist uji manual
- [docs/RELEASE_SIGNING.md](docs/RELEASE_SIGNING.md) — release signing & build rilis
- [CONTRIBUTING.md](CONTRIBUTING.md) — panduan kontribusi & penyesuaian perangkat
- [CHANGELOG.md](CHANGELOG.md) — riwayat perubahan

## Kontribusi

Kontribusi lewat fork + pull request. Tidak ada branch/versi khusus per perangkat: sesuaikan bagian device-specific langsung di repo. Detail di [CONTRIBUTING.md](CONTRIBUTING.md).

## Lisensi

[MIT](LICENSE) © 2026 imcholis
