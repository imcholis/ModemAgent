# Checklist Uji Manual (Android 7.1, Magisk)

Checklist generik untuk perangkat target yang sudah mendukung fitur-fitur aplikasi.

## 1. Izin & root
- [ ] Doctor → Kesiapan Perangkat → Minta Izin Aplikasi; izinkan SMS, telepon, panggilan, penyimpanan.
- [ ] `adb shell pm grant com.modemagent android.permission.WRITE_SECURE_SETTINGS` atau tombol **Aktifkan via Root** → Izin sistem tulis "Siap".
- [ ] Tanpa root: tombol root disabled + baris Akses root menjelaskan langkah ADB.

## 2. Optimasi baterai
- [ ] Tekan **Optimasi Baterai** → dialog sistem → izinkan → status Optimasi baterai "Aktif".

## 3. Launcher service.d
- [ ] Tekan **Pasang Launcher** (root) → status "Terpasang & executable"; `adb shell su -c "ls -l /data/adb/service.d/01-modem-agent.sh"` → `-rwxr-xr-x`.
- [ ] Reboot → AgentService berjalan otomatis.

## 4. OTA / pasang aplikasi tidak dikenal
- [ ] API 25: tombol **Buka Izin** membuka ACTION_SECURITY_SETTINGS; aktifkan Sumber tidak dikenal.
- [ ] API 26+: membuka ACTION_MANAGE_UNKNOWN_APP_SOURCES dengan package URI.
- [ ] Unduh update → penginstal terbuka; bila izin belum aktif muncul pesan + pengaturan.

## 5. Data Saver & regresi
- [ ] Aktifkan Penghemat Data → Doctor peringatan; kecualikan aplikasi → status berubah.
- [ ] Service restart setelah reboot, Watchdog 2 menit, APN/Band/Tethering/ADB, Telegram/SMS, OTA.

## 6. Dashboard & API
- [ ] Buka `http://<ip-perangkat>:8080/`, login dengan password API, cek 13 tab tampil dan data status/jaringan/sistem terisi.
- [ ] Tanpa header `X-Password` → `401`; `GET /health` → `{"ok":true}`; body >8 KB ke endpoint umum → `413`.
- [ ] Ubah password via dashboard (wajib password lama) lalu login ulang; reset ke `123456` hanya dari APK.
- [ ] `POST /config`/`/config/import` invalid → `400` tanpa mengubah config; `/config/reset` mempertahankan password API; `/config/import` >256 KB → `413`.
- [ ] Aksi root (refresh/reboot/band/STB/ADB/takeover) memerlukan password + root; aksi destruktif memakai modal konfirmasi di dashboard.
- [ ] Dashboard tetap berfungsi tanpa internet (tanpa CDN/font eksternal) dan responsif di 375/768/1024/1440 px.
