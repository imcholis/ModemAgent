# Kontribusi

Terima kasih ingin membantu pengembangan Modem Agent.

## Prinsip

- **Tidak ada klaim dukungan untuk semua perangkat.** Hanya perangkat pada bagian *Tested on device* di README yang sudah diuji; perangkat lain belum tentu didukung.
- **Tidak ada versi/branch porting terpisah per perangkat.** Jika ingin menyesuaikan untuk perangkat lain, edit langsung bagian yang device-specific di repo, lalu kirim PR. Ini menjaga satu kode utama dan menghindari banyak versi porting.
- **Jangan menaikkan versi di PR/perubahan rutin** (`versionCode`/`versionName` di `app/build.gradle.kts`) dan **jangan membuat tag atau GitHub release**. Maintainer menentukan versi dan rilis setelah pengujian.
- Perubahan kode rutin langsung di-push ke `main`. Kontribusi eksternal lewat fork + pull request ke `main`.

## Bagian yang biasanya perlu disesuaikan

- `sys/Tethering.kt` — nama interface (mis. `rndis0`) dan hidden API `setUsbTethering`.
- `sys/BatteryLimiter.kt` — path node charging.
- `sys/Airplane.kt` — metode `settings` vs `cmd connectivity`.
- `sys/AdbHealth.kt`, `sys/ApnCli.kt`, `sys/BandCli.kt` — perilaku `adbd`, provider APN, band lock MediaTek/AT.
- `scripts/install-adb.sh`, `scripts/01-modem-agent.sh` — path/izin dan nama paket.
- `core/Watchdog.kt`, `sys/PowerSaver.kt`, `core/DeviceReadiness.kt` — perilaku khusus ROM/Android.

## Sebelum membuat PR

1. Jalankan `./scripts/verify.sh` — unit/Robolectric test, `assembleDebug`, dan lint harus **PASS**.
2. Uji manual mengikuti [docs/TEST_CHECKLIST.md](docs/TEST_CHECKLIST.md); sertakan log Doctor atau langkah reproduksi.
3. Jelaskan perubahan dan perangkat yang dipakai untuk menguji (jangan klaim dukungan untuk semua perangkat).

## Keamanan

- Jangan commit keystore, `signing/keystore.properties`, token, atau config pribadi.
- Hindari menambah endpoint/aksi berbahaya tanpa validasi; ikuti pola whitelist dan verifikasi readback yang sudah ada.
