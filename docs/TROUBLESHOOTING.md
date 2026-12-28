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

## Dashboard & API
- **Dashboard tidak bisa dibuka:** pastikan toggle di **Menu → Akses API & Dashboard** aktif, port sesuai (`httpApiPort`, default 8080), dan HP/laptop satu jaringan; cek `http://<ip-perangkat>:8080/health` → `{"ok":true}`.
- **401 Unauthorized / password salah:** password dikirim lewat header `X-Password` (bukan query string). Default `123456`; ubah lewat dashboard (**Pengaturan → Ubah Password API**) atau **Akses API & Dashboard → Password API → Ubah Password**. Lupa password → reset ke default hanya dari APK Android (tidak ada endpoint reset).
- **413 / 429:** body terlalu besar (8 KB umum, 300 KB config/import, impor 256 KB) atau kena rate limit 240 request/menit per IP; tunggu satu menit lalu ulangi.
- **403 butuh root:** pastikan izin root Magisk aktif dan sudah diberikan; tanpa root hanya endpoint baca/monitor yang tersedia.
- **Scan konflik gagal / tidak lengkap:** `POST /security/takeover` parsial (`400`, `partial:true`) menyisakan item gagal di cache; ulangi `{"all":true}` setelah masalah root/file diperbaiki. Detail kode status ada di [API.md](API.md).

## Internet via STB (khusus app)
Fitur ini hanya merutekan traffic UID app Modem Agent sendiri lewat STB OpenWRT (table 100 + rule UID priority 12000). Tidak mengubah konfigurasi STB, firewall, DHCP, inject, atau Tailscale; STB tetap harus dalam kondisi siap.
- **Prasyarat:** root/Magisk, **Sharing USB** aktif (`rndis0` HP = `192.168.42.129`), STB sudah menjalankan inject, dan **Tailscale di STB OFF**. IP peer STB di `usb0` bersifat DHCP dinamis (pernah `.50`, `.81`, `.160`, `.203`, `.253`) dan dideteksi otomatis dari neighbor/ARP — jangan di-hardcode.
- **Gejala Tailscale STB aktif:** ping/`adb` laptop → HP gagal, atau traffic app kena redirect kuota (`302 https://tsel.me/worryfree`, HTTPS gagal). Di STB cek:
  - `tailscale status` (tidak boleh running)
  - `ip rule show` (tidak boleh ada rule priority `5270` lookup `52`)
  - `ip route show table 52` (tidak boleh ada `192.168.42.0/24 dev tailscale0`)
  - `ip route get 192.168.42.129` (harus `dev usb0`)
- **Cek di STB:** `ip -br addr show usb0`, `ip neigh show dev usb0`. Inject STB harus mencakup traffic yang berasal dari `usb0` lalu kembali keluar `usb0` (bukan hanya source LAN `192.168.1.0/24`).
- **Cek di HP (root):** `ip neigh show dev rndis0` (peer STB), `ip rule show | grep "lookup 100"`, `ip route show table 100`, `ip route get 1.1.1.1 uid $(stat -c %u /data/data/com.modemagent)` (harus `dev rndis0` via IP STB).
- **Status di UI:** "Menunggu Sharing USB" = tethering mati (rule belum dipasang); "Gagal" + "Error Terakhir" = lihat pesan (mis. `Butuh root`, `Interface tethering tidak ditemukan`, `STB tidak ditemukan di subnet 192.168.42.0/24`, `Rule routing STB memakai priority lama`, atau `Table 100 dipakai rule lain`). Tombol **Terapkan Ulang** dan **Bersihkan** membantu debug.
- **Catatan priority:** rule memakai priority **12000** (sebelum rule fwmark netd di 13000/19000); priority 21000 tidak berfungsi di Android 7.1.2 karena didahului fwmark netd. Rule lama di 21000 otomatis dibersihkan.
- **DNS:** resolver Android (`netd`) berjalan di UID lain, jadi resolusi nama host tetap lewat jalur seluler; koneksi IP/HTTP app tetap lewat STB. Jika nama gagal resolve, periksa koneksi data seluler/netd.
- **Rollback:** matikan toggle, atau via root: `ip rule del uidrange <uid>-<uid> lookup 100 pref 12000; ip route flush table 100` (hanya menyentuh rule/table milik app ini).

## Remote scrcpy via ADB TCP lewat STB
Jalur: laptop (`192.168.1.x`) → STB `br-lan` (`192.168.1.2`) → route `192.168.42.0/24 dev usb0` → HP `rndis0` `192.168.42.129:5555` (adbd TCP). Tidak perlu port-forward/DNAT di STB dan USB HP tetap tercolok ke STB.
- **Prasyarat:** Tailscale di STB **OFF** (tidak ada `192.168.42.0/24 dev tailscale0` di table 52 / rule 5270), port ADB TCP `5555` aktif (`service.adb.tcp.port=5555`, listener `/proc/net/tcp` port `15B3` state `0A`), dan laptop satu jaringan dengan STB.
- **Cek cepat dari laptop:** `ping 192.168.42.129` harus reply; `adb devices` harus menampilkan `192.168.42.129:5555 device`.
- **Perintah di laptop:**
  ```text
  adb connect 192.168.42.129:5555
  scrcpy -s 192.168.42.129:5555 --force-adb-forward
  ```
  `--force-adb-forward` dipakai karena `adb reverse` tidak berfungsi di kombinasi Android 7.1.2 + adb modern (`scrcpy -s` polos gagal dengan `adb reverse returned with value 1`); opsi ini memakai `adb forward` dan tetap tanpa port-forward STB.
- **Unauthorized pertama kali:** terima dialog izin di layar HP, atau pasang kunci publik laptop di kartu **Kunci Akses ADB** (atau `POST /adbkey` dengan `X-Password`).
- **ADB USB dari STB:** saat adbd pindah ke TCP, koneksi ADB USB di STB putus sementara. Kembalikan dengan `adb usb`/`setprop service.adb.tcp.port -1` + restart adbd, atau set **Port ADB TCP** ke `0` di menu ADB & Remote (listener TCP dimatikan lewat `AdbHealth.disableTcp`; nilai bawaan config 5555 tidak diubah, jadi aktifkan lagi dengan mengisi port 5555).
- **Laptop tidak bisa menjangkau HP:** cek Tailscale STB off dan `ip route get 192.168.42.129` di STB harus `dev usb0`. Jika direct route STB tidak tersedia, fallback manual DNAT di STB (di luar fitur app).
