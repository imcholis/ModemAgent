# Arsitektur

## Komponen
- `core/AgentService.kt` — foreground service berisi state machine (probe → Mode Pesawat → tethering → verifikasi → reboot eskalasi), `START_STICKY`, Watchdog AlarmManager 2 menit.
- `sys/` — akses sistem via root (`Shell.kt`): Tethering/TetherCli, Airplane, AdbHealth, BatteryLimiter, Thermal, NetworkGuard, RadioInfo, SignalWatcher, ApnManager/ApnCli, BandManager/BandBackend/BandCli, StbRouting (policy routing per-UID via STB), DeviceProvisioner.
- `core/` — Config/ConfigStore, AgentState, Stats, IpTracker, Notifier/Telegram, ApkInstall, Updater, Doctor, LogFormatter, DeviceReadiness.
- `net/` — HttpApi + HttpRouter (JSON + dashboard web).
- `ui/` — MainActivity (4 tab: Beranda/Menu/Aktivitas/Pengaturan), ApnActivity, 11 manager, DoctorActivity, dialog/shared components.
- `receiver/` — BootReceiver, ActionReceiver, SmsReceiver, WatchdogReceiver; QS tile `RefreshTileService`.

## Alur pemulihan
1. Probe host sesuai `probeIntervalMs` (ICMP/TCP 443).
2. Setelah `failuresBeforeRefresh` gagal → REFRESH: Mode Pesawat ON → tunggu → OFF → tunggu data → verifikasi → tethering/guard → catat hasil; reboot eskalasi bila diaktifkan.
3. Watchdog memeriksa heartbeat dan menjalankan reboot terjadwal.

## Keamanan
- Tidak ada penulisan NVRAM langsung; aksi berisiko memakai readback/verifikasi dan fail-safe.
- Mode Teknis (default OFF) menyembunyikan detail teknis dari tampilan utama.
- Kesiapan Perangkat menangani izin/baterai/launcher secara eksplisit untuk perangkat target (Android 7.1).
