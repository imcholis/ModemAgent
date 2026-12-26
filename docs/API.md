# HTTP API & Kontrol ADB

## HTTP API
Default `http://<ip-modem>:8080/` dengan password default **`123456`**. Semua endpoint selain `GET /`, `/dashboard`, dan `/health` memerlukan header `X-Password: <password>` (lihat Pengaturan › Layanan & Kredensial atau menu Akses API & Dashboard); password lewat query ditolak. Password disimpan sebagai hash PBKDF2-HMAC-SHA1 + salt di config, bukan plaintext. Ubah password lewat dashboard web atau APK (wajib konfirmasi password lama); `POST /password` menerima `{"oldPassword":"...","newPassword":"..."}` dan menolak password lama yang salah. Reset ke `123456` hanya tersedia di APK Android (tidak ada endpoint reset). `GET /config` dan `/status` mengembalikan config tanpa secret (hash password/API key dihapus); `POST /config` tetap merge dengan nilai tersimpan tetapi tidak dapat mengubah hash password. Server melayani maksimal 8 klien bersamaan dengan deadline total 10 detik untuk header/body, serta rate limit 240 request/menit per alamat IP (kelebihan dibalas `429`).
- `GET /`, `/dashboard`, `/health`, `/status`, `/version`, `/stats`, `/config`, `/log`, `/apn`, `/band`
- `POST /refresh`, `/reboot`, `/airplane-test`, `/adbkey`, `/config`, `/password`, `/apn/save`, `/apn/delete`, `/apn/select`, `/apn/restore`, `/band/lock`, `/band/rat`, `/band/reset`

## Kontrol ADB
```bash
adb shell am broadcast -a com.modemagent.REFRESH
adb shell am broadcast -a com.modemagent.STATUS     # tulis /sdcard/ModemAgent/status.txt
adb shell am broadcast -a com.modemagent.START
adb shell am broadcast -a com.modemagent.STOP
```

## Pembaruan
`update.json` berisi `versionCode`, `versionName`, `apkUrl`, `notes`. Menu Pembaruan Aplikasi membandingkan `versionCode`, mengunduh APK via DownloadManager, menyalinnya ke penyimpanan privat aplikasi, lalu memverifikasi nama paket `com.modemagent`, `versionCode` lebih baru dari aplikasi terpasang, dan kesamaan sertifikat penanda tangan sebelum membuka penginstal sistem. Di Android 7.1 aktifkan **Pengaturan → Keamanan → Sumber tidak dikenal**; Android 8+ memakai layar izin per-aplikasi melalui tombol **Pengaturan Izin Pasang**.
