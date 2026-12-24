# Troubleshooting

## Izin & kesiapan perangkat
- **Optimasi baterai:** Doctor → Kesiapan Perangkat → **Optimasi Baterai**, atau `adb shell dumpsys deviceidle whitelist +com.modemagent`.
- **Izin istimewa:** `adb shell pm grant com.modemagent android.permission.WRITE_SECURE_SETTINGS` dan `adb shell appops set com.modemagent android:write_settings allow`; atau tombol **Aktifkan via Root** (Magisk).
- **Launcher boot Magisk:** tombol **Pasang Launcher** di Doctor, atau salin `scripts/01-modem-agent.sh` ke `/data/adb/service.d/` mode 755.
- **OTA:** Android 7.1 → Pengaturan → Keamanan → Sumber tidak dikenal; Android 8+ → tombol **Pengaturan Izin Pasang**.
- **Data Saver:** penghemat data aktif dapat membatasi latar belakang; Doctor menampilkan status/peringatan.

## Masalah umum
- **Service berhenti:** pastikan optimasi baterai dikecualikan + izin root/Magisk; cek Watchdog dan log Aktivitas.
- **Internet tidak pulih:** cek Mode Pemulihan/host, versi Auto Mode Pesawat (V1/V2), dan log Aktivitas.
- **Tethering mati:** cek Sharing USB dan Pulihkan Otomatis Jika Macet.
- **Band lock tidak tersedia:** perangkat non-MediaTek/tanpa EngineerMode → "Tidak didukung".
- **Update gagal:** cek `update.json` dan izin pasang aplikasi.
- **ADB tidak terdeteksi:** tekan Perbaiki ADB di menu ADB & Remote; pastikan kabel USB dan fungsi ADB aktif.
