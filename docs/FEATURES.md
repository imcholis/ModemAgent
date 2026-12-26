# Fitur & Konfigurasi

Modem Agent menggabungkan pemulihan koneksi modem, kontrol jaringan, dan otomasi perangkat Android root/Magisk dalam satu aplikasi.

## Fitur

- **Pemulihan koneksi & Mode Pemulihan** — probe host kustom (ICMP/TCP 443), preset **Seimbang / Cepat Tanggap / Hemat**, Auto Mode Pesawat V1 (Android 7) / V2, tunggu data, auto tethering, retry/backoff, reboot eskalasi, jadwal mulai ulang harian, jam tenang, grafik latensi & statistik 24 jam, Quick Settings tile **Refresh**.
- **Sharing USB (Tethering)** — aktif saat pemulihan, pemulihan tethering macet (batas menit), monitor trafik data USB.
- **Internet via STB (khusus app)** — route hanya traffic UID app ini lewat STB OpenWRT (table 100 + `ip rule uidrange` priority 12000), deteksi otomatis `rndis0` + IP peer STB dinamis via neighbor/ARP, toggle default nonaktif dengan dialog konfirmasi, status live + error. Butuh root, Sharing USB aktif, dan STB yang sudah menjalankan inject; **Tailscale di STB wajib off**; tidak mengubah pengaturan STB.
- **ADB & Remote** — perbaiki ADB, watchdog ADB, ADB lewat TCP (default port 5555), pemasangan kunci publik ADB, perintah `adb connect` + `scrcpy --force-adb-forward` untuk kontrol layar dari laptop lewat STB, kontrol broadcast ADB (`REFRESH`/`STATUS`/`START`/`STOP`).
- **Baterai & Suhu** — Auto Cut Charger (hysteresis, batas atas/bawah + interval), perlindungan suhu CPU & jeda pemulihan saat panas, hemat daya saat boot (sekali per boot), peringatan baterai rendah/charger dicabut.
- **Jaringan & Sinyal** — operator, jenis jaringan, band, EARFCN, RSRP/RSRQ, Kunci Mode Jaringan, SIM data, kuota & peringatan pemakaian data, riwayat IP, LTE guard, Kunci Band LTE eksperimental (MediaTek/EngineerMode/AT).
- **APN Manager** — baca/tambah/ubah/hapus/pilih + terapkan ulang koneksi, preset operator, cadangan/restore/ekspor/impor (maks 256 KB / 1000 entri), pemulihan APN otomatis.
- **Notifikasi** — Telegram + teruskan SMS ke Telegram; event: internet putus/pulih, pemulihan gagal, reboot, IP berubah, kuota, baterai rendah/charger dicabut, suhu CPU panas/normal, fallback jaringan, tethering macet, APN/band guard; tes notifikasi; sakelar alert terpusat.
- **Akses API & Dashboard** — server HTTP JSON lokal berpassword (`X-Password`, default `123456`), dashboard web, rate limit per IP; ubah password via dashboard/APK dengan konfirmasi password lama, reset ke default hanya via APK Android; detail di [API.md](API.md).
- **Keamanan & Konflik** — blokir panggilan masuk, deteksi konflik script/modul Magisk/aplikasi/setting, backup + ambil alih, AI Scan (BYOK OpenAI-compatible) dengan validasi whitelist.
- **Pembaruan Aplikasi** — cek `update.json`, unduh via DownloadManager, verifikasi nama paket/versionCode/sertifikat, staging privat, buka penginstal sistem.
- **Backup & Config** — ekspor/impor JSON (dibatasi 256 KB), editor JSON di Mode Teknis, reset ke bawaan.
- **Kesiapan Perangkat & Doctor** — optimasi baterai, izin runtime, `WRITE_SECURE_SETTINGS` + appops, aktifkan izin via root, launcher Magisk `service.d`, izin pasang aplikasi OTA, cek Data Saver, pemeriksaan APN/band/konflik.
- **UI/UX** — tema netral gelap, Bahasa Indonesia, 4 tab (Beranda/Menu/Aktivitas/Pengaturan), log aktivitas humanis + log mentah di Mode Teknis, editor JSON di Mode Teknis.

## Konfigurasi

`filesDir/config.json` (dapat diedit lewat Backup & Config / editor JSON Mode Teknis). Field utama: `hosts`, `probeIntervalMs`, `probeTimeoutMs`, `failuresBeforeRefresh`, `airplaneMode` (`v1`/`v2`), `airplaneHoldMs`, `dataWaitMs`, `refreshAttempts`, `postRefreshBackoffMs`, `escalateReboot`, `rebootCooldownMs`, `rebootHour`, `autoReboot`, `quietHours*`, `lteGuardEnabled`, `ltePreferredMode`, `dataSimIndex`, `dataQuotaMb`, `dataAlertPct`, `apnGuard*`, `bandLock*`, `tether*`, `stbRoutingEnabled`, `adbWatchdog`, `adbTcpPort`, `batteryLimit*`, `batteryAlert*`, `thermal*`, `powerSaverOnBoot`, `telegram*`, `smsForwardEnabled`, `httpApi*`, `aiBaseUrl`, `aiApiKey`, `aiModel`, `updateUrl`, `logMaxBytes`, `bootDelayMs`, `techMode`.

Konfigurasi lama tetap terbaca; field baru memakai nilai default. Token Telegram, hash password API (`httpApiPasswordHash`), dan API key AI disimpan di penyimpanan privat aplikasi dan tidak ditulis ke log.
