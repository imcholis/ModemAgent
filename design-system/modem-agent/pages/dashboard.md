# Page Override: Dashboard Web (Modem Agent)

> Override ini menggantikan aturan warna/efek MASTER untuk dashboard web lokal
> agar konsisten dengan tema gelap aplikasi Android (`res/values/colors.xml`).
> Aturan tipografi, spacing, checklist, dan anti-pattern MASTER tetap berlaku.

## Alasan Override

MASTER digenerate dengan palet terang, sedangkan aplikasi Modem Agent memakai
tema gelap netral (`bg #0D0F12`). Dashboard web harus terbaca nyaman di HP/laptop,
hemat daya, dan setara dengan UI Android. Hasil `ui-ux-pro-max` (`dark network
modem admin dashboard`, style Dark Mode / App Shell) mendukung palet gelap
berkontras tinggi; token di bawah memakai warna aplikasi sebagai sumber utama.

## Design Tokens (Dark)

| Token | Nilai | Peran |
|---|---|---|
| `--bg` | `#0D0F12` | Latar halaman |
| `--surface` | `#161A1F` | Kartu / panel |
| `--surface-2` | `#1F252C` | Input, item daftar, chip |
| `--outline` | `#2D343D` | Border 1px |
| `--text` | `#F3F5F7` | Teks utama (kontras > 14:1 di surface) |
| `--muted` | `#9AA4B2` | Teks sekunder (kontras > 6:1 di surface) |
| `--primary` | `#2F7DF6` | Aksi utama / link |
| `--primary-strong` | `#2563EB` | Tombol primer hover/active |
| `--secondary` | `#7AB0FF` | Aksen nilai/status |
| `--success` | `#34D399` | Terhubung / sukses |
| `--warning` | `#FBBF24` | Menunggu / peringatan |
| `--error` | `#F87171` | Gagal / destruktif |
| `--radius` | `16px` (kartu), `12px` (tombol/input) | Sudut |

- Font: `Fira Sans, system-ui, -apple-system, "Segoe UI", Roboto, sans-serif`;
  heading/mono: `Fira Code, ui-monospace, SFMono-Regular, Menlo, monospace`.
  Jangan memuat Google Fonts/CDN (dashboard wajib jalan tanpa internet); font
  hanya dipakai bila terpasang lokal.
- Kontras teks minimal 4.5:1; status tidak hanya bergantung warna (sertakan label).

## Pattern

- App Shell: top bar status global + navigasi tab (desktop: rail/sidebar kiri;
  mobile: tab bar scroll horizontal di atas konten), konten panel per kategori.
- Status strip (KPI) di Beranda: status internet, phase, root, baterai, tether.
- Form memakai label terlihat + helper/error dekat field; tombol destruktif
  memakai warna error dan selalu lewat modal konfirmasi (`<dialog>` native).
- Modal konfirmasi: fokus masuk saat buka, Tab trap, Escape menutup, fokus kembali
  ke tombol pemicu; `aria-modal`/label jelas.
- Loading: tombol disabled + teks "Memproses…" saat request; feedback sukses/gagal
  di toast/alert global yang bisa dibaca screen reader (`role="status"`).
- Responsif: 375px (1 kolom, tab scroll), 768px (2 kolom), 1024px+ (sidebar +
  grid 2–3 kolom). Tidak ada horizontal scroll; target sentuh ≥ 44px.
- Ikon memakai SVG inline sederhana (tanpa emoji sebagai ikon); `prefers-reduced-motion`
  mematikan transisi.
- Aksi berisiko (reboot, stop/start service, Apn select/delete, band lock/reset,
  STB enable/cleanup/reapply, ADB TCP, takeover/konfilik, update install, reset/
  import config) wajib konfirmasi modal berisi ringkasan efek.

## Anti-Pattern Tambahan

- ❌ CDN/font/script eksternal (wajib self-contained).
- ❌ Menampilkan hash password, token Telegram, chat ID, API key AI, atau password
  APN di response/UI (form write-only; status hanya "Terisi"/"Belum diatur").
- ❌ Form konfigurasi yang menyimpan otomatis tanpa tombol Simpan yang jelas.
- ❌ Polling berat (GET /doctor, /apn, /band) tiap detik; poll status ringan saja.
