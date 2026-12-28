# Arsitektur

## Komponen

- `core/AgentService.kt` — foreground service berisi state machine (probe → Mode Pesawat → tethering → verifikasi → reboot eskalasi), `START_STICKY`, Watchdog AlarmManager 2 menit; menjalankan HTTP API dan meneruskan aksi antrean API ke handler service.
- `core/` — Config/ConfigStore (update atomik `mutateChecked`), PasswordAuth, AgentState, Stats, IpTracker, Notifier/Telegram, ApkInstall, Updater, Doctor, LogFormatter, DeviceReadiness, Takeover, AiScanner.
- `sys/` — akses sistem via root (`Shell.kt`): Tethering/TetherCli, Airplane, AdbHealth, BatteryLimiter, Thermal, NetworkGuard, RadioInfo, SignalWatcher, ApnManager/ApnCli, BandManager/BandBackend/BandCli, StbRouting (policy routing per-UID via STB), DeviceProvisioner.
- `net/` — HttpApi + HttpRouter (JSON API + dashboard web); AgentApi/AgentApiRemote (handler full-remote per domain); ApiHooks (kontrak handler); DashboardHtml (dashboard self-contained 13 tab).
- `ui/` — MainActivity (4 tab: Beranda/Menu/Aktivitas/Pengaturan), ApnActivity, 11 manager, DoctorActivity, dialog/shared components.
- `receiver/` — BootReceiver, ActionReceiver, SmsReceiver, WatchdogReceiver; QS tile `RefreshTileService`.

## Alur pemulihan

1. Probe host sesuai `probeIntervalMs` (ICMP/TCP 443).
2. Setelah `failuresBeforeRefresh` gagal → REFRESH: Mode Pesawat ON → tunggu → OFF → tunggu data → verifikasi → tethering/guard → catat hasil; reboot eskalasi bila diaktifkan.
3. Watchdog memeriksa heartbeat dan menjalankan reboot terjadwal.

## Alur API & dashboard

1. `HttpApi` bind `0.0.0.0:httpApiPort` (maks 8 klien, deadline 10 detik, rate limit 240/menit per IP, body 8 KB/300 KB).
2. `HttpRouter` menangani auth `X-Password` (hash PBKDF2), endpoint lama, `/config`, `/log`, dan meneruskan endpoint full-remote ke `ApiHooks` → `AgentApi`/`AgentApiRemote`.
3. Operasi config memakai `ConfigStore.mutateChecked` (baca-ubah-tulis atomik); aksi antrean (refresh/reboot/airplane-test/start/stop service) diposting ke handler `AgentService`.
4. `DashboardHtml` menyajikan UI self-contained; data dinamis di-escape dan secret tidak pernah dikirim ke klien.

## Keamanan

- Tidak ada penulisan NVRAM langsung; aksi berisiko memakai readback/verifikasi dan fail-safe.
- Mode Teknis (default OFF) menyembunyikan detail teknis dari tampilan utama.
- Kesiapan Perangkat menangani izin/baterai/launcher secara eksplisit untuk perangkat target (Android 7.1).
- API memakai password hash PBKDF2-HMAC-SHA1 + salt, tanpa pemantulan secret, validasi whitelist `Takeover`, dan batas ukuran request; risiko residual HTTP LAN dijelaskan di [API.md](API.md).
