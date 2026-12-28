# Kontribusi

## Prinsip

- **Dukungan hanya untuk perangkat yang diuji.** Hanya perangkat di bagian *Tested on device* README yang sudah diuji; perangkat lain belum tentu didukung.
- **Satu kode utama.** Tidak ada versi/branch porting per perangkat. Sesuaikan bagian device-specific di repo, lalu kirim PR.
- Kontribusi lewat fork + pull request ke branch `main`.

## Bagian yang biasanya perlu disesuaikan

- `sys/Tethering.kt` — nama interface (mis. `rndis0`) dan hidden API `setUsbTethering`.
- `sys/BatteryLimiter.kt` — path node charging.
- `sys/Airplane.kt` — metode `settings` vs `cmd connectivity`.
- `sys/AdbHealth.kt`, `sys/ApnCli.kt`, `sys/BandCli.kt` — perilaku `adbd`, provider APN, lock band MediaTek/AT.
- `scripts/install-adb.sh`, `scripts/01-modem-agent.sh` — path/izin dan nama paket.
- `core/Watchdog.kt`, `sys/PowerSaver.kt`, `core/DeviceReadiness.kt` — perilaku khusus ROM/Android.

## Sebelum PR

1. Jalankan `./scripts/verify.sh` — unit/Robolectric test, `assembleDebug`, dan lint harus **PASS**.
2. Uji manual per [docs/TEST_CHECKLIST.md](docs/TEST_CHECKLIST.md); sertakan log Doctor atau langkah reproduksi.
3. Jelaskan perubahan + perangkat yang dipakai untuk menguji.

## Keamanan

- Jangan commit keystore, `signing/keystore.properties`, token, atau config pribadi.
- Hindari menambah endpoint/aksi berbahaya tanpa validasi; ikuti pola whitelist dan verifikasi readback yang sudah ada.
