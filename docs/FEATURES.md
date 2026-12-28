# Fitur & Konfigurasi

Modem Agent menggabungkan pemulihan koneksi modem, kontrol jaringan, dan otomasi perangkat Android root/Magisk dalam satu aplikasi. Ringkasan landing ada di [README](../README.md).

## Fitur

- **Pemulihan koneksi & Mode Pemulihan** — probe host kustom (ICMP/TCP 443), preset **Seimbang / Cepat Tanggap / Hemat**, Auto Mode Pesawat V1 (Android 7) / V2, tunggu data, auto tethering, retry/backoff, reboot eskalasi, jadwal mulai ulang harian, jam tenang, grafik latensi & statistik 24 jam, Quick Settings tile **Refresh**.
- **Sharing USB (Tethering)** — aktif saat pemulihan, pemulihan tethering macet (batas menit), monitor trafik data USB.
- **Internet via STB (khusus app)** — route hanya traffic UID app ini lewat STB OpenWRT (table 100 + `ip rule uidrange` priority 12000), deteksi otomatis `rndis0` + IP peer STB dinamis via neighbor/ARP, toggle default nonaktif dengan dialog konfirmasi, status live + error. Butuh root, Sharing USB aktif, dan STB yang sudah menjalankan inject; **Tailscale di STB wajib off**; tidak mengubah pengaturan STB.
- **ADB & Remote** — perbaiki ADB, watchdog ADB, ADB lewat TCP (default port 5555), pemasangan kunci publik ADB, perintah `adb connect` + `scrcpy --force-adb-forward` untuk kontrol layar dari laptop lewat STB, kontrol broadcast ADB (`REFRESH`/`STATUS`/`START`/`STOP`).
- **Baterai & Suhu** — Auto Cut Charger (hysteresis, batas atas/bawah + interval), perlindungan suhu CPU & jeda pemulihan saat panas, hemat daya saat boot (sekali per boot), peringatan baterai rendah/charger dicabut.
- **Jaringan & Sinyal** — operator, jenis jaringan, band, EARFCN, RSRP/RSRQ, Kunci Mode Jaringan, SIM data, kuota & peringatan pemakaian data, riwayat IP, LTE guard, Kunci Band LTE eksperimental (MediaTek/EngineerMode/AT).
- **APN Manager** — baca/tambah/ubah/hapus/pilih + terapkan ulang koneksi, preset operator, cadangan/restore/ekspor/impor (maks 256 KB / 1000 entri), pemulihan APN otomatis.
- **Notifikasi** — Telegram + teruskan SMS ke Telegram; event: internet putus/pulih, pemulihan gagal, reboot, IP berubah, kuota, baterai rendah/charger dicabut, suhu CPU panas/normal, fallback jaringan, tethering macet, APN/band guard; tes notifikasi; sakelar alert terpusat.
- **Akses API & Dashboard** — server HTTP JSON lokal berpassword (`X-Password`, default `123456`, hash PBKDF2-HMAC-SHA1 + salt), dashboard web self-contained 13 tab tanpa CDN/font eksternal, rate limit 240 request/menit per IP, body 8 KB/300 KB; ubah password via dashboard/APK dengan konfirmasi password lama, reset ke default hanya via APK Android; endpoint lama + full-remote (recovery/preset, service/agent, network, APN, band engineer, tethering/STB, ADB TCP, power, notifications, security/AI, update, config export/import/reset, doctor, log humanis/export, system). Detail di [API.md](API.md).
- **Keamanan & Konflik** — blokir panggilan masuk, deteksi konflik script/modul Magisk/aplikasi/setting, backup + ambil alih, AI Scan (BYOK OpenAI-compatible) dengan validasi whitelist.
- **Pembaruan Aplikasi** — cek `update.json`, unduh via DownloadManager, verifikasi nama paket/versionCode/sertifikat, staging privat, buka penginstal sistem.
- **Backup & Config** — ekspor/impor JSON (dibatasi 256 KB di dashboard/APK), editor JSON di Mode Teknis, reset ke bawaan (password API dipertahankan).
- **Kesiapan Perangkat & Doctor** — optimasi baterai, izin runtime, `WRITE_SECURE_SETTINGS` + appops, aktifkan izin via root, launcher Magisk `service.d`, izin pasang aplikasi OTA, cek Data Saver, pemeriksaan APN/band/konflik.
- **UI/UX** — tema netral gelap, Bahasa Indonesia, 4 tab (Beranda/Menu/Aktivitas/Pengaturan), log aktivitas humanis + log mentah di Mode Teknis, editor JSON di Mode Teknis.

## Konfigurasi

`filesDir/config.json` (dapat diedit lewat Backup & Config / editor JSON Mode Teknis; ekspor `GET /config/export` dan `/config` tidak menyertakan secret). Update dari API memakai `ConfigStore.mutateChecked` (baca-ubah-tulis atomik); impor JSON merge dengan field yang dikirim dan mempertahankan `httpApiPasswordHash`. Konfigurasi lama tetap terbaca; field baru memakai nilai default. Token Telegram, hash password API (`httpApiPasswordHash`), dan API key AI disimpan di penyimpanan privat aplikasi dan tidak ditulis ke log.

### Umum & pemulihan

| Field | Default | Keterangan |
|---|---|---|
| `enabled` | `true` | Sakelar policy agent (jeda/lanjut). |
| `hosts` | `["104.18.1.198","1.1.1.1"]` | Host probe koneksi (ICMP/TCP 443). |
| `probeIntervalMs` | `10000` | Jeda probe (ms). |
| `probeTimeoutMs` | `3000` | Batas waktu probe (ms). |
| `failuresBeforeRefresh` | `2` | Jumlah gagal sebelum pemulihan. |
| `airplaneMode` | `"v1"` | Auto Mode Pesawat `v1` (Android 7) / `v2`. |
| `airplaneHoldMs` | `3000` | Lama Mode Pesawat menyala (ms). |
| `dataWaitMs` | `15000` | Tunggu data setelah Mode Pesawat (ms). |
| `refreshAttempts` | `2` | Percobaan per siklus pemulihan. |
| `postRefreshBackoffMs` | `15000` | Jeda antar percobaan (ms). |
| `escalateReboot` | `true` | Reboot eskalasi bila pemulihan gagal. |
| `rebootCooldownMs` | `1800000` | Jeda minimum antar reboot (ms). |
| `rebootHour` | `4` | Jam reboot harian (`-1` = nonaktif). |
| `autoReboot` | `true` | Izinkan reboot terjadwal/eskalasi. |
| `quietHoursEnabled` | `false` | Aktifkan jam tenang. |
| `quietStartHour` / `quietEndHour` | `0` / `5` | Rentang jam tenang. |
| `bootDelayMs` | `20000` | Jeda setelah boot (ms). |
| `logMaxBytes` | `524288` | Batas ukuran log (byte). |
| `techMode` | `false` | Tampilkan detail teknis & editor JSON. |

### Jaringan, APN, band

| Field | Default | Keterangan |
|---|---|---|
| `lteGuardEnabled` | `false` | Kunci mode jaringan saat enforcement. |
| `ltePreferredMode` | `9` | Mode jaringan pilihan (RAT). |
| `dataSimIndex` | `-1` | SIM data (`-1` = auto, `0`/`1`). |
| `dataQuotaMb` | `0` | Kuota bulanan (MB; `0` = tanpa batas). |
| `dataAlertPct` | `80` | Ambang peringatan kuota (%). |
| `dataAlertEnabled` | `true` | Aktifkan alert kuota. |
| `signalAlertEnabled` | `true` | Aktifkan alert sinyal. |
| `apnGuardEnabled` | `false` | Pemulihan APN otomatis. |
| `apnGuardName` / `apnGuardApn` | `""` | Target APN guard. |
| `apnGuardType` | `"default,supl"` | Tipe APN target. |
| `apnGuardNumeric` | `""` | Numeric operator target. |
| `bandLockEnabled` | `false` | Kunci band LTE aktif. |
| `bandLockBands` | `""` | Daftar band CSV (mis. `3,8,40`). |
| `bandLockBackend` | `"auto"` | Backend kunci band (`auto`/`engineer`/`at`/`settings`). |
| `bandLockReapply` | `true` | Terapkan ulang setelah boot/perubahan. |
| `bandLockFailSafeMs` | `30000` | Batas waktu fail-safe (ms). |
| `bandAtLockCmd` / `bandAtResetCmd` | `""` | Template perintah AT kunci/reset. |

### Tethering, STB, ADB

| Field | Default | Keterangan |
|---|---|---|
| `autoTether` | `true` | Aktifkan tethering saat pemulihan. |
| `tetherWaitMs` | `10000` | Tunggu tethering siap (ms). |
| `tetherStallRecover` | `false` | Pulihkan otomatis bila tethering macet. |
| `tetherStallMin` | `10` | Ambang macet (menit). |
| `stbRoutingEnabled` | `false` | Router traffic app lewat STB (default nonaktif). |
| `adbWatchdog` | `true` | Watchdog ADB. |
| `adbTcpPort` | `5555` | Port ADB TCP (`0` = nonaktif). |

### Baterai, termal, keamanan

| Field | Default | Keterangan |
|---|---|---|
| `batteryLimitEnabled` | `true` | Auto Cut Charger. |
| `batteryHighPct` / `batteryLowPct` | `85` / `50` | Batas atas/bawah hysteresis (%). |
| `batteryCheckIntervalMs` | `60000` | Interval cek baterai (ms). |
| `batteryAlertEnabled` | `true` | Alert baterai rendah/charger dicabut. |
| `batteryAlertLowPct` | `20` | Ambang baterai rendah (%). |
| `thermalAlertEnabled` | `true` | Alert suhu CPU. |
| `thermalLimitC` | `65` | Batas suhu CPU (°C). |
| `thermalPause` | `true` | Jeda pemulihan saat panas. |
| `powerSaverOnBoot` | `true` | Hemat daya sekali per boot. |
| `rejectCalls` | `true` | Blokir panggilan masuk. |

### Notifikasi, API, AI, OTA

| Field | Default | Keterangan |
|---|---|---|
| `telegramBotToken` | `""` | Token bot Telegram (privat). |
| `telegramChatId` | `""` | Chat ID tujuan (privat). |
| `telegramNotifyEnabled` | `true` | Aktifkan notifikasi Telegram. |
| `smsForwardEnabled` | `false` | Teruskan SMS masuk ke Telegram. |
| `httpApiEnabled` | `true` | Aktifkan server HTTP lokal. |
| `httpApiPort` | `8080` | Port server HTTP (`1024..65535`). |
| `httpApiPasswordHash` | hash default | Hash PBKDF2 password API (default `123456`). |
| `aiBaseUrl` | `"https://api.openai.com/v1"` | Endpoint AI OpenAI-compatible. |
| `aiApiKey` | `""` | Kunci API AI (privat). |
| `aiModel` | `"gpt-4o-mini"` | Model AI. |
| `updateUrl` | `https://raw.githubusercontent.com/imcholis/ModemAgent/main/update.json` | Metadata OTA. |
