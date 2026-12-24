# Fitur & Konfigurasi

Modem Agent menggabungkan kebutuhan pemulihan koneksi dan otomasi modem dalam satu aplikasi root.

## Fitur
- **Pemulihan koneksi & Mode Pemulihan** — probe host, Auto Mode Pesawat V1 (Android 7) / V2, tunggu data, auto tethering, retry/backoff, reboot eskalasi, jadwal mulai ulang, jam tenang, preset Seimbang/Cepat Tanggap/Hemat.
- **Sharing USB (Tethering)** — aktif saat pemulihan, pemulihan macet, monitor trafik.
- **ADB & Remote** — perbaiki ADB, ADB TCP, kunci publik, perintah scrcpy.
- **Baterai & Suhu** — Auto Cut Charger (hysteresis), perlindungan suhu CPU, hemat daya saat boot.
- **Jaringan & Band** — info seluler, Kunci Mode Jaringan, SIM data, kuota & peringatan, riwayat IP, Kunci Band LTE eksperimental (MediaTek/EngineerMode/AT).
- **APN Manager** — baca/ubah/preset/cadangan/pemulihan APN otomatis.
- **Notifikasi** — Telegram + teruskan SMS; sakelar alert terpusat.
- **Akses API & Dashboard** — server lokal bertoken (JSON + dashboard web).
- **Keamanan & Konflik** — blokir panggilan, deteksi konflik pengaturan lama, ambil alih, AI Scan (BYOK).
- **Pembaruan Aplikasi** — cek update.json, unduh & pasang OTA.
- **Backup & Config** — ekspor/impor JSON; editor JSON di Mode Teknis.
- **Kesiapan Perangkat** — optimasi baterai, izin runtime, `WRITE_SECURE_SETTINGS` + appops, aktifkan izin via root, launcher Magisk `service.d`, izin pasang aplikasi OTA, cek Data Saver.

## Konfigurasi
`filesDir/config.json` (dapat diedit lewat Backup & Config / editor JSON Mode Teknis). Field utama: `hosts`, `probeIntervalMs`, `probeTimeoutMs`, `failuresBeforeRefresh`, `airplaneMode` (`v1`/`v2`), `airplaneHoldMs`, `dataWaitMs`, `refreshAttempts`, `postRefreshBackoffMs`, `escalateReboot`, `rebootCooldownMs`, `rebootHour`, `autoReboot`, `quietHours*`, `lteGuardEnabled`, `ltePreferredMode`, `dataSimIndex`, `dataQuotaMb`, `dataAlertPct`, `apnGuard*`, `bandLock*`, `tether*`, `adbWatchdog`, `adbTcpPort`, `batteryLimit*`, `batteryAlert*`, `thermal*`, `powerSaverOnBoot`, `telegram*`, `smsForwardEnabled`, `httpApi*`, `aiBaseUrl`, `aiApiKey`, `aiModel`, `updateUrl`, `logMaxBytes`, `bootDelayMs`, `techMode`.

Konfigurasi lama tetap terbaca; field baru memakai nilai default.
