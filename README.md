# Modem Agent

Aplikasi Android berbasis root/Magisk untuk pemulihan koneksi modem dan otomasi perangkat: pemulihan koneksi otomatis, kontrol jaringan, tethering USB, APN Manager, notifikasi Telegram/SMS, HTTP API lokal + dashboard, OTA, dan Doctor — menggantikan MacroDroid dan script modem lama dalam satu aplikasi.

> **Dukungan perangkat:** hanya perangkat yang tercantum di bagian **Tested on device** yang sudah diuji. Perangkat lain belum diuji dan tidak diklaim didukung; silakan sesuaikan sendiri di repo (lihat [CONTRIBUTING.md](CONTRIBUTING.md)).

## Fitur utama

- **Pemulihan koneksi otomatis + Mode Pemulihan** (Seimbang, Cepat Tanggap, Hemat): probe, Auto Mode Pesawat V1/V2, verifikasi data, retry/backoff, reboot terjadwal, jam tenang.
- **APN Manager** — kelola APN, preset operator, cadangan, pemulihan otomatis.
- **Kunci Band LTE (eksperimental)** & **Kunci Mode Jaringan** — MediaTek/EngineerMode/AT dan mode LTE/3G/2G.
- **Sharing USB (Tethering)** otomatis + pemulihan macet, **ADB & Remote** (ADB TCP, scrcpy).
- **Baterai & Suhu** — Auto Cut Charger, perlindungan termal, hemat daya.
- **Notifikasi Telegram & SMS**, **Akses API & Dashboard lokal** bertoken, **Keamanan & Konflik** + AI Scan, **Pembaruan Aplikasi** (OTA), **Backup & Config**.
- **Kesiapan Perangkat** — optimasi baterai, izin aplikasi, `WRITE_SECURE_SETTINGS`/appops, aktifkan izin via root, launcher Magisk `service.d`, izin pasang aplikasi OTA, cek Data Saver.
- Tema netral gelap, Bahasa Indonesia, Mode Teknis opsional (default nonaktif).

## Requirement & instalasi singkat

- Android 7.0+ (target saat ini API 25), root/Magisk, PC + ADB saat instalasi awal.
- JDK 17+ dan Android SDK 34 jika membangun dari source.

```bash
./scripts/build.sh
./scripts/install-adb.sh    # install APK, grant izin, kecualikan optimasi baterai, start service
```

Launcher boot dapat dipasang dari **Doctor → Kesiapan Perangkat → Pasang Launcher**.

## Tested on device

Samsung Galaxy J2 Prime (SM-G532G) — LineageOS 14.1 / Android 7.1.2, Build 5 MOD + boot.img auto-boot + 4G fix, Magisk.

## Dokumentasi

- [docs/FEATURES.md](docs/FEATURES.md) — fitur & konfigurasi
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — arsitektur & alur agent
- [docs/API.md](docs/API.md) — HTTP API & kontrol ADB
- [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) — masalah umum & solusi
- [docs/TEST_CHECKLIST.md](docs/TEST_CHECKLIST.md) — checklist uji manual
- [docs/RELEASE_SIGNING.md](docs/RELEASE_SIGNING.md) — release signing key & kebijakan rilis
- [CONTRIBUTING.md](CONTRIBUTING.md) — kontribusi & penyesuaian perangkat
- [CHANGELOG.md](CHANGELOG.md) — riwayat versi

## Versi & rilis

- **Versi stabil saat ini: `0.1.6.11`.**
- Perubahan kode rutin langsung di-push ke branch `main` **tanpa** menaikkan versi dan **tanpa** membuat tag/release GitHub.
- Menaikkan versi, membuat build rilis, dan menjadikan versi sebagai *latest*/*stable* hanya dilakukan maintainer setelah pengujian; tidak ada auto-release.
- `update.json` hanya diperbarui saat maintainer merilis versi baru.

## Kontribusi

Lihat [CONTRIBUTING.md](CONTRIBUTING.md). Tidak ada versi/branch khusus per perangkat; sesuaikan bagian yang device-specific langsung di repo lalu kirim PR.
