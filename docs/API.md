# HTTP API & Dashboard Web (Full Remote)

Server HTTP lokal ada di `http://<ip-modem>:8080/` (port diatur lewat
`httpApiPort`, toggle `httpApiEnabled`). Dashboard web self-contained tersedia
di `GET /` dan `GET /dashboard` — tanpa CDN/font/aset eksternal sehingga tetap
berfungsi di LAN tanpa internet.

## Autentikasi & keamanan

- Password default **`123456`** (disimpan sebagai hash PBKDF2-HMAC-SHA1 + salt
  di config, bukan plaintext). Ubah lewat dashboard (menu **Pengaturan →
  Ubah Password API**) atau APK; keduanya meminta password lama.
- Semua endpoint selain `GET /`, `GET /dashboard`, dan `GET /health` wajib
  header `X-Password: <password>`. Password lewat query string ditolak (`401`).
- `POST /password` body `{"oldPassword":"...","newPassword":"..."}`; password
  baru minimal 6 karakter, maksimal 128, tanpa karakter kontrol. Reset ke
  `123456` hanya tersedia di APK Android — **tidak ada endpoint reset password**.
- Batas: 8 klien bersamaan, deadline total 10 detik untuk header/body, rate
  limit 240 request/menit per IP (`429`), body maksimal **8 KB** (umum) dan
  **300 KB** khusus `/config`, `/config/import`, `/apn/import`
  (`413` bila lebih). `/config/import` dan `/apn/import` juga menegakkan batas
  isi **256 KB** (`/config/import` → `413`, `/apn/import` → `400`).
- Respons aksi: JSON `{"ok":true,...}` atau `{"ok":false,"error":"..."}`;
  kode `400` validasi/aksi gagal, `401` auth, `403` butuh root/izin, `404`/`405`
  rute, `409` konflik (mis. `/refresh` saat agent dijeda/tanpa root, unduhan
  belum selesai), `413` body besar, `429` rate limit, `500` gagal sistem,
  `502` kegagalan jaringan upstream (mis. Telegram), `503` modul tidak siap.
- **Tidak pernah dikembalikan di respons**: `httpApiPasswordHash`,
  `telegramBotToken`, `telegramChatId`, `aiApiKey`, dan password APN
  (`/apn` memakai `toPublicJson`). Status hanya berupa boolean
  `configured`/`*Set`. `POST /notifications/telegram` dan
  `POST /security/ai-config` menerima nilai baru tanpa memantulkannya.
- `GET /config/export` dan `GET /config/defaults` memakai `Cache-Control:
  no-store`. `/apn/export` tidak menyertakan password APN (`secretsIncluded:
  false`); ekspor lengkap dengan kredensial tetap tersedia dari APK (SAF).
- Perubahan `aiBaseUrl` lewat API (`POST /config`, `/config/import`,
  `/security/ai-config`) saat kunci AI tersimpan **mewajibkan** kunci API AI
  diisi ulang di request yang sama, agar kunci lama tidak terkirim ke host AI
  baru. Error Telegram/AI di-redaksi dari token/kunci.

## Endpoint lama (backward compatible)

- `GET /`, `GET /dashboard` — dashboard web; `GET /health` — cek hidup tanpa auth.
- `GET /status` — state agent + config publik + stats + 20 baris log terakhir.
- `GET /version` — `versionName`, `versionCode`, `updateUrl`.
- `GET /stats` — statistik pemulihan/outage/latensi per jam.
- `GET /config` — config publik (tanpa secret). `POST /config` — merge field
  yang dikirim, validasi `Config.validate()`, simpan atomik; tidak dapat
  mengubah `httpApiPasswordHash`.
- `GET /log?lines=N` — log mentah (1..500 baris).
- `POST /refresh` — antre pemulihan manual (`202`). Dibalas `409` dengan
  `ok:false` bila agent dijeda (`config.enabled=false`) atau root tidak tersedia.
- `POST /reboot` — reboot (`202`, butuh root); `POST /airplane-test` — tes auto
  mode pesawat (`202`, butuh root).
- `POST /adbkey` — body kunci publik ADB satu baris (divalidasi formatnya).
- `POST /password` — lihat bagian autentikasi.
- `GET /apn`; `POST /apn/save` (id > 0 tanpa field `password` mempertahankan
  password APN lama; daftar APN terkini wajib terbaca dan id harus ada — gagal
  baca → `403`/`503`, id tidak ada → `400`, password tidak pernah dikosongkan
  diam-diam), `/apn/delete` `{"id"}`, `/apn/select`
  `{"id","apply":true|false}`, `/apn/restore`.
- `GET /band`; `POST /band/lock` `{"bands":[3,8],"reconnect":true}`,
  `/band/rat` `{"mode":11,"reconnect":true}`, `/band/reset`
  `{"reconnect":true}`.

## Endpoint full-remote (dashboard)

### Layanan & pemulihan
- `GET /recovery` — status layanan, phase, quiet/thermal, preset aktif, daftar
  preset, ringkasan config pemulihan.
- `GET /presets` — `{preset, presets:[{name,label,description,values}]}`.
- `POST /preset` `{"name":"stabil|agresif|hemat"}` (label Indonesia juga
  diterima) — terapkan preset, simpan config.
- `POST /service/start` (`202`) / `POST /service/stop` (`202`) — jalankan /
  hentikan foreground service Agent (server API ikut berhenti bila stop).
- `POST /agent` `{"enabled":true|false}` — jeda/lanjutkan policy; `false`
  menghentikan service (server API/dashboard ikut berhenti sampai dijalankan
  lagi dari APK/reboot), `true` menjalankan service.
- `POST /probe` — probe sinkron (ICMP/TCP 443) → `{reachable,host,latencyMs,detail}`.

### Jaringan
- `GET /network` — operator, tipe jaringan, band/EARFCN, RSRP/RSRQ, sinyal,
  IP + riwayat IP, pemakaian data/kuota/persen, SIM (numeric/operator),
  `lteGuardEnabled`, `ltePreferredMode`, `dataSimIndex`.
- `POST /network/apply` — jalankan `NetworkGuard.enforce` sekarang (root;
  memverifikasi readback; `400` dengan `changes` bila tulis/verifikasi gagal).

### APN (tambahan)
- `GET /apn/presets` — preset untuk SIM aktif + `allPresets`. Bila snapshot
  APN gagal karena root/izin, `GET /apn` membalas `403`/`503` dengan
  `ok:false` dan pesan error asli (bukan daftar kosong palsu).
- `POST /apn/preset` `{"index":n}` / `{"numeric":"51010"}` / `{"operator":"Telkomsel"}`
  — simpan preset; menolak (`400`) bila numeric preset beda dengan SIM aktif.
- `POST /apn/backup` (root, daftar APN harus terbaca) → cadangan lokal.
- `GET /apn/export` — backup JSON tanpa password APN (`Cache-Control:
  no-store`), butuh daftar APN terbaca.
- `POST /apn/import` — body backup JSON (≤256 KB, root) → simpan sebagai
  cadangan; terapkan dengan `POST /apn/restore`.
- `POST /apn/guard` — `{"targetId":id}` (jadikan target + aktifkan) atau
  `{"enabled":bool,"name","apn","type","numeric"}` (divalidasi via
  `Config.validate`).

### Band
- `POST /band/engineer` (root) — buka EngineerMode MTK di layar HP (`400` bila
  tidak tersedia). Metode/backend, reapply, fail-safe, perintah AT diatur lewat
  `POST /config` (`bandLockBackend`, `bandLockReapply`, `bandLockFailSafeMs`,
  `bandAtLockCmd`, `bandAtResetCmd`).

### Tethering & STB
- `GET /tethering` — status Sharing USB, trafik RX/TX, `autoTether`,
  `tetherWaitMs`, `tetherStallRecover`, `tetherStallMin`, root, ringkasan STB.
- `POST /tethering/ensure` / `POST /tethering/restart` (root) — nyalakan /
  mulai ulang USB tethering; bila STB aktif, langsung reapply routing STB. Bila
  routing STB gagal setelah tethering aktif, balasan `400` dengan
  `{"ok":false,"tetheringOn":true,"stbFailed":true,"stbError":"..."}` (bukan
  sukses palsu).
- `GET /stb` — enabled/active/peerIp/interface/error/tethering/root + syarat
  (Tailscale STB wajib OFF).
- `POST /stb/enable` `{"enabled":bool}` — aktifkan (root wajib; bila
  tethering belum aktif, config tersimpan dan status menunggu) atau matikan
  (selalu cleanup rule; `403` bila root tidak tersedia).
- `POST /stb/reapply` / `POST /stb/cleanup` (root; reapply butuh config aktif
  dan tethering aktif).

### ADB & Remote
- `GET /adb` — status USB/TCP, port config, watchdog, `lanIp`, perintah
  `adb connect` + `scrcpy`.
- `POST /adb/repair` (root) — pulihkan ADB.
- `POST /adb/tcp/enable` `{"port":5555?}` (root; port 1024..65535) — set port
  (bila dikirim) lalu aktifkan listener TCP.
- `POST /adb/tcp/disable` (root) — set port config 0 dan hentikan listener.

### Baterai & suhu
- `GET /power` — baterai %, plugged, chargingPaused, suhu baterai/CPU,
  thermalHot, node charging (root), dan config terkait. Pengaturan diubah via
  `POST /config` (`batteryLimit*`, `batteryAlert*`, `thermal*`,
  `powerSaverOnBoot`).

### Notifikasi
- `GET /notifications` — status Telegram/SMS (boolean), izin SMS, sakelar dan
  ambang alert, daftar event.
- `POST /notifications/test` — kirim tes Telegram sinkron; `400` untuk config
  belum lengkap / HTTP 4xx Telegram, `502` untuk kegagalan jaringan/5xx;
  pesan error sudah di-redaksi.
- `POST /notifications/telegram` `{"botToken":"...","chatId":"..."}` (salah
  satu/keduanya; string kosong menghapus) — simpan tanpa memantulkan nilai.

### Keamanan & konflik
- `GET /security` — rejectCalls, status AI (`aiConfigured`, `aiBaseUrl`,
  `aiModel`, `aiKeySet`), hasil scan/takeover/AI terakhir (cache memori).
- `POST /security/scan` (root) — `Takeover.scanOutcome` → daftar konflik;
  kegagalan shell/root dibalas `503` dengan `ok:false` dan tidak menimpa cache
  scan (tidak pernah melaporkan "bersih" palsu).
- `POST /security/takeover` `{"all":true}` (pakai sisa konflik di cache) atau
  `{"items":[{kind,path,title,detail,risk}]}` — validasi whitelist; cache hanya
  membuang item yang benar-benar sukses (item gagal atau belum dipilih tetap
  ada, sehingga retry `all:true` tidak mengulang item sukses); `400` dengan
  `partial:true` + `lines` bila ada baris `GAGAL`/`SKIP` (termasuk kegagalan
  backup atau launcher).
- `POST /security/ai-scan` (root, butuh `aiBaseUrl`+`aiModel`) — `AiScanner.scan`;
  output kosong atau `conflicts` bukan array (mis. `null`/string) dianggap
  gagal (`400`, bukan "bersih").
- `POST /security/ai-config` `{"baseUrl","apiKey","model"}` — simpan kredensial
  AI; mengganti `baseUrl` saat kunci tersimpan wajib menyertakan `apiKey` baru.

### Pembaruan aplikasi
- `GET /update` — versi terpasang, `updateUrl`, izin pasang aplikasi, info
  rilis terakhir, status unduhan (`none|downloading|complete|failed`), pesan.
- `POST /update/check` — fetch `update.json`; `400` bila gagal/tidak valid.
- `POST /update/download` (`202`) — mulai DownloadManager untuk `apkUrl` dari
  cek terakhir (path harus `.apk`).
- `POST /update/install` — bila unduhan selesai: salin ke storage privat
  (staging), verifikasi paket/versionCode/sertifikat, lalu buka penginstel
  sistem di HP; `409` bila belum selesai, `403` bila izin pasang belum aktif.

### Config, Doctor, Log, Sistem
- `GET /config/export` — config publik (tanpa secret), `no-store`.
- `GET /config/defaults` — nilai bawaan publik (untuk editor JSON), `no-store`.
- `POST /config/import` — impor JSON ≤256 KB (`413` bila lebih), merge dengan
  config terkini secara atomik, hash password dipertahankan, aturan ganti
  `aiBaseUrl` berlaku.
- `POST /config/reset` — reset semua field ke bawaan kecuali
  `httpApiPasswordHash` (tidak direset lewat HTTP).
- `GET /doctor` — readiness perangkat + hasil `Doctor.runAll` terakhir (cache
  memori). `POST /doctor/run` — jalankan pemeriksaan lengkap.
- `POST /doctor/grant` (root) — grant izin via root; `POST /doctor/launcher`
  (root) — pasang launcher `service.d`.
- `GET /log/friendly?lines=N` — entri terstruktur `{time,level,tag,message,
  friendly,raw}` (1..500 baris; `friendly` null untuk noise internal).
- `GET /log/export?lines=N` — teks mentah log (`text/plain`, 1..600 baris).
- `GET /system` — versi, perangkat, Android/SDK, root, LAN IP, URL dashboard,
  status/port API, `passwordSet`, `techMode`, daftar endpoint (`ENDPOINTS`).

## Dashboard web

`GET /` menampilkan dashboard 13 tab: **Beranda, Jaringan, APN, Band,
Tethering & STB, ADB & Remote, Baterai, Notifikasi, Keamanan, Pembaruan,
Sistem & Doctor, Log, Pengaturan**. Fitur:

- Login password disimpan di `localStorage` (dikirim via `X-Password`); 401
  mengembalikan layar login. Tombol Keluar menghapus sesi lokal.
- Polling ringan 5 detik (status global + tab aktif; jeda saat tab browser
  tidak terlihat). Data berat (`/doctor`, `/apn`) dimuat saat tab dibuka.
- Semua aksi destruktif/root memakai modal konfirmasi `<dialog>` (fokus masuk,
  Escape menutup, fokus kembali ke pemicu).
- Form memakai skema `Config` (unit detik/menit/KB dikonversi otomatis) dan
  hanya mengirim field terkait lewat `POST /config`; editor JSON memakai
  `GET /config` + `POST /config` (secret tidak ikut).
- Modal APN mendukung tambah/ubah/hapus/pilih/preset/import/ekspor; password
  APN tidak pernah dikembalikan API (update tanpa field `password`
  mempertahankan password lama).
- Tema gelap mengikuti token aplikasi (`design-system/modem-agent/MASTER.md`
  + override `pages/dashboard.md`), responsif 375/768/1024/1440, target sentuh
  ≥44px, fokus terlihat, `prefers-reduced-motion`.
- Aksi yang tetap membutuhkan layar HP: dialog izin runtime Android, layar
  Optimasi Baterai / Sumber tidak dikenal, penginstel APK sistem, dan
  pemberian izin root Magisk.

## Kontrol ADB

```bash
adb shell am broadcast -a com.modemagent.REFRESH
adb shell am broadcast -a com.modemagent.STATUS     # tulis /sdcard/ModemAgent/status.txt
adb shell am broadcast -a com.modemagent.START
adb shell am broadcast -a com.modemagent.STOP
```

## Pembaruan

`update.json` berisi `versionCode`, `versionName`, `apkUrl`, `notes`. Menu
Pembaruan Aplikasi (APK maupun dashboard) membandingkan `versionCode`,
mengunduh APK via DownloadManager, menyalinnya ke penyimpanan privat aplikasi,
lalu memverifikasi nama paket `com.modemagent`, `versionCode` lebih baru dari
aplikasi terpasang, dan kesamaan sertifikat penanda tangan sebelum membuka
penginstel sistem. Di Android 7.1 aktifkan **Pengaturan → Keamanan → Sumber
tidak dikenal**; Android 8+ memakai layar izin per-aplikasi.

## Risiko residual yang disengaja (batasan perangkat/pengguna)

- Server bind ke `0.0.0.0` dan memakai **HTTP plaintext** di LAN; password
  dikirim lewat header `X-Password` dan disimpan `localStorage` dashboard.
  Gunakan hanya di LAN/USB tether yang tepercaya; TLS belum tersedia.
- Password default `123456` dipertahankan untuk kompatibilitas dan reset via
  APK; segera ubah lewat **Pengaturan → Ubah Password API**. Hash memakai
  PBKDF2-HMAC-SHA1 10.000 iterasi (desain lama dipertahankan agar hash
  tersimpan tetap valid); rate limit 240/menit/IP, tanpa lockout akun.
- `/apn/export` tetap mengekspor daftar APN tanpa password; kredensial APN
  lengkap hanya lewat ekspor APK.
- **Pemegang password API dipercaya penuh:** mereka dapat mengubah konfigurasi
  (termasuk `updateUrl`/`aiBaseUrl` ke host lokal/LAN) dan menjalankan aksi
  root (takeover, ADB TCP, routing STB, reboot). Lindungi password API dan
  gunakan server hanya di LAN/USB tether tepercaya.
