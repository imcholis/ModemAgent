# HTTP API & Dashboard Web

Server HTTP lokal: `http://<ip-modem>:8080/` (port `httpApiPort`, toggle `httpApiEnabled`). Dashboard Web self-contained tersedia di `GET /` dan `GET /dashboard` — tanpa CDN/font/aset eksternal.

## Autentikasi & keamanan

- Password default **`123456`** (hash PBKDF2-HMAC-SHA1 + salt di config, bukan plaintext). Ubah lewat Dashboard Web (**Pengaturan → Ubah Password API**) atau APK; keduanya meminta password lama.
- Semua endpoint selain `GET /`, `GET /dashboard`, dan `GET /health` wajib header `X-Password: <password>`. Password lewat query string ditolak (`401`).
- `POST /password` body `{"oldPassword":"...","newPassword":"..."}`; password baru 6–128 karakter, tanpa karakter kontrol. Reset ke `123456` hanya lewat APK — **tidak ada endpoint reset password**.
- Batas: 8 klien, deadline total 10 detik (header/body), rate limit 240 request/menit per IP (`429`), body maksimal **8 KB** (umum) dan **300 KB** untuk `/config`, `/config/import`, `/apn/import` (`413`). `/config/import` dan `/apn/import` juga membatasi isi **256 KB** (`/config/import` → `413`, `/apn/import` → `400`).
- Respons aksi: `{"ok":true,...}` atau `{"ok":false,"error":"..."}`. Kode: `400` validasi/aksi gagal, `401` auth, `403` butuh root/izin, `404`/`405` rute, `409` konflik (mis. `/refresh` saat agent dijeda/tanpa root, unduhan belum selesai), `413` body besar, `429` rate limit, `500` gagal sistem, `502` kegagalan jaringan upstream (mis. Telegram), `503` modul tidak siap.
- **Tidak pernah dikembalikan**: `httpApiPasswordHash`, `telegramBotToken`, `telegramChatId`, `aiApiKey`, dan password APN (`/apn` memakai `toPublicJson`). Status hanya boolean `configured`/`*Set`. `POST /notifications/telegram` dan `POST /security/ai-config` menerima nilai baru tanpa memantulkannya.
- `GET /config/export` dan `GET /config/defaults` memakai `Cache-Control: no-store`. `/apn/export` tanpa password APN (`secretsIncluded: false`); ekspor lengkap dengan kredensial hanya dari APK (SAF).
- Ganti `aiBaseUrl` lewat API (`POST /config`, `/config/import`, `/security/ai-config`) saat kunci AI tersimpan **wajib** menyertakan `aiApiKey` baru di request yang sama; error Telegram/AI di-redaksi dari token/kunci.

## Endpoint lama (backward compatible)

- `GET /`, `GET /dashboard` — Dashboard Web; `GET /health` — cek hidup tanpa auth.
- `GET /status` — state agent + config publik + stats + 20 baris log terakhir.
- `GET /version` — `versionName`, `versionCode`, `updateUrl`.
- `GET /stats` — statistik pemulihan/outage/latensi per jam.
- `GET /config` — config publik (tanpa secret). `POST /config` — merge field yang dikirim, validasi `Config.validate()`, simpan atomik; tidak dapat mengubah `httpApiPasswordHash`.
- `GET /log?lines=N` — log mentah (1..500 baris).
- `POST /refresh` — antre pemulihan manual (`202`). `409` `ok:false` bila agent dijeda (`config.enabled=false`) atau tanpa root.
- `POST /reboot` — reboot (`202`, butuh root); `POST /airplane-test` — tes Auto Mode Pesawat (`202`, butuh root).
- `POST /adbkey` — body kunci publik ADB satu baris (validasi format).
- `POST /password` — lihat autentikasi.
- `GET /apn`; `POST /apn/save` (id > 0 tanpa field `password` mempertahankan password APN lama; daftar APN terkini harus terbaca dan id harus ada — gagal baca → `403`/`503`, id tidak ada → `400`), `/apn/delete` `{"id"}`, `/apn/select` `{"id","apply":true|false}`, `/apn/restore`.
- `GET /band`; `POST /band/lock` `{"bands":[3,8],"reconnect":true}`, `/band/rat` `{"mode":11,"reconnect":true}`, `/band/reset` `{"reconnect":true}`.

## Endpoint full-remote (Dashboard Web)

### Layanan & Auto Recovery
- `GET /recovery` — status layanan, phase, quiet/thermal, preset aktif, daftar preset, ringkasan config Auto Recovery.
- `GET /presets` — `{preset, presets:[{name,label,description,values}]}`.
- `POST /preset` `{"name":"stabil|agresif|hemat"}` (label Indonesia juga diterima) — terapkan preset, simpan config.
- `POST /service/start` (`202`) / `POST /service/stop` (`202`) — jalankan / hentikan foreground service Agent (server API ikut berhenti bila stop).
- `POST /agent` `{"enabled":true|false}` — jeda/lanjutkan policy; `false` menghentikan service (server API/Dashboard Web ikut berhenti sampai dijalankan lagi dari APK/reboot), `true` menjalankan service.
- `POST /probe` — probe sinkron (ICMP/TCP 443) → `{reachable,host,latencyMs,detail}`.

### Jaringan
- `GET /network` — operator, tipe jaringan, band/EARFCN, RSRP/RSRQ, sinyal, IP + riwayat IP, pemakaian data/kuota/persen, SIM (numeric/operator), `lteGuardEnabled`, `ltePreferredMode`, `dataSimIndex`.
- `POST /network/apply` — jalankan `NetworkGuard.enforce` sekarang (root; verifikasi readback; `400` dengan `changes` bila tulis/verifikasi gagal).

### APN
- `GET /apn/presets` — preset untuk SIM aktif + `allPresets`. Bila snapshot APN gagal karena root/izin, `GET /apn` membalas `403`/`503` dengan `ok:false` dan pesan error asli (bukan daftar kosong).
- `POST /apn/preset` `{"index":n}` / `{"numeric":"51010"}` / `{"operator":"Telkomsel"}` — simpan preset; `400` bila numeric preset beda dengan SIM aktif.
- `POST /apn/backup` (root, daftar APN harus terbaca) → backup lokal.
- `GET /apn/export` — backup JSON tanpa password APN (`Cache-Control: no-store`), butuh daftar APN terbaca.
- `POST /apn/import` — body backup JSON (≤256 KB, root) → simpan sebagai backup; terapkan dengan `POST /apn/restore`.
- `POST /apn/guard` — `{"targetId":id}` (jadikan target + aktifkan) atau `{"enabled":bool,"name","apn","type","numeric"}` (validasi via `Config.validate`).

### Band
- `POST /band/engineer` (root) — buka EngineerMode MTK di layar HP (`400` bila tidak tersedia). Metode/backend, Auto Reapply, Fail-safe, perintah AT diatur lewat `POST /config` (`bandLockBackend`, `bandLockReapply`, `bandLockFailSafeMs`, `bandAtLockCmd`, `bandAtResetCmd`).

### Sharing USB & STB
- `GET /tethering` — status Sharing USB, trafik RX/TX, `autoTether`, `tetherWaitMs`, `tetherStallRecover`, `tetherStallMin`, root, ringkasan STB.
- `POST /tethering/ensure` / `POST /tethering/restart` (root) — nyalakan / mulai ulang Sharing USB; bila Internet via STB aktif, langsung reapply. Bila Internet via STB gagal setelah tethering aktif, balasan `400` `{"ok":false,"tetheringOn":true,"stbFailed":true,"stbError":"..."}`.
- `GET /stb` — enabled/active/peerIp/interface/error/tethering/root + syarat (Tailscale STB wajib OFF).
- `POST /stb/enable` `{"enabled":bool}` — aktifkan (root wajib; bila tethering belum aktif, config tersimpan dan status menunggu) atau matikan (selalu cleanup rule; `403` bila root tidak tersedia).
- `POST /stb/reapply` / `POST /stb/cleanup` (root; reapply butuh config aktif dan tethering aktif).

### ADB & Remote
- `GET /adb` — status USB/TCP, port config, watchdog, `lanIp`, perintah `adb connect` + `scrcpy`.
- `POST /adb/repair` (root) — pulihkan ADB.
- `POST /adb/tcp/enable` `{"port":5555?}` (root; port 1024..65535) — set port (bila dikirim) lalu aktifkan listener TCP.
- `POST /adb/tcp/disable` (root) — set port config 0 dan hentikan listener.

### Baterai & Suhu
- `GET /power` — baterai %, plugged, chargingPaused, suhu baterai/CPU, thermalHot, node charging (root), config terkait. Ubah via `POST /config` (`batteryLimit*`, `batteryAlert*`, `thermal*`, `powerSaverOnBoot`).

### Notifikasi
- `GET /notifications` — status Telegram/SMS (boolean), izin SMS, sakelar dan ambang alert, daftar event.
- `POST /notifications/test` — kirim tes Telegram sinkron; `400` untuk config belum lengkap / HTTP 4xx Telegram, `502` untuk kegagalan jaringan/5xx; error sudah di-redaksi.
- `POST /notifications/telegram` `{"botToken":"...","chatId":"..."}` (salah satu/keduanya; string kosong menghapus) — simpan tanpa memantulkan nilai.

### Keamanan & Konflik
- `GET /security` — rejectCalls, status AI (`aiConfigured`, `aiBaseUrl`, `aiModel`, `aiKeySet`), hasil scan/takeover/AI terakhir (cache memori).
- `POST /security/scan` (root) — `Takeover.scanOutcome` → daftar konflik; kegagalan shell/root dibalas `503` `ok:false` dan tidak menimpa cache scan.
- `POST /security/takeover` `{"all":true}` (pakai sisa konflik di cache) atau `{"items":[{kind,path,title,detail,risk}]}` — validasi whitelist; cache hanya membuang item yang sukses; `400` dengan `partial:true` + `lines` bila ada baris `GAGAL`/`SKIP` (termasuk kegagalan backup atau launcher).
- `POST /security/ai-scan` (root, butuh `aiBaseUrl`+`aiModel`) — `AiScanner.scan`; output kosong atau `conflicts` bukan array (`null`/string) → `400` (bukan "bersih").
- `POST /security/ai-config` `{"baseUrl","apiKey","model"}` — simpan kredensial AI; ganti `baseUrl` saat kunci tersimpan wajib menyertakan `apiKey` baru.

### Pembaruan aplikasi
- `GET /update` — versi terpasang, `updateUrl`, izin pasang aplikasi, info rilis terakhir, status unduhan (`none|downloading|complete|failed`), pesan.
- `POST /update/check` — fetch `update.json`; `400` bila gagal/tidak valid.
- `POST /update/download` (`202`) — mulai DownloadManager untuk `apkUrl` dari cek terakhir (path harus `.apk`).
- `POST /update/install` — bila unduhan selesai: salin ke storage privat (staging), verifikasi paket/versionCode/sertifikat, buka penginstal sistem di HP; `409` bila belum selesai, `403` bila izin pasang belum aktif.

### Config, Doctor, Log, Sistem
- `GET /config/export` — config publik (tanpa secret), `no-store`.
- `GET /config/defaults` — nilai bawaan publik (editor JSON), `no-store`.
- `POST /config/import` — impor JSON ≤256 KB (`413` bila lebih), merge atomik dengan config terkini, hash password dipertahankan, aturan ganti `aiBaseUrl` berlaku.
- `POST /config/reset` — reset semua field ke bawaan kecuali `httpApiPasswordHash` (tidak direset lewat HTTP).
- `GET /doctor` — readiness perangkat + hasil `Doctor.runAll` terakhir (cache memori). `POST /doctor/run` — jalankan pemeriksaan lengkap.
- `POST /doctor/grant` (root) — grant izin via root; `POST /doctor/launcher` (root) — pasang launcher `service.d`.
- `GET /log/friendly?lines=N` — entri terstruktur `{time,level,tag,message,friendly,raw}` (1..500 baris; `friendly` null untuk noise internal).
- `GET /log/export?lines=N` — teks mentah log (`text/plain`, 1..600 baris).
- `GET /system` — versi, perangkat, Android/SDK, root, LAN IP, URL dashboard, status/port API, `passwordSet`, `techMode`, daftar endpoint (`ENDPOINTS`).

## Dashboard Web

`GET /` menampilkan Dashboard Web 13 tab: **Beranda, Jaringan, APN, Band, Sharing USB & STB, ADB & Remote, Baterai, Notifikasi, Keamanan, Pembaruan, Sistem & Doctor, Log, Pengaturan**.

- Login password disimpan di `localStorage` (dikirim via `X-Password`); `401` mengembalikan layar login. Tombol Keluar menghapus sesi lokal.
- Polling ringan 5 detik (status global + tab aktif; jeda saat tab browser tidak terlihat). Data berat (`/doctor`, `/apn`) dimuat saat tab dibuka.
- Aksi destruktif/root memakai modal konfirmasi `<dialog>` (fokus masuk, Escape menutup, fokus kembali ke pemicu).
- Form memakai skema `Config` (unit detik/menit/KB dikonversi otomatis) dan hanya mengirim field terkait lewat `POST /config`; editor JSON memakai `GET /config` + `POST /config` (secret tidak ikut).
- Modal APN mendukung tambah/ubah/hapus/pilih/preset/import/ekspor; password APN tidak pernah dikembalikan API (update tanpa field `password` mempertahankan password lama).
- Tema gelap memakai token warna aplikasi, responsif 375/768/1024/1440, target sentuh ≥44px, fokus terlihat, `prefers-reduced-motion`.
- Aksi yang tetap butuh layar HP: dialog izin runtime Android, layar Optimasi Baterai / Sumber tidak dikenal, penginstal APK sistem, dan izin root Magisk.

## Kontrol ADB

```bash
adb shell am broadcast -a com.modemagent.REFRESH
adb shell am broadcast -a com.modemagent.STATUS     # tulis /sdcard/ModemAgent/status.txt
adb shell am broadcast -a com.modemagent.START
adb shell am broadcast -a com.modemagent.STOP
```

## Pembaruan

`update.json` berisi `versionCode`, `versionName`, `apkUrl`, `notes`. Menu Pembaruan Aplikasi (APK maupun Dashboard Web) membandingkan `versionCode`, mengunduh APK via DownloadManager, menyalin ke penyimpanan privat aplikasi, lalu memverifikasi nama paket `com.modemagent`, `versionCode` lebih baru dari aplikasi terpasang, dan kesamaan sertifikat penanda tangan sebelum membuka penginstal sistem. Di Android 7.1 aktifkan **Pengaturan → Keamanan → Sumber tidak dikenal**; Android 8+ memakai layar izin per-aplikasi.

## Risiko residual yang disengaja

- Server bind ke `0.0.0.0` dan memakai **HTTP plaintext** di LAN; password dikirim lewat header `X-Password` dan disimpan di `localStorage`. Hanya untuk LAN/USB tether tepercaya; TLS belum tersedia.
- Password default `123456` dipertahankan untuk kompatibilitas dan reset via APK; segera ubah lewat **Pengaturan → Ubah Password API**. Hash PBKDF2-HMAC-SHA1 10.000 iterasi (dipertahankan agar hash lama valid); rate limit 240/menit/IP, tanpa lockout akun.
- `/apn/export` mengekspor daftar APN tanpa password; kredensial APN lengkap hanya lewat ekspor APK.
- **Pemegang password API dipercaya penuh:** bisa mengubah config (termasuk `updateUrl`/`aiBaseUrl` ke host lokal/LAN) dan menjalankan aksi root (takeover, ADB TCP, Internet via STB, reboot). Lindungi password API dan gunakan server hanya di LAN/USB tether tepercaya.
