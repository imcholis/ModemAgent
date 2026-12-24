# HTTP API & Kontrol ADB

## HTTP API
Default `http://<ip-modem>:8080/`. Sertakan header `X-Token: <httpApiToken>` (lihat Pengaturan › Layanan & Kredensial atau menu Akses API & Dashboard); token lewat query `?token=` ditolak. `GET /config` mengembalikan config tanpa secret (token/API key dihapus); `POST /config` tetap merge dengan nilai tersimpan. Server melayani maksimal 8 klien bersamaan dengan deadline total 10 detik untuk header/body, serta rate limit 240 request/menit per alamat IP (kelebihan dibalas `429`).
- `GET /`, `/dashboard`, `/health`, `/status`, `/version`, `/stats`, `/config`, `/log`, `/apn`, `/band`
- `POST /refresh`, `/reboot`, `/airplane-test`, `/adbkey`, `/config`, `/apn/save`, `/apn/delete`, `/apn/select`, `/apn/restore`, `/band/lock`, `/band/rat`, `/band/reset`

## Kontrol ADB
```bash
adb shell am broadcast -a com.modemagent.REFRESH
adb shell am broadcast -a com.modemagent.STATUS     # tulis /sdcard/ModemAgent/status.txt
adb shell am broadcast -a com.modemagent.START
adb shell am broadcast -a com.modemagent.STOP
```

## Pembaruan
`update.json` berisi `versionCode`, `versionName`, `apkUrl`, `notes`. Menu Pembaruan Aplikasi membandingkan `versionCode`, mengunduh APK via DownloadManager, menyalinnya ke penyimpanan privat aplikasi, lalu memverifikasi nama paket `com.modemagent`, `versionCode` lebih baru dari aplikasi terpasang, dan kesamaan sertifikat penanda tangan sebelum membuka penginstal sistem. Di Android 7.1 aktifkan **Pengaturan → Keamanan → Sumber tidak dikenal**; Android 8+ memakai layar izin per-aplikasi melalui tombol **Pengaturan Izin Pasang**.
