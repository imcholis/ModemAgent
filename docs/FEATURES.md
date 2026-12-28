# Fitur & Konfigurasi

Modem Agent menggabungkan Auto Recovery, kontrol jaringan, dan otomasi perangkat Android root/Magisk. Ringkasan landing ada di [README](../README.md).

## Fitur

- **Auto Recovery & Mode Pemulihan** — Host Probe ICMP/TCP 443, preset **Seimbang / Cepat Tanggap / Hemat**, Auto Mode Pesawat V1 (Android 7) / V2, tunggu data, Auto Tethering, retry/backoff, Auto Reboot eskalasi + harian, Jam Tenang, grafik latensi & statistik 24 jam, Quick Settings tile **Refresh**.
- **Sharing USB** — Auto Tethering saat Auto Recovery, Auto Restart jika macet (batas menit), monitor trafik data USB.
- **Internet via STB** — hanya traffic UID app ini lewat STB OpenWRT (table 100 + `ip rule uidrange` priority 12000), deteksi otomatis `rndis0` + IP peer STB via neighbor/ARP, toggle default nonaktif + dialog konfirmasi, status live + error. Butuh root, Sharing USB aktif, dan inject STB; **Tailscale di STB wajib OFF**; tidak mengubah pengaturan STB.
- **ADB & Remote** — perbaiki ADB, Watchdog ADB, ADB TCP (default port 5555), kunci publik ADB, Remote scrcpy (`adb connect` + `scrcpy --force-adb-forward`) lewat STB, broadcast ADB (`REFRESH`/`STATUS`/`START`/`STOP`).
- **Baterai & Suhu** — Auto Cut Charger (hysteresis, batas atas/bawah + interval), Batas Suhu CPU + jeda Auto Recovery, hemat daya saat boot (sekali per boot), alert baterai rendah/charger dicabut.
- **Jaringan & Sinyal** — operator, mode jaringan, band, EARFCN, RSRP/RSRQ, LTE Guard, SIM data, kuota & peringatan data, riwayat IP, Lock Band LTE eksperimental (MediaTek/EngineerMode/AT).
- **APN Manager** — baca/tambah/ubah/hapus/pilih + terapkan ulang koneksi, preset operator, backup/restore/ekspor/impor (maks 256 KB / 1000 entri), Lock APN.
- **Notifikasi Telegram & SMS** — event internet putus/pulih, pemulihan gagal, reboot, IP berubah, kuota, baterai rendah/charger dicabut, suhu CPU panas/normal, fallback jaringan, tethering macet, Lock APN/Lock Band LTE; teruskan SMS ke Telegram; tes notifikasi; sakelar alert terpusat.
- **HTTP API & Dashboard Web** — server JSON lokal berpassword (`X-Password`, default `123456`, hash PBKDF2-HMAC-SHA1 + salt), Dashboard Web self-contained 13 tab tanpa CDN/font eksternal, rate limit 240 request/menit per IP, body 8 KB/300 KB; ubah password lewat dashboard/APK dengan password lama, reset ke default hanya via APK; endpoint lama + full-remote (recovery/preset, service/agent, network, APN, band engineer, tethering/STB, ADB TCP, power, notifications, security/AI, update, config export/import/reset, doctor, log humanis/export, system). Detail di [API.md](API.md).
- **Keamanan & Konflik** — blokir panggilan masuk, deteksi konflik script/modul Magisk/aplikasi/setting, backup + takeover, AI Scan (BYOK OpenAI-compatible) dengan whitelist.
- **OTA** — cek `update.json`, unduh via DownloadManager, verifikasi nama paket/versionCode/sertifikat, staging privat, buka penginstal sistem.
- **Backup & Config** — ekspor/impor JSON (maks 256 KB di dashboard/APK), editor JSON di Mode Teknis, reset ke bawaan (password API dipertahankan).
- **Doctor & Kesiapan Perangkat** — optimasi baterai, izin runtime, `WRITE_SECURE_SETTINGS` + appops, aktifkan izin via root, launcher Magisk `service.d`, izin pasang aplikasi OTA, cek Data Saver, pemeriksaan APN/band/konflik.
- **UI** — tema gelap netral, Bahasa Indonesia, 4 tab (Beranda/Menu/Aktivitas/Pengaturan), log aktivitas humanis + log mentah di Mode Teknis, editor JSON di Mode Teknis.

## Konfigurasi

`filesDir/config.json` (edit lewat Backup & Config / editor JSON Mode Teknis; ekspor `GET /config/export` dan `/config` tidak menyertakan secret). Update dari HTTP API memakai `ConfigStore.mutateChecked` (baca-ubah-tulis atomik); impor JSON merge field yang dikirim dan mempertahankan `httpApiPasswordHash`. Konfigurasi lama tetap terbaca; field baru memakai default. Token Telegram, hash password API (`httpApiPasswordHash`), dan API key AI disimpan di penyimpanan privat aplikasi dan tidak ditulis ke log.

### Umum & Auto Recovery

| Field | Default | Keterangan |
|---|---|---|
| `enabled` | `true` | Sakelar policy agent (jeda/lanjut). |
| `hosts` | `["104.18.1.198","1.1.1.1"]` | Host Probe (ICMP/TCP 443). |
| `probeIntervalMs` | `10000` | Jeda probe (ms). |
| `probeTimeoutMs` | `3000` | Batas waktu probe (ms). |
| `failuresBeforeRefresh` | `2` | Jumlah gagal sebelum Auto Recovery. |
| `airplaneMode` | `"v1"` | Auto Mode Pesawat `v1` (Android 7) / `v2`. |
| `airplaneHoldMs` | `3000` | Lama Mode Pesawat menyala (ms). |
| `dataWaitMs` | `15000` | Tunggu data setelah Mode Pesawat (ms). |
| `refreshAttempts` | `2` | Percobaan per siklus Auto Recovery. |
| `postRefreshBackoffMs` | `15000` | Jeda antar percobaan (ms). |
| `escalateReboot` | `true` | Auto Reboot eskalasi bila Auto Recovery gagal. |
| `rebootCooldownMs` | `1800000` | Jeda minimum antar Auto Reboot (ms). |
| `rebootHour` | `4` | Jam Auto Reboot harian (`-1` = nonaktif). |
| `autoReboot` | `true` | Izinkan Auto Reboot terjadwal/eskalasi. |
| `quietHoursEnabled` | `false` | Aktifkan Jam Tenang. |
| `quietStartHour` / `quietEndHour` | `0` / `5` | Rentang Jam Tenang. |
| `bootDelayMs` | `20000` | Jeda setelah boot (ms). |
| `logMaxBytes` | `524288` | Batas ukuran log (byte). |
| `techMode` | `false` | Tampilkan Mode Teknis & editor JSON. |

### Jaringan, APN, band

| Field | Default | Keterangan |
|---|---|---|
| `lteGuardEnabled` | `false` | LTE Guard saat enforcement. |
| `ltePreferredMode` | `9` | Mode jaringan pilihan (RAT). |
| `dataSimIndex` | `-1` | SIM data (`-1` = auto, `0`/`1`). |
| `dataQuotaMb` | `0` | Kuota bulanan (MB; `0` = tanpa batas). |
| `dataAlertPct` | `80` | Ambang peringatan kuota (%). |
| `dataAlertEnabled` | `true` | Aktifkan alert kuota. |
| `signalAlertEnabled` | `true` | Aktifkan alert sinyal. |
| `apnGuardEnabled` | `false` | Lock APN. |
| `apnGuardName` / `apnGuardApn` | `""` | Target Lock APN. |
| `apnGuardType` | `"default,supl"` | Tipe APN target Lock APN. |
| `apnGuardNumeric` | `""` | Numeric operator target Lock APN. |
| `bandLockEnabled` | `false` | Lock Band LTE aktif. |
| `bandLockBands` | `""` | Daftar band CSV (mis. `3,8,40`). |
| `bandLockBackend` | `"auto"` | Backend Lock Band LTE (`auto`/`engineer`/`at`/`settings`). |
| `bandLockReapply` | `true` | Auto Reapply setelah boot/perubahan. |
| `bandLockFailSafeMs` | `30000` | Batas waktu Fail-safe (ms). |
| `bandAtLockCmd` / `bandAtResetCmd` | `""` | Template perintah AT lock/reset. |

### Sharing USB, STB, ADB

| Field | Default | Keterangan |
|---|---|---|
| `autoTether` | `true` | Auto Tethering saat Auto Recovery. |
| `tetherWaitMs` | `10000` | Tunggu Sharing USB siap (ms). |
| `tetherStallRecover` | `false` | Auto Restart bila Sharing USB macet. |
| `tetherStallMin` | `10` | Ambang macet (menit). |
| `stbRoutingEnabled` | `false` | Internet via STB (default nonaktif). |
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
| `thermalLimitC` | `65` | Batas Suhu CPU (°C). |
| `thermalPause` | `true` | Jeda Auto Recovery saat panas. |
| `powerSaverOnBoot` | `true` | Hemat daya sekali per boot. |
| `rejectCalls` | `true` | Blokir panggilan masuk. |

### Notifikasi, HTTP API, AI, OTA

| Field | Default | Keterangan |
|---|---|---|
| `telegramBotToken` | `""` | Token bot Telegram (privat). |
| `telegramChatId` | `""` | Chat ID tujuan (privat). |
| `telegramNotifyEnabled` | `true` | Aktifkan Notifikasi Telegram. |
| `smsForwardEnabled` | `false` | Teruskan SMS masuk ke Telegram. |
| `httpApiEnabled` | `true` | Aktifkan HTTP API. |
| `httpApiPort` | `8080` | Port HTTP API (`1024..65535`). |
| `httpApiPasswordHash` | hash default | Hash PBKDF2 password API (default `123456`). |
| `aiBaseUrl` | `"https://api.openai.com/v1"` | Endpoint AI OpenAI-compatible. |
| `aiApiKey` | `""` | Kunci API AI (privat). |
| `aiModel` | `"gpt-4o-mini"` | Model AI. |
| `updateUrl` | `https://raw.githubusercontent.com/imcholis/ModemAgent/main/update.json` | Metadata OTA. |
