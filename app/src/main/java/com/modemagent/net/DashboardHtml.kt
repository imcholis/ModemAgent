package com.modemagent.net

/**
 * Dashboard web lokal self-contained (tanpa CDN/aset eksternal) untuk HTTP API.
 * Dipisah per bagian agar literal Kotlin tetap di bawah batas class constant pool
 * dan mudah dirawat; seluruh JS/CSS inline dan aman untuk LAN tanpa internet.
 */
object DashboardHtml {
    @Volatile
    private var cached: String? = null

    fun content(): String {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val html = buildString {
                append(PART_CSS)
                append(PART_HTML)
                append(JS_CORE)
                append(JS_TABS_A)
                append(JS_TABS_B)
                append(JS_TABS_C)
                append(JS_TABS_D)
                append(JS_TABS_E)
                append(PART_END)
            }
            cached = html
            return html
        }
    }

    private const val PART_CSS = """<!doctype html>
<html lang="id"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="color-scheme" content="dark">
<title>Modem Agent</title>
<style>
:root{--bg:#0d0f12;--surface:#161a1f;--surface2:#1f252c;--outline:#2d343d;--control:#6b7684;--text:#f3f5f7;--muted:#9aa4b2;--primary:#2f7df6;--primaryStrong:#2563eb;--secondary:#7ab0ff;--success:#34d399;--warning:#fbbf24;--error:#f87171;--radius:16px;--radiusSm:12px}
*{box-sizing:border-box}
html{font-size:16px;scroll-padding-top:64px}
.sr-only{position:absolute;width:1px;height:1px;margin:-1px;padding:0;overflow:hidden;clip:rect(0 0 0 0);white-space:nowrap;border:0}
body{margin:0;font-family:"Fira Sans",system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;background:var(--bg);color:var(--text);line-height:1.45;font-size:15px}
[hidden]{display:none!important}
h1,h2,h3{font-family:"Fira Code",ui-monospace,SFMono-Regular,Menlo,monospace;line-height:1.2;margin:0 0 8px}
h1{font-size:24px}h2{font-size:15px;letter-spacing:.01em}h3{font-size:13px}
p{margin:6px 0}
a{color:var(--secondary)}
button,input,select,textarea{font:inherit;color:var(--text)}
button{cursor:pointer}
:focus-visible{outline:2px solid var(--secondary);outline-offset:2px}
input:focus-visible,select:focus-visible,textarea:focus-visible{outline:2px solid var(--secondary);outline-offset:2px}
.skip{position:absolute;left:-999px;top:8px;background:var(--primaryStrong);color:#fff;padding:10px 14px;border-radius:8px;z-index:100}
.skip:focus{left:8px}
.muted{color:var(--muted);font-size:12.5px}
.small{font-size:12px}
.mono,pre,code{font-family:"Fira Code",ui-monospace,SFMono-Regular,Menlo,monospace}
pre{margin:8px 0 0;padding:12px;background:var(--surface2);border:1px solid var(--outline);border-radius:var(--radiusSm);white-space:pre-wrap;word-break:break-word;font-size:12px;color:var(--muted);max-height:320px;overflow:auto}
code{background:var(--surface2);padding:1px 5px;border-radius:5px;font-size:12px}
.login{min-height:100vh;display:flex;align-items:center;justify-content:center;padding:20px}
.loginCard{width:min(420px,100%);background:var(--surface);border:1px solid var(--outline);border-radius:var(--radius);padding:24px;display:grid;gap:12px}
.topbar{position:sticky;top:0;z-index:20;display:flex;align-items:center;gap:12px;justify-content:space-between;padding:10px 16px;background:rgba(13,15,18,.96);border-bottom:1px solid var(--outline)}
.brand{display:flex;align-items:center;gap:10px;min-width:0}
.brandTitle{font-family:"Fira Code",ui-monospace,monospace;font-weight:700;font-size:15px}
.topStatus{color:var(--muted);font-size:12.5px;flex:1;text-align:center;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.topActions{display:flex;gap:8px;flex-shrink:0}
.dot{width:12px;height:12px;border-radius:50%;background:var(--warning);display:inline-block;flex-shrink:0;box-shadow:0 0 0 3px rgba(251,191,36,.15)}
.dot.ok{background:var(--success);box-shadow:0 0 0 3px rgba(52,211,153,.15)}
.dot.bad{background:var(--error);box-shadow:0 0 0 3px rgba(248,113,113,.15)}
.dot.warn{background:var(--warning);box-shadow:0 0 0 3px rgba(251,191,36,.15)}
.shell{display:grid;grid-template-columns:220px minmax(0,1fr);gap:0;min-height:calc(100vh - 56px)}
.nav{position:sticky;top:56px;align-self:start;padding:12px 10px;display:flex;flex-direction:column;gap:4px;max-height:calc(100vh - 56px);overflow:auto;border-right:1px solid var(--outline);background:var(--surface)}
.nav button{background:transparent;border:1px solid transparent;border-radius:10px;padding:10px 12px;text-align:left;color:var(--muted);min-height:44px;font-weight:600;transition:background .18s ease,color .18s ease,border-color .18s ease}
.nav button:hover{background:var(--surface2);color:var(--text)}
.nav button[aria-current="page"]{background:var(--primaryStrong);color:#fff;border-color:var(--primaryStrong)}
.content{padding:16px 18px 48px;max-width:1180px;width:100%;margin:0 auto;min-width:0}
.panel{display:grid;gap:12px}
.card{background:var(--surface);border:1px solid var(--outline);border-radius:var(--radius);padding:16px}
.card h2{font-size:15px;margin-bottom:10px}
.hero{display:grid;gap:10px}
.heroRow{display:flex;align-items:center;gap:12px}
.heroRow>div{min-width:0}
#heroSub{overflow-wrap:anywhere}
.heroTitle{font-size:22px;font-weight:700}
.grid{display:grid;gap:12px}
.kpis{grid-template-columns:repeat(auto-fill,minmax(150px,1fr))}
.kpi{background:var(--surface2);border:1px solid var(--outline);border-radius:var(--radiusSm);padding:10px 12px}
.kpi b{display:block;font-size:16px;margin-top:2px;word-break:break-word}
.kpi .muted{font-size:12px}
.chips{display:flex;flex-wrap:wrap;gap:6px}
.chip{background:var(--surface2);border:1px solid var(--outline);border-radius:999px;padding:4px 10px;font-size:12px;color:var(--muted)}
.chip.ok{border-color:rgba(52,211,153,.45);color:var(--success)}
.chip.bad{border-color:rgba(248,113,113,.5);color:var(--error)}
.chip.warn{border-color:rgba(251,191,36,.5);color:var(--warning)}
.badge{display:inline-block;background:var(--surface2);border:1px solid var(--outline);border-radius:999px;padding:1px 8px;font-size:11px;color:var(--muted);margin-left:4px}
.badge.ok{color:var(--success);border-color:rgba(52,211,153,.45)}
.badge.bad{color:var(--error);border-color:rgba(248,113,113,.5)}
.badge.warn{color:var(--warning);border-color:rgba(251,191,36,.5)}
.btn{background:var(--surface2);color:var(--text);border:1px solid var(--control);border-radius:var(--radiusSm);padding:10px 14px;font-weight:600;font-size:13px;min-height:44px;display:inline-flex;align-items:center;justify-content:center;gap:6px;transition:background .18s ease,border-color .18s ease,opacity .18s ease}
.btn:hover{background:#28303a}
.btn.primary{background:var(--primaryStrong);border-color:var(--primaryStrong);color:#fff}
.btn.primary:hover{background:#1d4ed8}
.btn.danger{background:rgba(248,113,113,.12);border-color:rgba(248,113,113,.55);color:#fecaca}
.btn.danger:hover{background:rgba(248,113,113,.22)}
.btn.small{min-height:44px;padding:8px 12px;font-size:12px;border-radius:10px}
.btn.icon{padding:8px 10px}
.btn:disabled,.btn[aria-disabled="true"]{opacity:.55;cursor:not-allowed}
.btnRow{display:flex;flex-wrap:wrap;gap:8px;margin-top:10px}
.row{display:flex;flex-wrap:wrap;gap:10px;align-items:flex-end}
.field{display:grid;gap:5px;font-size:13px;color:var(--muted);min-width:0}
.field b,.field span.lbl{color:var(--text);font-weight:600;font-size:13px}
input[type=text],input[type=password],input[type=number],input[type=url],select,textarea{width:100%;background:var(--surface2);border:1px solid var(--control);border-radius:10px;padding:10px 12px;min-height:44px;font-size:15px;color:var(--text);transition:border-color .18s ease,box-shadow .18s ease}
textarea{min-height:110px;resize:vertical}
input:focus,select:focus,textarea:focus{border-color:var(--primary);box-shadow:0 0 0 3px rgba(47,125,246,.22)}
input[type=checkbox]{width:20px;height:20px;min-height:20px;accent-color:var(--primary)}
.switchRow{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:8px 0;border-bottom:1px solid rgba(45,52,61,.55)}
label.switchRow,label.checkRow{cursor:pointer}
.switchRow:last-child{border-bottom:0}
.switchRow .swText{display:grid;gap:2px}
.switchRow .swText b{font-size:13.5px;font-weight:600}
.check{display:inline-flex;align-items:center;gap:8px;font-size:13px;color:var(--text);min-height:44px;cursor:pointer}
.formGrid{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:10px 14px;margin-top:4px}
.formGrid .full{grid-column:1/-1}
.item{display:flex;gap:10px;justify-content:space-between;align-items:flex-start;background:var(--surface2);border:1px solid var(--outline);border-radius:var(--radiusSm);padding:10px 12px;margin-top:8px}
.itemMain{min-width:0;display:grid;gap:3px}
.itemMain b{font-size:14px;word-break:break-word}
.itemMain .muted{word-break:break-word}
.itemActions{display:flex;flex-wrap:wrap;gap:6px;justify-content:flex-end;flex-shrink:0}
.list{display:grid;gap:0}
.checkRow{display:flex;gap:10px;align-items:flex-start;padding:8px 0;border-bottom:1px solid rgba(45,52,61,.45)}
.checkRow:last-child{border-bottom:0}
.checkRow .mark{width:20px;height:20px;border-radius:50%;flex-shrink:0;display:inline-flex;align-items:center;justify-content:center;font-size:11px;font-weight:700;background:var(--surface2);border:1px solid var(--outline)}
.checkRow .mark.ok{color:var(--success);border-color:rgba(52,211,153,.5)}
.checkRow .mark.bad{color:var(--error);border-color:rgba(248,113,113,.55)}
.checkRow .mark.off{color:var(--muted)}
.checkRow .txt{display:grid;gap:2px;min-width:0}
.checkRow .txt b{font-size:13.5px;word-break:break-word}
.checkRow .txt span{font-size:12px;color:var(--muted);word-break:break-word}
.logPreview{max-height:220px}
.logEntry{display:flex;gap:8px;padding:7px 0;border-bottom:1px solid rgba(45,52,61,.45);font-size:13px}
.logEntry:last-child{border-bottom:0}
.logEntry .lt{color:var(--muted);font-size:11.5px;flex-shrink:0;width:64px;padding-top:1px}
.logEntry .lv{width:8px;height:8px;border-radius:50%;margin-top:6px;flex-shrink:0;background:var(--muted)}
.logEntry .lv.WARN{background:var(--warning)}
.logEntry .lv.ERROR{background:var(--error)}
.logEntry .lv.EVENT{background:var(--primary)}
.logEntry .lm{word-break:break-word;min-width:0}
.logEntry.raw .lm{font-family:"Fira Code",ui-monospace,monospace;font-size:12px;color:var(--muted)}
.toasts{position:fixed;right:14px;bottom:14px;z-index:70;display:grid;gap:8px;max-width:min(360px,calc(100vw - 28px))}
.toast{background:var(--surface2);border:1px solid var(--outline);border-left:4px solid var(--primary);border-radius:12px;padding:10px 12px;font-size:13px;box-shadow:0 8px 24px rgba(0,0,0,.35);word-break:break-word}
.toast.ok{border-left-color:var(--success)}
.toast.err{border-left-color:var(--error)}
.busy{position:fixed;left:50%;bottom:16px;transform:translateX(-50%);z-index:80;background:var(--primaryStrong);color:#fff;padding:9px 16px;border-radius:999px;font-size:13px;font-weight:600;box-shadow:0 8px 24px rgba(0,0,0,.4)}
.dlg{border:1px solid var(--outline);border-radius:var(--radius);background:var(--surface);color:var(--text);padding:0;width:min(540px,calc(100vw - 24px));max-height:92vh}
.dlg::backdrop{background:rgba(0,0,0,.68);backdrop-filter:blur(3px)}
.dlgBody{padding:18px;display:grid;gap:10px;overflow:auto;max-height:86vh}
.dlgHead{display:flex;justify-content:space-between;align-items:center;gap:8px}
.dlgFoot{display:flex;justify-content:flex-end;gap:8px;padding-top:6px}
.inlineMsg{font-size:12.5px;color:var(--muted);min-height:18px}
.inlineMsg.err{color:var(--error)}
.inlineMsg.ok{color:var(--success)}
details summary{cursor:pointer;font-weight:600;padding:6px 0}
.nowrap{white-space:nowrap}
.right{text-align:right}
.warnBox{border:1px solid rgba(251,191,36,.45);background:rgba(251,191,36,.08);border-radius:12px;padding:10px 12px;color:#fde68a;font-size:12.5px;margin-top:8px}
.okBox{border:1px solid rgba(52,211,153,.4);background:rgba(52,211,153,.08);border-radius:12px;padding:10px 12px;color:#a7f3d0;font-size:12.5px;margin-top:8px}
.errBox{border:1px solid rgba(248,113,113,.45);background:rgba(248,113,113,.08);border-radius:12px;padding:10px 12px;color:#fecaca;font-size:12.5px;margin-top:8px}
@media (max-width:760px){
 html{scroll-padding-top:124px}
 .shell{grid-template-columns:1fr}
 .nav{position:sticky;top:52px;flex-direction:row;max-height:none;overflow-x:auto;overflow-y:hidden;border-right:0;border-bottom:1px solid var(--outline);padding:8px 10px;gap:6px;z-index:15}
 .nav button{white-space:nowrap;text-align:center;flex:0 0 auto;padding:8px 12px}
 .content{padding:12px 12px 48px}
 .topStatus{position:absolute;width:1px;height:1px;margin:-1px;padding:0;overflow:hidden;clip:rect(0 0 0 0);white-space:nowrap;border:0}
 .topbar{padding:8px 12px}
 .item{flex-direction:column}
 .itemActions{justify-content:flex-start}
}
@media (max-width:480px){
 .topActions .btn{padding:6px 9px}
 .heroTitle{font-size:19px}
 .card{padding:13px}
 .kpis{grid-template-columns:repeat(2,minmax(0,1fr))}
}
@media (prefers-reduced-motion:reduce){
 *{transition:none!important;animation:none!important;scroll-behavior:auto!important}
}
</style></head><body>
"""

    private const val PART_HTML = """<a class="skip" href="#main">Lewati navigasi</a>
<div id="login" class="login">
 <form class="loginCard" id="loginForm" onsubmit="login(event)">
  <h1>Modem Agent</h1>
  <p class="muted">Dashboard lokal modem. Semua request dikirim dengan header <code>X-Password</code>.</p>
  <label class="field">Password API
   <input id="pwd" type="password" autocomplete="current-password" placeholder="Password API (default 123456)">
  </label>
  <button class="btn primary" type="submit">Masuk</button>
  <div class="inlineMsg" id="loginMsg" role="alert"></div>
  <div class="muted">Default: 123456 · reset hanya dari APK Android</div>
 </form>
</div>
<header id="topbar" class="topbar" hidden>
 <div class="brand"><span id="topDot" class="dot" role="img" aria-label="Status koneksi"></span><div><div class="brandTitle">Modem Agent</div><div class="muted small" id="topVer">—</div></div></div>
 <div class="topStatus" id="topStatus">—</div>
 <div class="topActions"><button class="btn small" id="btnTopRefresh">Pulihkan</button><button class="btn small" id="btnLogout">Keluar</button></div>
</header>
<div id="shell" class="shell" hidden>
 <nav id="nav" class="nav" aria-label="Kategori dashboard">
  <button data-tab="beranda" aria-current="page">Beranda</button>
  <button data-tab="jaringan">Jaringan</button>
  <button data-tab="apn">APN</button>
  <button data-tab="band">Band</button>
  <button data-tab="tethering">Tethering &amp; STB</button>
  <button data-tab="adb">ADB &amp; Remote</button>
  <button data-tab="baterai">Baterai</button>
  <button data-tab="notifikasi">Notifikasi</button>
  <button data-tab="keamanan">Keamanan</button>
  <button data-tab="pembaruan">Pembaruan</button>
  <button data-tab="sistem">Sistem &amp; Doctor</button>
  <button data-tab="log">Log</button>
  <button data-tab="pengaturan">Pengaturan</button>
 </nav>
 <main id="main" class="content" tabindex="-1">
  <section class="panel" id="tab-beranda" hidden>
   <div class="card hero">
    <div class="heroRow"><span id="heroDot" class="dot"></span><div><div class="heroTitle" id="heroTitle">Memuat…</div><div class="muted" id="heroSub">—</div></div></div>
    <div class="chips" id="heroChips"></div>
   </div>
   <div class="grid kpis" id="homeKpis"></div>
   <div class="card">
    <h2>Aksi Cepat</h2>
    <div class="btnRow">
     <button class="btn primary" id="btnRefresh">Pulihkan Koneksi</button>
     <button class="btn" id="btnProbe">Tes Koneksi</button>
     <button class="btn" id="btnAirplaneTest">Tes Auto Mode Pesawat</button>
     <button class="btn danger" id="btnReboot">Reboot</button>
    </div>
    <div class="btnRow">
     <button class="btn" id="btnStartService">Jalankan Agent</button>
     <button class="btn" id="btnStopService">Hentikan Agent</button>
     <label class="check"><input type="checkbox" id="chkEnabled"> Agent aktif (policy)</label>
    </div>
    <div class="inlineMsg" id="homeProbeResult"></div>
   </div>
   <div class="card"><h2>Mode Pemulihan</h2><div id="presetsBox">—</div></div>
   <div class="card"><h2>Statistik</h2><div id="statsBox">—</div></div>
   <div class="card">
    <h2>Konfigurasi Pemulihan</h2>
    <div id="recoveryForm" class="formGrid"></div>
    <div class="btnRow"><button class="btn primary" id="btnRecoverySave">Simpan Pemulihan</button><button class="btn" id="btnRecoveryReload">Muat Ulang</button></div>
    <div class="inlineMsg" id="recoveryMsg"></div>
   </div>
   <div class="card"><h2>Aktivitas Terakhir</h2><pre class="logPreview" id="homeLog">—</pre></div>
  </section>

  <section class="panel" id="tab-jaringan" hidden>
   <div class="card"><h2>Ringkasan Jaringan</h2><div id="netInfo" class="grid kpis">—</div></div>
   <div class="card">
    <h2>Mode Jaringan (RAT)</h2>
    <div class="row"><label class="field" style="flex:1;min-width:220px">Mode jaringan<select id="ratMode"></select></label><button class="btn primary" id="btnRatApply">Terapkan Mode</button></div>
    <div class="muted" style="margin-top:6px">Mengubah mode jaringan membutuhkan root dan akan menyambung ulang koneksi.</div>
    <div class="inlineMsg" id="ratMsg"></div>
   </div>
   <div class="card">
    <h2>Kunci Jaringan, SIM &amp; Kuota</h2>
    <div id="netForm" class="formGrid"></div>
    <div class="btnRow"><button class="btn primary" id="btnNetSave">Simpan Pengaturan</button><button class="btn" id="btnGuardApply">Terapkan Guard Sekarang</button></div>
    <div class="inlineMsg" id="netMsg"></div>
   </div>
   <div class="card"><h2>Riwayat Alamat IP</h2><div id="netIpHistory" class="list">—</div></div>
  </section>

  <section class="panel" id="tab-apn" hidden>
   <div class="card">
    <h2>APN Manager</h2>
    <div id="apnSummary" class="grid kpis">—</div>
    <div class="warnBox" id="apnWarn" hidden></div>
    <div class="btnRow">
     <button class="btn primary" id="btnApnAdd">Tambah APN</button>
     <button class="btn" id="btnApnRefresh">Muat Ulang</button>
     <button class="btn" id="btnApnBackup">Buat Cadangan</button>
     <button class="btn" id="btnApnRestore">Pulihkan Cadangan</button>
     <button class="btn" id="btnApnExport">Ekspor Cadangan</button>
     <button class="btn" id="btnApnImport">Impor Cadangan</button>
     <input type="file" id="apnFile" accept="application/json,text/*" hidden>
    </div>
    <div class="inlineMsg" id="apnMsg"></div>
   </div>
   <div class="card"><h2>Daftar APN</h2><div id="apnList" class="list">—</div></div>
   <div class="card"><h2>Preset Operator</h2><div class="muted">Pilih preset untuk mengisi form APN (belum tersimpan sampai Anda menekan Simpan).</div><div id="apnPresetsBox" class="btnRow"></div></div>
   <div class="card">
    <h2>Pemulihan APN Otomatis</h2>
    <div id="apnGuardForm" class="formGrid"></div>
    <div class="btnRow"><button class="btn primary" id="btnApnGuardSave">Simpan Guard</button></div>
    <div class="inlineMsg" id="apnGuardMsg"></div>
   </div>
  </section>

  <section class="panel" id="tab-band" hidden>
   <div class="card">
    <h2>Status Kunci Band</h2>
    <div id="bandInfo" class="grid kpis">—</div>
    <div class="warnBox">Kunci band LTE eksperimental: sinyal bisa hilang sementara. Pemulihan aman melepas kunci otomatis bila internet mati.</div>
   </div>
   <div class="card">
    <h2>Pilih Band LTE</h2>
    <div id="bandChips" class="chips"></div>
    <div class="row" style="margin-top:10px"><label class="field" style="flex:1;min-width:200px">Band kustom (pisahkan koma, 1–71)<input type="text" id="bandCsv" placeholder="1,3,8,40"></label></div>
    <div class="btnRow"><button class="btn primary" id="btnBandApply">Terapkan Kunci</button><button class="btn danger" id="btnBandReset">Reset ke Auto</button><button class="btn" id="btnBandEngineer">Buka Menu MTK</button></div>
    <div class="inlineMsg" id="bandMsg"></div>
   </div>
   <div class="card"><h2>Preset Cepat</h2><div id="bandPresetsBox" class="btnRow"></div></div>
   <div class="card">
    <h2>Pengaturan Kunci Band</h2>
    <div id="bandForm" class="formGrid"></div>
    <div class="btnRow"><button class="btn primary" id="btnBandSave">Simpan Pengaturan</button></div>
    <div class="inlineMsg" id="bandMsg2"></div>
   </div>
  </section>

  <section class="panel" id="tab-tethering" hidden>
   <div class="card">
    <h2>Sharing USB (Tethering)</h2>
    <div id="tethInfo" class="grid kpis">—</div>
    <div class="btnRow"><button class="btn primary" id="btnTethEnsure">Pastikan Aktif</button><button class="btn" id="btnTethRestart">Mulai Ulang</button><button class="btn" id="btnTethRefresh">Muat Ulang</button></div>
    <div class="inlineMsg" id="tethMsg"></div>
   </div>
   <div class="card"><h2>Pengaturan Tethering</h2><div id="tethForm" class="formGrid"></div><div class="btnRow"><button class="btn primary" id="btnTethSave">Simpan Pengaturan</button></div><div class="inlineMsg" id="tethMsg2"></div></div>
   <div class="card">
    <h2>Internet via STB (khusus app)</h2>
    <div id="stbInfo" class="grid kpis">—</div>
    <div class="warnBox">Hanya app ini yang lewat STB. Butuh root, Sharing USB aktif, dan STB yang sudah menjalankan inject. Tailscale di STB wajib OFF (route 192.168.42.0/24). Fitur ini tidak mengubah pengaturan STB.</div>
    <label class="switchRow" style="margin-top:10px"><span class="swText"><b>Aktifkan Routing STB</b><span class="muted">Hanya app ini; app lain tetap seluler</span></span><input type="checkbox" id="chkStbEnabled"></label>
    <div class="btnRow"><button class="btn" id="btnStbReapply">Terapkan Ulang</button><button class="btn danger" id="btnStbCleanup">Bersihkan Rule</button></div>
    <div class="inlineMsg" id="stbMsg"></div>
   </div>
  </section>

  <section class="panel" id="tab-adb" hidden>
   <div class="card">
    <h2>Status ADB</h2>
    <div id="adbInfo" class="grid kpis">—</div>
    <div class="btnRow"><button class="btn primary" id="btnAdbRepair">Perbaiki ADB</button><button class="btn" id="btnAdbTcpEnable">Aktifkan ADB TCP</button><button class="btn danger" id="btnAdbTcpDisable">Matikan ADB TCP</button></div>
    <div class="inlineMsg" id="adbMsg"></div>
   </div>
   <div class="card"><h2>Penjagaan &amp; Port</h2><div id="adbForm" class="formGrid"></div><div class="btnRow"><button class="btn primary" id="btnAdbSave">Simpan Pengaturan</button></div><div class="inlineMsg" id="adbMsg2"></div></div>
   <div class="card">
    <h2>Kunci Akses ADB</h2>
    <div class="muted">Tempel kunci publik laptop (satu baris) agar ADB TCP tidak meminta dialog izin.</div>
    <label class="field" style="margin-top:8px">Kunci publik ADB<textarea id="adbKeyInput" placeholder="ssh-ed25519 AAAA... nama-laptop"></textarea></label>
    <div class="btnRow"><button class="btn primary" id="btnAdbKeyInstall">Pasang Kunci Publik</button></div>
    <div class="inlineMsg" id="adbKeyMsg"></div>
   </div>
   <div class="card">
    <h2>Kontrol Layar dari Laptop</h2>
    <div class="muted" id="adbRemoteNote">—</div>
    <pre id="adbCmds">—</pre>
    <div class="btnRow"><button class="btn" id="btnAdbCopy">Salin Perintah</button></div>
    <div class="muted" style="margin-top:8px">Tailscale STB wajib OFF saat memakai ADB TCP lewat USB. Mengaktifkan ADB TCP memutus ADB USB sementara; set port 0 untuk mematikan listener. Jika unauthorized, terima dialog di HP atau pasang kunci publik.</div>
   </div>
  </section>

  <section class="panel" id="tab-baterai" hidden>
   <div class="card"><h2>Status Baterai &amp; Suhu</h2><div id="powerInfo" class="grid kpis">—</div></div>
   <div class="card"><h2>Auto Cut Charger &amp; Perlindungan</h2><div id="powerForm" class="formGrid"></div><div class="btnRow"><button class="btn primary" id="btnPowerSave">Simpan Pengaturan</button></div><div class="inlineMsg" id="powerMsg"></div></div>
  </section>

  <section class="panel" id="tab-notifikasi" hidden>
   <div class="card"><h2>Status Notifikasi</h2><div id="notifInfo" class="grid kpis">—</div></div>
   <div class="card">
    <h2>Telegram</h2>
    <div class="muted">Token dan Chat ID disimpan rahasia dan tidak pernah dikembalikan API. Kosongkan field jika tidak ingin mengubah.</div>
    <div class="formGrid" style="margin-top:8px">
     <label class="field">Token Bot Telegram<input id="tgToken" type="password" autocomplete="off" placeholder="123456:ABC..."></label>
     <label class="field">Chat ID<input id="tgChat" type="password" autocomplete="off" placeholder="123456789"></label>
    </div>
    <div class="btnRow"><button class="btn primary" id="btnTgSave">Simpan Kredensial</button><button class="btn danger" id="btnTgClearToken">Hapus Token</button><button class="btn danger" id="btnTgClearChat">Hapus Chat ID</button><button class="btn" id="btnNotifTest">Kirim Tes Notifikasi</button></div>
    <div class="inlineMsg" id="tgMsg"></div>
   </div>
   <div class="card"><h2>Sakelar Peringatan</h2><div id="notifForm" class="formGrid"></div><div class="btnRow"><button class="btn primary" id="btnNotifSave">Simpan Pengaturan</button></div><div class="inlineMsg" id="notifMsg"></div></div>
  </section>

  <section class="panel" id="tab-keamanan" hidden>
   <div class="card">
    <h2>Blokir Panggilan &amp; Status AI</h2>
    <div id="securityInfo" class="grid kpis">—</div>
    <label class="switchRow" style="margin-top:8px"><span class="swText"><b>Blokir Panggilan Masuk</b><span class="muted">Cegah panggilan masuk menurunkan jaringan 4G ke 3G</span></span><input type="checkbox" id="chkRejectCalls"></label>
    <div class="btnRow"><button class="btn primary" id="btnRejectSave">Simpan Blokir Panggilan</button></div>
    <div class="inlineMsg" id="secMsg"></div>
   </div>
   <div class="card">
    <h2>Konflik Lama</h2>
    <div class="muted">Cari script/modul/aplikasi/pengaturan lama yang bentrok. Pembersihan memindahkan file ke folder cadangan dan menonaktifkan item terpilih.</div>
    <div class="btnRow"><button class="btn primary" id="btnSecScan">Cari Konflik</button><button class="btn danger" id="btnSecTakeoverAll">Nonaktifkan Semua</button><button class="btn danger" id="btnSecTakeoverSelected">Nonaktifkan Terpilih</button></div>
    <div id="securityResult" class="list" style="margin-top:8px"></div>
   </div>
   <div class="card">
    <h2>Analisa dengan AI (BYOK)</h2>
    <div class="warnBox">Data perangkat (settings, isi script, modul, daftar package) dikirim ke layanan AI milik Anda. Gunakan endpoint HTTPS yang tepercaya; isi script bisa memuat informasi sensitif.</div>
    <div id="aiForm" class="formGrid" style="margin-top:8px"></div>
    <div class="btnRow"><button class="btn primary" id="btnAiSave">Simpan Kredensial AI</button><button class="btn" id="btnSecAiScan">Mulai Analisa AI</button></div>
    <div class="inlineMsg" id="aiMsg"></div>
   </div>
  </section>

  <section class="panel" id="tab-pembaruan" hidden>
   <div class="card">
    <h2>Pembaruan Aplikasi</h2>
    <div id="updateInfo" class="grid kpis">—</div>
    <div class="formGrid" style="margin-top:8px"><label class="field full">Alamat pembaruan (update.json)<input type="url" id="updUrl" placeholder="https://.../update.json"></label></div>
    <div class="btnRow"><button class="btn primary" id="btnUpdateCheck">Cek Pembaruan</button><button class="btn" id="btnUpdateDownload">Unduh &amp; Pasang</button><button class="btn" id="btnUpdateInstall">Pasang Sekarang</button><button class="btn" id="btnUpdateUrlSave">Simpan Alamat</button><a class="btn" id="lnkRelease" target="_blank" rel="noopener" hidden>Buka Tautan Rilis</a></div>
    <div class="inlineMsg" id="updateMsg"></div>
    <pre id="updateNotes" hidden></pre>
    <div class="muted" style="margin-top:8px">Unduhan memakai DownloadManager; pemasangan membuka penginstel sistem di HP setelah verifikasi paket, versi, dan sertifikat. Izin pasang aplikasi harus aktif di HP.</div>
   </div>
  </section>

  <section class="panel" id="tab-sistem" hidden>
   <div class="card"><h2>Informasi Sistem</h2><div id="sysInfo" class="grid kpis">—</div><details style="margin-top:10px"><summary>Daftar endpoint API</summary><pre id="endpointsList">—</pre></details></div>
   <div class="card">
    <h2>Kesiapan Perangkat</h2>
    <div id="readinessBox">—</div>
    <div class="btnRow"><button class="btn primary" id="btnDoctorRun">Jalankan Pemeriksaan</button><button class="btn" id="btnDoctorRefresh">Muat Ulang</button><button class="btn" id="btnDoctorGrant">Aktifkan via Root</button><button class="btn" id="btnDoctorLauncher">Pasang Launcher</button></div>
    <div class="inlineMsg" id="doctorMsg"></div>
    <div class="muted" style="margin-top:6px">Optimasi baterai, izin aplikasi, dan izin pasang aplikasi tetap perlu dikonfirmasi di layar HP (dialog/setting Android).</div>
   </div>
   <div class="card"><h2>Hasil Pemeriksaan</h2><div id="doctorResult" class="list">—</div></div>
  </section>

  <section class="panel" id="tab-log" hidden>
   <div class="card">
    <h2>Aktivitas</h2>
    <div class="row">
     <label class="field">Tampilan<select id="logMode"><option value="friendly">Humanis</option><option value="raw">Mentah (teknis)</option></select></label>
     <label class="field">Jumlah baris<select id="logLines"><option value="50">50</option><option value="100" selected>100</option><option value="200">200</option><option value="500">500</option></select></label>
     <label class="check"><input type="checkbox" id="logAuto" checked> Perbarui otomatis</label>
     <button class="btn" id="btnLogRefresh">Muat Ulang</button>
     <button class="btn" id="btnLogExport">Ekspor Log</button>
    </div>
    <div class="inlineMsg" id="logInfo"></div>
    <div id="logList" class="list" style="margin-top:8px">—</div>
   </div>
  </section>

  <section class="panel" id="tab-pengaturan" hidden>
   <div class="card"><h2>Layanan &amp; Aplikasi</h2><div id="generalForm" class="formGrid"></div><div class="btnRow"><button class="btn primary" id="btnGeneralSave">Simpan Pengaturan</button></div><div class="inlineMsg" id="generalMsg"></div></div>
   <div class="card">
    <h2>Ubah Password API</h2>
    <div class="muted">Semua request dashboard memakai header X-Password. Password lama wajib benar; reset ke default hanya dari APK Android (tidak ada endpoint reset).</div>
    <div class="formGrid" style="margin-top:8px">
     <label class="field">Password lama<input id="pwdOld" type="password" autocomplete="current-password" placeholder="Password lama"></label>
     <label class="field">Password baru<input id="pwdNew" type="password" autocomplete="new-password" placeholder="Password baru (min 6 karakter)"></label>
     <label class="field">Konfirmasi password baru<input id="pwdConfirm" type="password" autocomplete="new-password" placeholder="Konfirmasi password baru"></label>
    </div>
    <div class="btnRow"><button class="btn primary" type="button" onclick="changePwd()">Ubah Password</button></div>
    <div class="inlineMsg" id="pwdMsg"></div>
   </div>
   <div class="card">
    <h2>Backup &amp; Konfigurasi</h2>
    <div class="muted">Ekspor berisi konfigurasi tanpa secret (hash password, token Telegram, chat ID, API key AI dihapus). Impor dibatasi 256 KB dan tidak mengubah hash password. Reset mempertahankan password API saat ini.</div>
    <div class="btnRow"><button class="btn" id="btnCfgExport">Ekspor Konfigurasi</button><button class="btn" id="btnCfgImport">Impor Konfigurasi</button><button class="btn danger" id="btnCfgReset">Reset ke Bawaan</button><button class="btn" id="btnCfgReload">Muat ke Editor</button><button class="btn primary" id="btnJsonSave">Simpan JSON</button><button class="btn" id="btnJsonDefault">Muat Nilai Bawaan</button><input type="file" id="cfgFile" accept="application/json,text/*" hidden></div>
    <label class="field" style="margin-top:10px">Editor JSON (tanpa secret)<textarea id="cfgJson" style="min-height:220px" spellcheck="false"></textarea></label>
    <div class="inlineMsg" id="cfgMsg"></div>
   </div>
  </section>
 </main>
</div>
<dialog id="confirmDlg" class="dlg" aria-labelledby="cfTitle" aria-describedby="cfMsg">
 <div class="dlgBody">
  <h2 id="cfTitle">Konfirmasi</h2>
  <p id="cfMsg" class="muted" style="white-space:pre-line"></p>
  <div class="dlgFoot"><button class="btn" id="cfCancel" type="button">Batal</button><button class="btn primary" id="cfOk" type="button">Lanjut</button></div>
 </div>
</dialog>
<dialog id="apnDlg" class="dlg" aria-labelledby="apnDlgTitle">
 <div class="dlgBody">
  <div class="dlgHead"><h2 id="apnDlgTitle">Tambah APN</h2><button class="btn small" id="apnDlgClose" type="button">Tutup</button></div>
  <div id="apnDlgForm" class="formGrid"></div>
  <div class="inlineMsg" id="apnDlgMsg"></div>
  <div class="dlgFoot"><button class="btn" id="apnCancel" type="button">Batal</button><button class="btn primary" id="apnSave" type="button">Simpan</button></div>
 </div>
</dialog>
<div id="toasts" class="toasts" role="status" aria-live="polite"></div>
<div id="busy" class="busy" role="status" aria-live="polite" hidden>Memproses…</div>
"""

    private const val JS_CORE = """<script>
var T = localStorage.getItem('modemagent_password') || '';
try { localStorage.removeItem('modemagent_token'); } catch (e) {}
var state = {
  tab: 'beranda', tick: 0, pollTimer: null, busyCount: 0, lastFocus: null,
  status: null, config: null, version: null, recovery: null, apn: null, apnPresets: null,
  band: null, tethering: null, adb: null, power: null, notifications: null, security: null,
  update: null, doctor: null, system: null,
  recoveryFilled: false, netFilled: false, apnGuardFilled: false, bandFilled: false,
  tethFilled: false, adbFilled: false, powerFilled: false, notifFilled: false,
  aiFilled: false, updFilled: false, generalFilled: false,
  bandSelected: [], apnEditId: -1, logMode: 'friendly', logLines: 100
};

function el(id) { return document.getElementById(id); }
function esc(s) {
  if (s === null || s === undefined) return '';
  return String(s).replace(/[&<>"']/g, function (c) {
    return {'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'}[c];
  });
}
function fmtAgo(ms) {
  if (!ms || ms <= 0) return '—';
  var d = Date.now() - ms;
  if (d < 0) return '—';
  if (d < 60000) return Math.floor(d / 1000) + ' dtk lalu';
  if (d < 3600000) return Math.floor(d / 60000) + ' mnt lalu';
  if (d < 86400000) return Math.floor(d / 3600000) + ' jam lalu';
  return new Date(ms).toLocaleString('id-ID', {day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit'});
}
function fmtTime(ms) {
  if (!ms) return '—';
  return new Date(ms).toLocaleString('id-ID', {day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit'});
}
function fmtDur(ms) {
  if (ms === null || ms === undefined || ms < 0) return '—';
  var s = Math.floor(ms / 1000);
  if (s < 60) return s + ' dtk';
  if (s < 3600) return Math.floor(s / 60) + ' mnt ' + (s % 60) + ' dtk';
  return Math.floor(s / 3600) + ' jam ' + Math.floor((s % 3600) / 60) + ' mnt';
}
function fmtBytes(b) {
  if (b === null || b === undefined || b < 0) return '—';
  if (b < 1024) return b + ' B';
  if (b < 1048576) return (b / 1024).toFixed(1).replace('.', ',') + ' KB';
  if (b < 1073741824) return (b / 1048576).toFixed(1).replace('.', ',') + ' MB';
  return (b / 1073741824).toFixed(2).replace('.', ',') + ' GB';
}
function fmtNum(v) {
  if (v === null || v === undefined) return '—';
  var n = Number(v);
  if (!isFinite(n)) return '—';
  return String(n).replace(/\B(?=(\d{3})+(?!\d))/g, '.');
}
function setMsg(id, text, kind) {
  var n = el(id);
  if (!n) return;
  n.textContent = text || '';
  n.className = 'inlineMsg' + (kind ? ' ' + kind : '');
  n.setAttribute('role', kind === 'err' ? 'alert' : 'status');
  n.setAttribute('aria-live', kind === 'err' ? 'assertive' : 'polite');
}
function showBusy(text) {
  state.busyCount++;
  var b = el('busy');
  b.textContent = text || 'Memproses…';
  b.hidden = false;
  var m = el('main'); if (m) m.setAttribute('aria-busy', 'true');
}
function hideBusy() {
  if (state.busyCount > 0) state.busyCount--;
  if (state.busyCount <= 0) {
    state.busyCount = 0;
    el('busy').hidden = true;
    var m = el('main'); if (m) m.removeAttribute('aria-busy');
  }
}
function toast(msg, kind) {
  var wrap = el('toasts');
  var t = document.createElement('div');
  t.className = 'toast' + (kind === 'ok' ? ' ok' : (kind === 'err' ? ' err' : ''));
  t.textContent = String(msg);
  wrap.appendChild(t);
  setTimeout(function () { if (t.parentNode) t.parentNode.removeChild(t); }, kind === 'err' ? 7000 : 4000);
}
function api(path, opt) {
  var o = opt || {};
  var headers = {'X-Password': T};
  if (o.headers) { for (var k in o.headers) headers[k] = o.headers[k]; }
  var init = { method: o.method || 'GET', headers: headers };
  if (o.body !== undefined && o.body !== null) {
    if (typeof o.body === 'string') init.body = o.body;
    else { headers['Content-Type'] = 'application/json'; init.body = JSON.stringify(o.body); }
  }
  return fetch(path, init).then(function (r) {
    return r.text().then(function (txt) {
      var data = null;
      try { data = txt ? JSON.parse(txt) : null; } catch (e) { data = null; }
      if (r.status === 401) { showLogin(); throw new Error('Password salah / unauthorized'); }
      if (!r.ok || (data && data.ok === false)) {
        var msg = (data && data.error) ? data.error : ('HTTP ' + r.status + (txt ? ': ' + txt.slice(0, 160) : ''));
        var err = new Error(msg); err.status = r.status; err.data = data; throw err;
      }
      return data;
    });
  });
}
function apiText(path) {
  return fetch(path, { method: 'GET', headers: {'X-Password': T} }).then(function (r) {
    if (r.status === 401) { showLogin(); throw new Error('Password salah / unauthorized'); }
    return r.text().then(function (txt) {
      if (!r.ok) throw new Error(txt || ('HTTP ' + r.status));
      return txt;
    });
  });
}
function post(path, body) { return api(path, { method: 'POST', body: body === undefined ? {} : body }); }
function downloadText(name, text, type) {
  var blob = new Blob([text], {type: type || 'application/json'});
  var url = URL.createObjectURL(blob);
  var a = document.createElement('a');
  a.href = url; a.download = name; document.body.appendChild(a); a.click();
  setTimeout(function () { document.body.removeChild(a); URL.revokeObjectURL(url); }, 500);
}
function run(btnId, busyText, fn, msgId, doneMsg) {
  var b = btnId ? el(btnId) : null;
  if (b) {
    if (b.getAttribute('aria-disabled') === 'true') return Promise.resolve();
    b.setAttribute('aria-disabled', 'true');
  }
  showBusy(busyText);
  if (msgId) setMsg(msgId, '', '');
  return Promise.resolve().then(fn).then(function (res) {
    var m = typeof doneMsg === 'function' ? doneMsg(res) : doneMsg;
    if (m) toast(m, 'ok');
    if (msgId && m) setMsg(msgId, m, 'ok');
    return res;
  }).catch(function (err) {
    var msg = (err && err.message) ? err.message : String(err);
    toast(msg, 'err');
    if (msgId) setMsg(msgId, msg, 'err');
  }).then(function (res) {
    if (b) b.removeAttribute('aria-disabled');
    hideBusy();
    return res;
  });
}
function setHtml(id, html, force) {
  var c = el(id);
  if (!c) return;
  var hadFocus = c.contains(document.activeElement);
  if (!force) {
    if (c.innerHTML === html) return;
    if (hadFocus) return;
  }
  c.innerHTML = html;
  if (force && hadFocus) {
    try {
      c.setAttribute('tabindex', '-1');
      c.focus();
    } catch (e) {}
  }
}
function confirmAction(title, message, okLabel, danger, fn, onCancel) {
  var dlg = el('confirmDlg');
  el('cfTitle').textContent = title;
  el('cfMsg').textContent = message;
  var ok = el('cfOk');
  var cancel = el('cfCancel');
  ok.textContent = okLabel || 'Lanjut';
  ok.className = 'btn ' + (danger ? 'danger' : 'primary');
  state.lastFocus = document.activeElement;
  if (typeof dlg.showModal !== 'function') {
    if (window.confirm(title + '\n\n' + message)) fn(); else if (onCancel) onCancel();
    return;
  }
  var confirmed = false;
  function cleanup() {
    ok.removeEventListener('click', onOk);
    cancel.removeEventListener('click', onCancelClick);
    dlg.removeEventListener('close', onClose);
  }
  function onOk() { confirmed = true; cleanup(); dlg.close(); fn(); }
  function onCancelClick() { if (dlg.open) dlg.close(); }
  function onClose() {
    cleanup();
    if (!confirmed && onCancel) onCancel();
    if (state.lastFocus && document.body.contains(state.lastFocus) && state.lastFocus.focus) {
      try { state.lastFocus.focus(); } catch (e) {}
    }
  }
  ok.addEventListener('click', onOk);
  cancel.addEventListener('click', onCancelClick);
  dlg.addEventListener('close', onClose);
  dlg.showModal();
  if (danger) cancel.focus(); else ok.focus();
}

// --------------------------------------------------------------- auth/session

function showLogin() {
  stopPolling();
  el('login').hidden = false;
  el('topbar').hidden = true;
  el('shell').hidden = true;
  try { el('pwd').focus(); } catch (e) {}
}
function startApp() {
  el('login').hidden = true;
  el('topbar').hidden = false;
  el('shell').hidden = false;
  loadStatus();
  loadVersion();
  switchTab((location.hash || '#beranda').substring(1));
  startPolling();
  try { el('main').focus(); } catch (e) {}
}
function login(ev) {
  if (ev && ev.preventDefault) ev.preventDefault();
  var p = el('pwd').value;
  if (!p) { setMsg('loginMsg', 'Password wajib diisi', 'err'); return; }
  T = p;
  setMsg('loginMsg', 'Memeriksa…', '');
  api('/version').then(function (v) {
    try { localStorage.setItem('modemagent_password', T); } catch (e) {}
    state.version = v;
    setMsg('loginMsg', '', '');
    startApp();
  }).catch(function (e) {
    if (e && e.status === 401) {
      T = '';
      try { localStorage.removeItem('modemagent_password'); } catch (x) {}
      setMsg('loginMsg', 'Password salah / unauthorized', 'err');
    } else {
      setMsg('loginMsg', 'Gagal memeriksa: ' + (e && e.message ? e.message : String(e)), 'err');
    }
  });
}
function logout() {
  T = '';
  try { localStorage.removeItem('modemagent_password'); } catch (e) {}
  location.hash = '';
  location.reload();
}
function changePwd() {
  var o = el('pwdOld').value, n = el('pwdNew').value, c = el('pwdConfirm').value;
  setMsg('pwdMsg', '', '');
  if (n.length < 6) { setMsg('pwdMsg', 'Password baru minimal 6 karakter', 'err'); return; }
  if (n !== c) { setMsg('pwdMsg', 'Konfirmasi password tidak sama', 'err'); return; }
  showBusy('Mengubah password…');
  fetch('/password', {
    method: 'POST',
    headers: {'X-Password': o, 'Content-Type': 'application/json'},
    body: JSON.stringify({oldPassword: o, newPassword: n})
  }).then(function (r) {
    return r.json().then(function (j) { return {status: r.status, j: j}; });
  }).then(function (x) {
    if (x.j && x.j.ok) {
      T = n;
      try { localStorage.setItem('modemagent_password', T); } catch (e) {}
      el('pwdOld').value = ''; el('pwdNew').value = ''; el('pwdConfirm').value = '';
      setMsg('pwdMsg', 'Password berhasil diubah', 'ok');
      toast('Password berhasil diubah', 'ok');
    } else {
      setMsg('pwdMsg', (x.j && x.j.error) || ('Gagal (' + x.status + ')'), 'err');
    }
  }).catch(function (e) {
    setMsg('pwdMsg', 'Gagal: ' + (e.message || e), 'err');
  }).then(function () { hideBusy(); });
}

// ----------------------------------------------------------------- form utils

var HOURS_0_23 = [];
var HOURS_1_24 = [];
(function () {
  for (var h = 0; h < 24; h++) {
    var hh = (h < 10 ? '0' : '') + h;
    HOURS_0_23.push([String(h), hh + ':00']);
    HOURS_1_24.push([String(h + 1), ((h + 1) < 10 ? '0' : '') + (h + 1) + ':00']);
  }
})();
var REBOOT_HOUR_OPTIONS = [['-1', 'Nonaktif']].concat(HOURS_0_23);
var RAT_OPTIONS = [[9, 'Otomatis (4G/3G/2G)'], [11, '4G saja (LTE)'], [12, '4G/3G'], [2, '3G saja'], [1, '2G saja'], [3, 'GSM/WCDMA']];

function fieldHtml(f, v, prefix) {
  var id = prefix + f.k;
  var label = esc(f.label || f.k);
  var hint = f.hint ? '<span class="muted">' + esc(f.hint) + '</span>' : '';
  if (f.type === 'switch') {
    return '<label class="switchRow full"><span class="swText"><b>' + label + '</b>' + hint + '</span>' +
      '<input type="checkbox" id="' + id + '" data-key="' + f.k + '"' + (v ? ' checked' : '') + '></label>';
  }
  var valStr = (v === null || v === undefined) ? '' : String(v);
  var inp = '';
  if (f.type === 'select') {
    var opts = f.options.map(function (o) {
      var ov = String(o[0]);
      return '<option value="' + esc(ov) + '"' + (ov === valStr ? ' selected' : '') + '>' + esc(o[1]) + '</option>';
    }).join('');
    inp = '<select id="' + id + '" data-key="' + f.k + '">' + opts + '</select>';
  } else if (f.type === 'textarea') {
    inp = '<textarea id="' + id + '" data-key="' + f.k + '">' + esc(valStr) + '</textarea>';
  } else if (f.type === 'hosts') {
    var hv = Array.isArray(v) ? v.join(', ') : valStr;
    inp = '<input id="' + id + '" type="text" data-key="' + f.k + '" value="' + esc(hv) + '" placeholder="104.18.1.198, 1.1.1.1">';
  } else if (f.type === 'password') {
    inp = '<input id="' + id + '" type="password" autocomplete="off" data-key="' + f.k + '" value="" placeholder="' + esc(f.placeholder || '') + '">';
  } else if (f.type === 'number' || f.type === 'seconds' || f.type === 'minutes' || f.type === 'kb') {
    inp = '<input id="' + id + '" type="number" inputmode="numeric" data-key="' + f.k + '" value="' + esc(valStr) + '">';
  } else {
    inp = '<input id="' + id + '" type="text" data-key="' + f.k + '" value="' + esc(valStr) + '" placeholder="' + esc(f.placeholder || '') + '">';
  }
  return '<label class="field' + (f.full ? ' full' : '') + '"><span class="lbl">' + label + '</span>' + inp + hint + '</label>';
}
function fillForm(containerId, schema, values, prefix) {
  var c = el(containerId);
  if (!c) return;
  var html = '';
  for (var i = 0; i < schema.length; i++) {
    var f = schema[i];
    var raw = values ? values[f.k] : undefined;
    var v = raw;
    if (raw !== undefined && raw !== null) {
      if (f.type === 'seconds') v = Number(raw) / 1000;
      else if (f.type === 'minutes') v = Number(raw) / 60000;
      else if (f.type === 'kb') v = Number(raw) / 1024;
    } else if (f.def !== undefined) {
      v = f.def;
    } else if (f.type === 'switch') {
      v = false;
    }
    html += fieldHtml(f, v, prefix);
  }
  c.innerHTML = html;
}
function collectForm(containerId, schema) {
  var c = el(containerId);
  var out = {};
  if (!c) return out;
  for (var i = 0; i < schema.length; i++) {
    var f = schema[i];
    var inp = c.querySelector('[data-key="' + f.k + '"]');
    if (!inp) continue;
    if (f.type === 'switch') { out[f.k] = inp.checked; continue; }
    var v = inp.value;
    if (f.type === 'number' || f.type === 'seconds' || f.type === 'minutes' || f.type === 'kb') {
      var n = Number(v);
      if (v === '' || !isFinite(n)) throw new Error((f.label || f.k) + ' harus angka');
      if (f.min !== undefined && n < f.min) throw new Error((f.label || f.k) + ' minimal ' + f.min);
      if (f.max !== undefined && n > f.max) throw new Error((f.label || f.k) + ' maksimal ' + f.max);
      if (f.type === 'seconds') n = Math.round(n * 1000);
      else if (f.type === 'minutes') n = Math.round(n * 60000);
      else if (f.type === 'kb') n = Math.round(n * 1024);
      else if (f.int) n = Math.round(n);
      out[f.k] = n;
    } else if (f.type === 'hosts') {
      out[f.k] = String(v).split(/[,\s;]+/).map(function (x) { return x.trim(); }).filter(function (x) { return x.length > 0; });
    } else if (f.type === 'select') {
      out[f.k] = f.numeric ? Number(v) : v;
    } else {
      out[f.k] = String(v).trim();
    }
  }
  return out;
}
function ensureConfig(force) {
  if (state.config && !force) return Promise.resolve(state.config);
  return api('/config').then(function (c) { state.config = c; return c; });
}

var RECOVERY_SCHEMA = [
  {k: 'hosts', label: 'Server Pemeriksaan', type: 'hosts', full: true, hint: 'Pisahkan beberapa alamat dengan koma (ICMP/TCP 443).'},
  {k: 'probeIntervalMs', label: 'Jeda Cek Koneksi (detik)', type: 'seconds', min: 1, max: 3600},
  {k: 'probeTimeoutMs', label: 'Batas Waktu Cek (ms)', type: 'number', min: 500, max: 30000, int: true, hint: '500–30000 ms (1000 = 1 detik)'},
  {k: 'failuresBeforeRefresh', label: 'Gagal Sebelum Pemulihan', type: 'number', min: 1, max: 20, int: true},
  {k: 'airplaneMode', label: 'Versi Auto Mode Pesawat', type: 'select', options: [['v1', 'V1 — standar (Android 7)'], ['v2', 'V2 — alternatif (Android 8+)']]},
  {k: 'airplaneHoldMs', label: 'Durasi Mode Pesawat (ms)', type: 'number', min: 500, max: 60000, int: true, hint: '500–60000 ms'},
  {k: 'dataWaitMs', label: 'Waktu Tunggu Data (detik)', type: 'seconds', min: 1, max: 120},
  {k: 'tetherWaitMs', label: 'Waktu Tunggu Tethering (detik)', type: 'seconds', min: 1, max: 60},
  {k: 'refreshAttempts', label: 'Percobaan Pemulihan', type: 'number', min: 1, max: 10, int: true},
  {k: 'postRefreshBackoffMs', label: 'Jeda Antar Percobaan (detik)', type: 'seconds', min: 1, max: 300},
  {k: 'escalateReboot', label: 'Mulai Ulang Jika Gagal Total', type: 'switch', hint: 'Reboot otomatis saat semua percobaan pemulihan gagal'},
  {k: 'autoReboot', label: 'Mulai Ulang Otomatis Harian', type: 'switch', hint: 'Reboot sesuai jadwal di bawah'},
  {k: 'rebootHour', label: 'Jadwal Mulai Ulang', type: 'select', numeric: true, options: REBOOT_HOUR_OPTIONS},
  {k: 'rebootCooldownMs', label: 'Jeda Antar Mulai Ulang (menit)', type: 'minutes', min: 1, max: 1440},
  {k: 'quietHoursEnabled', label: 'Jam Tenang', type: 'switch', hint: 'Tidak memulihkan/reboot otomatis; pengecekan tetap berjalan'},
  {k: 'quietStartHour', label: 'Jam Tenang Mulai', type: 'select', numeric: true, options: HOURS_0_23},
  {k: 'quietEndHour', label: 'Jam Tenang Selesai', type: 'select', numeric: true, options: HOURS_1_24}
];
var NET_SCHEMA = [
  {k: 'lteGuardEnabled', label: 'Kunci Mode Jaringan', type: 'switch', hint: 'Jaga mode jaringan sesuai mode RAT yang tersimpan'},
  {k: 'dataSimIndex', label: 'SIM untuk Data', type: 'select', numeric: true, options: [[-1, 'Otomatis'], [0, 'SIM 1'], [1, 'SIM 2']]},
  {k: 'dataQuotaMb', label: 'Kuota Bulanan (MB)', type: 'number', min: 0, max: 1000000, int: true, hint: '0 = tanpa batas'},
  {k: 'dataAlertPct', label: 'Ambang Peringatan Kuota (%)', type: 'number', min: 10, max: 95, int: true},
  {k: 'dataAlertEnabled', label: 'Peringatan Kuota Aktif', type: 'switch'}
];
var APN_GUARD_SCHEMA = [
  {k: 'enabled', label: 'Aktifkan Pemulihan APN Otomatis', type: 'switch', full: true},
  {k: 'name', label: 'Nama APN Target', type: 'text'},
  {k: 'apn', label: 'APN Target', type: 'text'},
  {k: 'type', label: 'Tipe APN', type: 'text', hint: 'mis. default,supl'},
  {k: 'numeric', label: 'Numeric Operator', type: 'text', hint: '5–6 digit, mis. 51010'}
];
var BAND_SCHEMA = [
  {k: 'bandLockReapply', label: 'Pulihkan Kunci Otomatis', type: 'switch', hint: 'Terapkan ulang kunci bila modem pindah ke band di luar pilihan'},
  {k: 'bandLockBackend', label: 'Metode Kunci Band', type: 'select', options: [['auto', 'Otomatis (deteksi perangkat)'], ['engineer', 'Menu MTK / EngineerMode (manual)'], ['at', 'Perintah AT (khusus teknisi)'], ['settings', 'Nonaktif (hanya mode jaringan)']]},
  {k: 'bandLockFailSafeMs', label: 'Pemulihan Aman Otomatis (detik)', type: 'seconds', min: 5, max: 300},
  {k: 'bandAtLockCmd', label: 'Perintah AT Kunci', type: 'text', full: true, hint: 'Placeholder: {bands}, {mask}, {hexmask} — kosongkan bila tidak yakin'},
  {k: 'bandAtResetCmd', label: 'Perintah AT Reset', type: 'text', full: true, hint: 'mis. AT+EBAND=0xFFFF'}
];
var TETH_SCHEMA = [
  {k: 'autoTether', label: 'Sharing USB Otomatis', type: 'switch', hint: 'Nyalakan saat pemulihan dan jaga tetap aktif'},
  {k: 'tetherWaitMs', label: 'Waktu Tunggu Tethering (detik)', type: 'seconds', min: 1, max: 60},
  {k: 'tetherStallRecover', label: 'Pulihkan Otomatis Jika Macet', type: 'switch', hint: 'Mulai ulang sharing USB bila data tidak bergerak'},
  {k: 'tetherStallMin', label: 'Lama Macet Sebelum Dipulihkan (menit)', type: 'number', min: 1, max: 120, int: true}
];
var ADB_SCHEMA = [
  {k: 'adbWatchdog', label: 'Jaga ADB Tetap Aktif', type: 'switch', hint: 'Pulihkan ADB otomatis bila terputus'},
  {k: 'adbTcpPort', label: 'Port ADB TCP', type: 'number', min: 0, max: 65535, int: true, hint: '5555 (0 = nonaktif; atau 1024–65535)'}
];
var POWER_SCHEMA = [
  {k: 'batteryLimitEnabled', label: 'Aktifkan Auto Cut Charger', type: 'switch', hint: 'Kelola batas pengisian otomatis (butuh root)'},
  {k: 'batteryHighPct', label: 'Hentikan Pengisian Di (%)', type: 'number', min: 20, max: 100, int: true},
  {k: 'batteryLowPct', label: 'Mulai Mengisi Lagi Di (%)', type: 'number', min: 5, max: 95, int: true},
  {k: 'batteryCheckIntervalMs', label: 'Interval Cek Baterai (detik)', type: 'seconds', min: 5, max: 3600},
  {k: 'thermalLimitC', label: 'Batas Suhu CPU (°C)', type: 'number', min: 40, max: 95, int: true},
  {k: 'thermalPause', label: 'Jeda Pemulihan Saat Panas', type: 'switch'},
  {k: 'powerSaverOnBoot', label: 'Hemat Daya Saat Menyala', type: 'switch', hint: 'Matikan Wi-Fi, Bluetooth, dan lokasi sekali saat boot'},
  {k: 'batteryAlertEnabled', label: 'Peringatan Baterai Rendah & Charger Dicabut', type: 'switch'},
  {k: 'batteryAlertLowPct', label: 'Batas Baterai Rendah (%)', type: 'number', min: 5, max: 95, int: true},
  {k: 'thermalAlertEnabled', label: 'Peringatan Suhu CPU Panas / Normal', type: 'switch'}
];
var NOTIF_SCHEMA = [
  {k: 'telegramNotifyEnabled', label: 'Aktifkan Notifikasi Telegram', type: 'switch', hint: 'Sakelar utama semua notifikasi'},
  {k: 'batteryAlertEnabled', label: 'Baterai Rendah & Charger Dicabut', type: 'switch'},
  {k: 'batteryAlertLowPct', label: 'Batas Baterai Rendah (%)', type: 'number', min: 5, max: 95, int: true},
  {k: 'thermalAlertEnabled', label: 'Suhu CPU Panas / Normal', type: 'switch'},
  {k: 'signalAlertEnabled', label: 'Jaringan Turun ke 3G/2G', type: 'switch'},
  {k: 'dataAlertEnabled', label: 'Peringatan Kuota Data', type: 'switch'},
  {k: 'dataAlertPct', label: 'Batas Peringatan Kuota (%)', type: 'number', min: 10, max: 95, int: true},
  {k: 'smsForwardEnabled', label: 'Teruskan SMS ke Telegram', type: 'switch', hint: 'Butuh token bot dan chat ID'}
];
var AI_SCHEMA = [
  {k: 'aiBaseUrl', label: 'Alamat Layanan AI', type: 'text', full: true, placeholder: 'https://api.openai.com/v1'},
  {k: 'aiModel', label: 'Model AI', type: 'text', placeholder: 'gpt-4o-mini'},
  {k: 'aiApiKey', label: 'Kunci API AI', type: 'password', full: true, placeholder: 'Kosongkan jika tidak diubah'}
];
var GENERAL_SCHEMA = [
  {k: 'httpApiEnabled', label: 'Aktifkan Server API Lokal', type: 'switch', full: true},
  {k: 'httpApiPort', label: 'Port Server API', type: 'number', min: 1024, max: 65535, int: true, hint: '1024–65535; perubahan memicu restart server'},
  {k: 'techMode', label: 'Mode Teknis', type: 'switch'},
  {k: 'bootDelayMs', label: 'Jeda Boot (detik)', type: 'seconds', min: 0, max: 300},
  {k: 'logMaxBytes', label: 'Batas Ukuran Log (KB)', type: 'kb', min: 16, max: 10240}
];
var APN_DLG_SCHEMA = [
  {k: 'name', label: 'Nama APN', type: 'text'},
  {k: 'apn', label: 'APN', type: 'text'},
  {k: 'numeric', label: 'Numeric Operator', type: 'text', hint: '5–6 digit'},
  {k: 'mcc', label: 'MCC', type: 'text'},
  {k: 'mnc', label: 'MNC', type: 'text'},
  {k: 'type', label: 'Tipe APN', type: 'text'},
  {k: 'protocol', label: 'Protokol', type: 'text'},
  {k: 'roamingProtocol', label: 'Protokol Roaming', type: 'text'},
  {k: 'authtype', label: 'Auth Type', type: 'number', min: 0, max: 3, int: true, def: 0},
  {k: 'user', label: 'Nama Pengguna', type: 'text'},
  {k: 'password', label: 'Password APN', type: 'password', placeholder: 'Kosongkan jika tidak diubah'},
  {k: 'server', label: 'Server', type: 'text'},
  {k: 'proxy', label: 'Proxy', type: 'text'},
  {k: 'port', label: 'Port Proxy', type: 'text'},
  {k: 'mmsc', label: 'MMSC', type: 'text'},
  {k: 'mmsproxy', label: 'MMS Proxy', type: 'text'},
  {k: 'mmsport', label: 'MMS Port', type: 'text'},
  {k: 'bearer', label: 'Bearer', type: 'number', min: 0, max: 255, int: true, def: 0},
  {k: 'carrierEnabled', label: 'APN Aktif (carrier enabled)', type: 'switch', full: true, def: true}
];
</script>
"""

    private const val JS_TABS_A = """<script>
var TABS = ['beranda', 'jaringan', 'apn', 'band', 'tethering', 'adb', 'baterai', 'notifikasi', 'keamanan', 'pembaruan', 'sistem', 'log', 'pengaturan'];

function switchTab(tab) {
  if (TABS.indexOf(tab) < 0) tab = 'beranda';
  state.tab = tab;
  try { if (location.hash !== '#' + tab) history.replaceState(null, '', '#' + tab); } catch (e) {}
  for (var i = 0; i < TABS.length; i++) {
    var p = el('tab-' + TABS[i]);
    if (p) p.hidden = (TABS[i] !== tab);
  }
  var btns = document.querySelectorAll('#nav button[data-tab]');
  for (var j = 0; j < btns.length; j++) {
    var active = btns[j].getAttribute('data-tab') === tab;
    if (active) btns[j].setAttribute('aria-current', 'page');
    else btns[j].removeAttribute('aria-current');
    btns[j].setAttribute('aria-selected', active ? 'true' : 'false');
    btns[j].tabIndex = active ? 0 : -1;
  }
  loadTab(tab, true);
}
function startPolling() {
  stopPolling();
  state.pollTimer = setInterval(tick, 5000);
}
function stopPolling() {
  if (state.pollTimer) { clearInterval(state.pollTimer); state.pollTimer = null; }
}
function tick() {
  if (!T || document.hidden) return;
  state.tick++;
  loadStatus();
  var t = state.tab;
  if (t === 'beranda') {
    if (state.tick % 3 === 0) { loadRecovery(false); loadLogPreview(); }
  } else if (t === 'jaringan') {
    loadNetwork(false);
  } else if (t === 'apn') {
    if (state.tick % 3 === 0) loadApn(false);
  } else if (t === 'band') {
    if (state.tick % 2 === 0) loadBand(false);
  } else if (t === 'tethering') {
    loadTethering(false);
  } else if (t === 'adb') {
    loadAdb(false);
  } else if (t === 'baterai') {
    loadPower(false);
  } else if (t === 'notifikasi') {
    if (state.tick % 3 === 0) loadNotifications(false);
  } else if (t === 'keamanan') {
    if (state.tick % 3 === 0) loadSecurity(false);
  } else if (t === 'pembaruan') {
    if (state.tick % 2 === 0) loadUpdate(false);
  } else if (t === 'sistem') {
    if (state.tick % 6 === 0) loadSystem(false);
  } else if (t === 'log') {
    if (el('logAuto') && el('logAuto').checked) loadLog(true);
  }
}
function loadTab(tab, force) {
  if (tab === 'beranda') {
    if (!state.status) loadStatus();
    loadRecovery(force);
    loadLogPreview();
  } else if (tab === 'jaringan') {
    loadNetwork(force);
  } else if (tab === 'apn') {
    loadApn(force);
  } else if (tab === 'band') {
    loadBand(force);
  } else if (tab === 'tethering') {
    loadTethering(force);
  } else if (tab === 'adb') {
    loadAdb(force);
  } else if (tab === 'baterai') {
    loadPower(force);
  } else if (tab === 'notifikasi') {
    loadNotifications(force);
  } else if (tab === 'keamanan') {
    loadSecurity(force);
  } else if (tab === 'pembaruan') {
    loadUpdate(force);
  } else if (tab === 'sistem') {
    loadSystem(force);
  } else if (tab === 'log') {
    loadLog(true);
  } else if (tab === 'pengaturan') {
    loadGeneral(force);
  }
}
function loadStatus() {
  return api('/status').then(function (s) {
    state.status = s;
    if (s.config) state.config = s.config;
    renderHeader();
    renderHome();
    return s;
  }).catch(function (e) {
    if (e && e.status !== 401) {
      var t = el('topStatus');
      if (t) t.textContent = 'Gagal memuat status: ' + e.message;
    }
  });
}
function loadVersion() {
  return api('/version').then(function (v) {
    state.version = v;
    el('topVer').textContent = 'v' + (v.versionName || '?') + ' (code ' + (v.versionCode || '?') + ')';
  }).catch(function () {});
}
function phaseLabel(p) {
  var u = String(p || '').toUpperCase();
  var map = {IDLE: 'Siap', MONITOR: 'Memantau', 'MONITOR-NOROOT': 'Memantau (tanpa root)', QUIET: 'Jam tenang', THERMAL: 'Suhu panas', REFRESHING: 'Memulihkan koneksi', REBOOTING: 'Sedang mulai ulang', PAUSED: 'Dijeda', STOPPED: 'Berhenti'};
  return map[u] || p || '—';
}
function netTypeLabel(t) {
  var u = String(t || '').trim().toUpperCase();
  var map = {LTE: '4G (LTE)', 'LTE+': '4G+ (LTE)', 'H+': '3G+ (H+)', '3G': '3G', EDGE: '2G', '2G': '2G', EVDO: '3G (CDMA)', '1X': '3G (CDMA)', EHRPD: '3G (CDMA)', IWLAN: 'Panggilan lewat Wi-Fi'};
  return map[u] || (t ? t : '—');
}
function signalLabel(level) {
  if (level === 4) return 'Sangat baik (4/4)';
  if (level === 3) return 'Baik (3/4)';
  if (level === 2) return 'Cukup (2/4)';
  if (level === 1) return 'Lemah (1/4)';
  if (level === 0) return 'Tidak ada sinyal';
  return 'Belum terbaca';
}
function kpiHtml(label, value, sub) {
  return '<div class="kpi"><span class="muted">' + esc(label) + '</span><b>' + esc(value === null || value === undefined ? '—' : value) + '</b>' +
    (sub ? '<span class="muted">' + esc(sub) + '</span>' : '') + '</div>';
}
function renderHeader() {
  var s = state.status;
  if (!s) return;
  var cfg = s.config || {};
  var cls = 'warn';
  if (!s.serviceRunning) cls = 'warn';
  else if (cfg.enabled === false) cls = 'warn';
  else if (s.internetOk === true) cls = 'ok';
  else if (s.internetOk === false) cls = 'bad';
  el('topDot').className = 'dot ' + cls;
  var head = [];
  if (!s.serviceRunning) head.push('Agent berhenti');
  else if (cfg.enabled === false) head.push('Dijeda');
  else if (s.internetOk === true) head.push('Terhubung');
  else if (s.internetOk === false) head.push('Terputus');
  else head.push('Menunggu…');
  head.push(phaseLabel(s.phase));
  if (s.lastProbeLatencyMs >= 0) head.push(s.lastProbeLatencyMs + ' ms');
  el('topStatus').textContent = head.join(' · ');
  el('topDot').setAttribute('aria-label', head.join(' · '));
}
function renderHome() {
  var s = state.status;
  if (!s) return;
  var cfg = s.config || {};
  var st = s.stats || {};
  var r = state.recovery || {};
  var dot = el('heroDot');
  var title = el('heroTitle');
  var sub = el('heroSub');
  if (!s.serviceRunning) {
    dot.className = 'dot warn';
    title.textContent = 'Belum berjalan';
    sub.textContent = cfg.enabled === false ? 'Agent sedang dijeda' : 'Tekan Jalankan Agent untuk memulai';
  } else if (cfg.enabled === false) {
    dot.className = 'dot warn';
    title.textContent = 'Dijeda';
    sub.textContent = 'Aktifkan Agent agar pemulihan otomatis berjalan';
  } else if (s.internetOk === true) {
    dot.className = 'dot ok';
    title.textContent = 'Terhubung';
    var host = s.lastProbeHost || ((cfg.hosts && cfg.hosts[0]) || '-');
    sub.textContent = host + ' · ' + s.lastProbeLatencyMs + ' ms · diperiksa ' + fmtAgo(s.lastProbeAt);
  } else if (s.internetOk === false) {
    dot.className = 'dot bad';
    title.textContent = 'Terputus';
    sub.textContent = 'Gagal ' + s.consecutiveFailures + '/' + (cfg.failuresBeforeRefresh || '-') + ' · ' + (s.lastProbeDetail || fmtAgo(s.lastProbeAt));
  } else {
    dot.className = 'dot warn';
    title.textContent = 'Memeriksa…';
    sub.textContent = 'Belum ada hasil pemeriksaan koneksi';
  }
  var chips = [];
  chips.push('<span class="chip">' + esc(phaseLabel(s.phase)) + '</span>');
  chips.push('<span class="chip ' + (s.rootAvailable === true ? 'ok' : (s.rootAvailable === false ? 'bad' : 'warn')) + '">' +
    (s.rootAvailable === true ? 'Root aktif' : (s.rootAvailable === false ? 'Tanpa root' : 'Cek root')) + '</span>');
  if (r.quiet) chips.push('<span class="chip warn">Jam tenang</span>');
  if (s.thermalHot) chips.push('<span class="chip bad">Suhu panas</span>');
  if (r.preset) chips.push('<span class="chip ok">Mode ' + esc(r.preset) + '</span>');
  if (s.airplaneOn === true) chips.push('<span class="chip warn">Mode pesawat</span>');
  el('heroChips').innerHTML = chips.join('');

  var apnVal = s.apnCount >= 0 ? (s.apnCount + ' APN') : '—';
  var apnSub = s.apnPreferredName || s.apnOperator || '';
  var stbText = !cfg.stbRoutingEnabled ? 'Nonaktif' : (s.tetheringOn !== true ? 'Menunggu USB' : (s.stbRouteActive === true ? 'Aktif' : (s.stbRouteError ? 'Gagal' : 'Menunggu')));
  var stbSub = s.stbRouteActive === true ? (s.stbRoutePeerIp || '') : (s.stbRouteError || '');
  var adbText = (s.adbEnabled === true && s.adbdRunning === true) ? 'Aktif' : (s.adbEnabled === false ? 'Nonaktif' : '—');
  var adbSub = (cfg.adbTcpPort > 0) ? ('TCP ' + cfg.adbTcpPort + (s.adbTcpListening === true ? ' · siap' : '')) : 'TCP nonaktif';
  var battSub = '';
  if (s.batteryPct >= 0) {
    battSub = s.chargingPaused === true ? 'Cas dijeda' : (s.batteryPlugged === true ? 'Dicas' : (s.batteryPlugged === false ? 'Tidak dicas' : ''));
    if (s.batteryTempC !== null && s.batteryTempC !== undefined) battSub += ' · ' + s.batteryTempC + '°C';
  }
  var quotaSub = '';
  if (cfg.dataQuotaMb > 0 && s.dataUsageBytes >= 0) {
    quotaSub = fmtNum(Math.floor(s.dataUsageBytes / 1048576)) + ' / ' + fmtNum(cfg.dataQuotaMb) + ' MB';
  } else if (s.dataUsageBytes >= 0) quotaSub = fmtBytes(s.dataUsageBytes);
  var kpis = [
    kpiHtml('Internet', s.internetOk === true ? 'Terhubung' : (s.internetOk === false ? 'Terputus' : 'Menunggu'), s.lastProbeHost || ''),
    kpiHtml('Phase', phaseLabel(s.phase), s.lastError || ''),
    kpiHtml('Sharing USB', s.tetheringOn === true ? 'Aktif' : (s.tetheringOn === false ? 'Mati' : '—'), fmtBytes(s.tetherRxBytes) + ' / ' + fmtBytes(s.tetherTxBytes)),
    kpiHtml('Internet via STB', stbText, stbSub),
    kpiHtml('ADB', adbText, adbSub),
    kpiHtml('Baterai', s.batteryPct >= 0 ? (s.batteryPct + '%') : '—', battSub),
    kpiHtml('Suhu CPU', s.cpuTempC !== null && s.cpuTempC !== undefined ? (s.cpuTempC + '°C') : '—', s.thermalHot ? 'Panas' : ''),
    kpiHtml('IP Modem', s.mobileIp || '—', s.ipChangedAt ? ('berubah ' + fmtAgo(s.ipChangedAt)) : ''),
    kpiHtml('APN', apnVal, apnSub),
    kpiHtml('Pemakaian Data', quotaSub || '—', 'Kuota ' + (cfg.dataQuotaMb > 0 ? (fmtNum(cfg.dataQuotaMb) + ' MB') : ' tanpa batas')),
    kpiHtml('Pemulihan', (st.refreshTotal || 0) + '×', 'OK ' + (st.refreshOk || 0) + ' · gagal ' + (st.refreshFail || 0)),
    kpiHtml('Internet Putus', (st.outageTotal || 0) + '×', st.lastRecoveredAt ? ('pulih ' + fmtAgo(st.lastRecoveredAt)) : ''),
    kpiHtml('Uptime 24 jam', st.uptime24hPct === null || st.uptime24hPct === undefined ? '—' : (Number(st.uptime24hPct).toFixed(1) + '%'), 'Latensi rata-rata ' + (st.latencyAvgMs >= 0 ? (st.latencyAvgMs + ' ms') : '—')),
    kpiHtml('Service', s.serviceRunning ? 'Berjalan' : 'Berhenti', cfg.enabled === false ? 'Policy dijeda' : 'Policy aktif')
  ];
  el('homeKpis').innerHTML = kpis.join('');
  var chk = el('chkEnabled');
  if (chk) chk.checked = cfg.enabled !== false;
  var btnRefresh = el('btnRefresh');
  if (btnRefresh) {
    var refreshing = String(s.phase || '').toUpperCase() === 'REFRESHING';
    btnRefresh.disabled = refreshing;
    btnRefresh.textContent = refreshing ? 'Memulihkan…' : 'Pulihkan Koneksi';
  }
  var btnStart = el('btnStartService');
  var btnStop = el('btnStopService');
  if (btnStart) btnStart.hidden = !!s.serviceRunning;
  if (btnStop) btnStop.hidden = !s.serviceRunning;

  var stats = [];
  stats.push(kpiHtml('Total Pemulihan', (st.refreshTotal || 0) + '×', 'Hari ini ' + (st.refreshToday || 0) + '×'));
  stats.push(kpiHtml('Berhasil / Gagal', (st.refreshOk || 0) + ' / ' + (st.refreshFail || 0), ''));
  stats.push(kpiHtml('Internet Putus', (st.outageTotal || 0) + '×', st.lastOutageAt ? fmtAgo(st.lastOutageAt) : '—'));
  stats.push(kpiHtml('Pulih Terakhir', st.lastRecoveryMs > 0 ? fmtDur(st.lastRecoveryMs) : '—', st.lastRecoveredAt ? fmtAgo(st.lastRecoveredAt) : '—'));
  stats.push(kpiHtml('Reboot', (st.rebootTotal || 0) + '×', st.lastRebootAt ? fmtAgo(st.lastRebootAt) : '—'));
  stats.push(kpiHtml('Sampel Latensi', String(st.latencySamples || 0), st.latencyAvgMs >= 0 ? ('rata-rata ' + st.latencyAvgMs + ' ms') : '—'));
  var bars = '';
  var hourly = st.hourly || [];
  var maxLat = 1;
  var failHours = 0;
  for (var i = 0; i < hourly.length; i++) {
    if (hourly[i].latencyAvgMs > maxLat) maxLat = hourly[i].latencyAvgMs;
    if (hourly[i].fail > 0) failHours++;
  }
  if (hourly.length > 0) {
    var barHtml = '';
    for (var k = 0; k < hourly.length; k++) {
      var h = hourly[k];
      var pct = h.latencyAvgMs > 0 ? Math.max(4, Math.round(h.latencyAvgMs * 100 / maxLat)) : 0;
      var title = new Date(h.hour).toLocaleTimeString('id-ID', {hour: '2-digit'}) + ' · avg ' + (h.latencyAvgMs > 0 ? h.latencyAvgMs + ' ms' : '-') + ' · ok ' + h.ok + ' fail ' + h.fail;
      barHtml += '<span title="' + esc(title) + '" style="flex:1;height:' + pct + '%;min-height:' + (pct > 0 ? '3' : '1') + 'px;background:' + (h.fail > 0 ? 'var(--error)' : 'var(--primary)') + ';border-radius:2px;display:inline-block"></span>';
    }
    bars = '<div role="img" aria-label="Grafik latensi 24 jam: ' + failHours + ' jam dengan kegagalan" style="display:flex;gap:2px;align-items:flex-end;height:48px;margin-top:10px">' + barHtml + '</div>' +
      '<div class="muted">Grafik 24 jam: bar biru = sukses, bar merah = ada kegagalan (' + failHours + ' jam dengan kegagalan)</div>';
  }
  el('statsBox').innerHTML = '<div class="grid kpis">' + stats.join('') + '</div>' + bars;
}
function loadLogPreview() {
  return api('/log/friendly?lines=20').then(function (data) {
    var entries = (data && data.entries) || [];
    var lines = [];
    for (var i = entries.length - 1; i >= 0; i--) {
      var e = entries[i];
      var txt = e.friendly || e.raw;
      if (!txt) continue;
      lines.push((e.time ? e.time + '  ' : '') + txt);
      if (lines.length >= 20) break;
    }
    el('homeLog').textContent = lines.length ? lines.join('\n') : 'Belum ada aktivitas tercatat.';
  }).catch(function () {});
}
function renderPresets(force) {
  var r = state.recovery;
  if (!r) return;
  var list = r.presets || [];
  var html = '';
  for (var i = 0; i < list.length; i++) {
    var p = list[i];
    var active = r.preset === p.name;
    html += '<div class="item"><div class="itemMain"><b>Mode ' + esc(p.label) + (active ? ' <span class="badge ok">Aktif</span>' : '') + '</b>' +
      '<span class="muted">' + esc(p.description) + '</span></div>' +
      '<div class="itemActions"><button class="btn small' + (active ? '' : ' primary') + '" data-preset="' + esc(p.name) + '" data-label="' + esc(p.label) + '"' + (active ? ' disabled' : '') + '>Terapkan</button></div></div>';
  }
  setHtml('presetsBox', html || '<span class="muted">Tidak ada preset.</span>', force);
}
function handlePresetClick(ev) {
  var btn = ev.target && ev.target.closest ? ev.target.closest('button[data-preset]') : null;
  if (!btn) return;
  var name = btn.getAttribute('data-preset');
  var label = btn.getAttribute('data-label');
  confirmAction('Terapkan Mode ' + label + '?',
    'Pengaturan cek koneksi, batas gagal, durasi Auto Mode Pesawat, percobaan pemulihan, jeda, dan mulai ulang otomatis akan disesuaikan.',
    'Terapkan', false, function () {
      run(null, 'Menerapkan preset…', function () {
        return post('/preset', {name: name}).then(function (res) {
          toast('Mode ' + label + ' diterapkan', 'ok');
          state.recoveryFilled = false;
          return Promise.all([loadStatus(), loadRecovery(true)]);
        });
      }, 'recoveryMsg');
    });
}
function loadRecovery(force) {
  return api('/recovery').then(function (r) {
    state.recovery = r;
    renderPresets(force);
    if (state.status) renderHome();
    if (force || !state.recoveryFilled) {
      fillForm('recoveryForm', RECOVERY_SCHEMA, r.config || state.config || {}, 'rc_');
      state.recoveryFilled = true;
    }
    return r;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('recoveryMsg', e.message, 'err');
  });
}

// ------------------------------------------------------------------ jaringan

function renderNetworkInfo(n) {
  var level = n.signalLevel;
  var rsrp = (n.rsrp !== null && n.rsrp !== undefined) ? (n.rsrp + ' dBm') : '—';
  var rsrq = (n.rsrq !== null && n.rsrq !== undefined) ? (n.rsrq + ' dB') : '—';
  var earfcn = (n.earfcn !== null && n.earfcn !== undefined) ? n.earfcn : '—';
  var quotaText = '—';
  if (n.dataUsageBytes >= 0) {
    quotaText = fmtBytes(n.dataUsageBytes);
    if (n.dataQuotaMb > 0) {
      var pct = n.usagePct !== null && n.usagePct !== undefined ? n.usagePct : 0;
      quotaText = fmtNum(Math.floor(n.dataUsageBytes / 1048576)) + ' / ' + fmtNum(n.dataQuotaMb) + ' MB (' + pct + '%)';
    }
  }
  var guardText = n.lteGuardEnabled ? ('Aktif · mode ' + n.ltePreferredMode) : 'Nonaktif';
  var simText = n.simOperator || n.simNumeric ? ((n.simOperator || '') + (n.simNumeric ? ' · ' + n.simNumeric : '')) : '—';
  var simSelect = n.dataSimIndex === -1 ? 'Otomatis' : (n.dataSimIndex === 0 ? 'SIM 1' : (n.dataSimIndex === 1 ? 'SIM 2' : 'Otomatis'));
  el('netInfo').innerHTML = [
    kpiHtml('Operator', n.operator || '—', simText),
    kpiHtml('Jenis Jaringan', netTypeLabel(n.networkType), n.band ? ('Band ' + n.band) : ''),
    kpiHtml('Band / EARFCN', (n.band || '—') + ' / ' + earfcn, ''),
    kpiHtml('Sinyal', signalLabel(level), 'RSRP ' + rsrp + ' · RSRQ ' + rsrq),
    kpiHtml('Alamat IP', n.mobileIp || '—', n.ipChangedAt ? ('berubah ' + fmtAgo(n.ipChangedAt)) : ''),
    kpiHtml('Pemakaian Data', quotaText, n.dataUsageMonth ? ('bulan ' + n.dataUsageMonth) : ''),
    kpiHtml('Kuota', n.dataQuotaMb > 0 ? (fmtNum(n.dataQuotaMb) + ' MB') : 'Tanpa batas', 'Ambang ' + n.dataAlertPct + '% · ' + (n.dataAlertEnabled ? 'aktif' : 'nonaktif')),
    kpiHtml('Kunci Mode Jaringan', guardText, ''),
    kpiHtml('SIM untuk Data', simSelect, '')
  ].join('');
  var hist = n.ipHistory || [];
  var h = '';
  for (var i = 0; i < hist.length; i++) {
    h += '<div class="checkRow"><span class="mark">' + (i + 1) + '</span><div class="txt"><b class="mono">' + esc(hist[i].ip) + '</b><span>' + esc(fmtAgo(hist[i].at)) + ' · ' + esc(hist[i].at ? fmtTime(hist[i].at) : '') + '</span></div></div>';
  }
  el('netIpHistory').innerHTML = h || '<span class="muted">Belum ada riwayat alamat IP.</span>';
}
function fillRatSelect() {
  var sel = el('ratMode');
  if (!sel) return;
  var cur = state.config ? state.config.ltePreferredMode : 9;
  var html = '';
  var found = false;
  for (var i = 0; i < RAT_OPTIONS.length; i++) {
    var o = RAT_OPTIONS[i];
    if (o[0] === cur) found = true;
    html += '<option value="' + o[0] + '"' + (o[0] === cur ? ' selected' : '') + '>' + esc(o[1]) + '</option>';
  }
  if (!found) html += '<option value="' + esc(cur) + '" selected>Mode ' + esc(cur) + '</option>';
  sel.innerHTML = html;
}
function loadNetwork(force) {
  return Promise.all([api('/network'), ensureConfig(force)]).then(function (arr) {
    var n = arr[0];
    state.network = n;
    renderNetworkInfo(n);
    if (force || !state.netFilled) {
      fillForm('netForm', NET_SCHEMA, state.config || {}, 'net_');
      fillRatSelect();
      state.netFilled = true;
    }
    return n;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('netMsg', e.message, 'err');
  });
}
</script>
"""

    private const val JS_TABS_B = """<script>
// ------------------------------------------------------------------------ APN

function matchesGuard(apn, g) {
  if (!g || !g.name || !g.apn) return false;
  if (String(apn.name || '').trim().toLowerCase() !== String(g.name || '').trim().toLowerCase()) return false;
  if (String(apn.apn || '').trim().toLowerCase() !== String(g.apn || '').trim().toLowerCase()) return false;
  return true;
}
function apnGuardStateLabel(s) {
  var m = {ok: 'Pemulihan otomatis siap', missing: 'APN target belum aktif', waiting: 'Menunggu SIM', error: 'Pemulihan otomatis bermasalah'};
  return m[s] || 'Pemulihan otomatis nonaktif';
}
function renderApnSummary(a) {
  var pref = a.preferred;
  var g = a.guard || {};
  var guardTarget = (g.name || g.apn) ? ((g.name || '-') + ' (' + (g.apn || '-') + ')') : 'target belum diatur';
  var st = state.status || {};
  var warn = el('apnWarn');
  if (!a.rootAvailable) {
    warn.hidden = false;
    warn.textContent = 'Perlu akses root untuk menambah, mengubah, menghapus, atau memulihkan APN. Daftar APN tetap ditampilkan bila provider mengizinkan.';
  } else if (a.error) {
    warn.hidden = false;
    warn.textContent = 'Catatan: ' + a.error;
  } else {
    warn.hidden = true;
  }
  el('apnSummary').innerHTML = [
    kpiHtml('Operator', a.operator || '—', a.numeric || ''),
    kpiHtml('APN Utama', pref ? pref.name : 'Belum dipilih', pref ? pref.apn : ''),
    kpiHtml('Jumlah APN', (a.apns || []).length + ' APN', 'Sumber: ' + (a.source === 'provider' ? 'sistem' : (a.source === 'root' ? 'akses root' : '—'))),
    kpiHtml('Cadangan', a.backupAt > 0 ? (a.backupCount + ' APN') : 'Belum ada', a.backupAt > 0 ? fmtAgo(a.backupAt) : ''),
    kpiHtml('Pemulihan Otomatis', a.guardEnabled ? 'Aktif' : 'Nonaktif', guardTarget + (st.apnGuardState ? ' · ' + apnGuardStateLabel(st.apnGuardState) : '')),
    kpiHtml('Akses Root', a.rootAvailable ? 'Tersedia' : 'Tidak tersedia', a.source ? ('sumber ' + a.source) : '')
  ].join('');
  var root = !!a.rootAvailable;
  el('btnApnAdd').disabled = !root;
  el('btnApnRestore').disabled = !(root && a.backupAt > 0);
  el('btnApnBackup').disabled = !(root && (a.apns || []).length > 0);
  el('btnApnImport').disabled = !root;
  el('btnApnExport').disabled = (a.apns || []).length === 0;
}
function renderApnList(a, force) {
  var list = a.apns || [];
  var root = !!a.rootAvailable;
  var g = a.guard || {};
  var html = '';
  for (var i = 0; i < list.length; i++) {
    var p = list[i];
    var badges = '';
    if (p.preferred) badges += '<span class="badge ok">Utama</span>';
    if (p.current) badges += '<span class="badge">Aktif</span>';
    if (a.guardEnabled && matchesGuard(p, g)) badges += '<span class="badge warn">Target Pemulihan</span>';
    if (p.carrierEnabled === false) badges += '<span class="badge">Nonaktif</span>';
    var extras = '';
    if (p.user) extras += ' · user ' + p.user;
    if (p.proxy || p.port) extras += ' · proxy ' + (p.proxy || '') + ':' + (p.port || '');
    var dis = root ? '' : ' disabled';
    html += '<div class="item"><div class="itemMain"><b>' + esc(p.name || '(tanpa nama)') + badges + '</b>' +
      '<span class="muted">' + esc(p.apn) + ' · ' + esc(p.type || '') + ' · ' + esc(p.protocol || '') + esc(extras) + '</span>' +
      '<span class="muted small">ID ' + esc(p.id) + (p.numeric ? ' · numeric ' + esc(p.numeric) : '') + '</span></div>' +
      '<div class="itemActions">' +
      (p.id > 0 ? '<button class="btn small primary" data-apn-act="select" data-id="' + esc(p.id) + '"' + dis + '>Pilih</button>' : '') +
      '<button class="btn small" data-apn-act="edit" data-id="' + esc(p.id) + '"' + (p.id > 0 ? dis : ' disabled') + '>Ubah</button>' +
      '<button class="btn small" data-apn-act="target" data-id="' + esc(p.id) + '"' + dis + '>Target Guard</button>' +
      '<button class="btn small danger" data-apn-act="delete" data-id="' + esc(p.id) + '"' + dis + '>Hapus</button>' +
      '</div></div>';
  }
  setHtml('apnList', html || '<span class="muted">Belum ada APN untuk ditampilkan.</span>', force);
}
function renderApnPresets(p, force) {
  var active = (p && p.presets) || [];
  var all = (p && p.allPresets) || [];
  function btn(pr) {
    return '<button class="btn small" data-apn-preset="' + esc(pr.index) + '">' +
      esc(pr.operator || '') + ' (' + esc(pr.numeric || '') + ') · ' + esc(pr.name || pr.apn || '') + '</button>';
  }
  var h = '';
  for (var i = 0; i < active.length; i++) h += btn(active[i]);
  if (!h) h = '<span class="muted">Belum ada preset untuk operator SIM aktif (' + esc((p && p.numeric) || '-') + '). Tambah APN secara manual.</span>';
  var allBtns = '';
  for (var j = 0; j < all.length; j++) allBtns += btn(all[j]);
  if (all.length > active.length) {
    h += '<details class="full" style="width:100%"><summary>Semua preset (' + all.length + ')</summary><div class="btnRow">' + allBtns + '</div></details>';
  }
  setHtml('apnPresetsBox', h, force);
}
function loadApn(force) {
  return Promise.all([api('/apn'), api('/apn/presets')]).then(function (arr) {
    state.apn = arr[0];
    state.apnPresets = arr[1];
    renderApnSummary(state.apn);
    renderApnList(state.apn, force);
    renderApnPresets(state.apnPresets, force);
    if (force || !state.apnGuardFilled) {
      var g = state.apn.guard || {};
      fillForm('apnGuardForm', APN_GUARD_SCHEMA, {
        enabled: state.apn.guardEnabled,
        name: g.name || '',
        apn: g.apn || '',
        type: g.type || 'default,supl',
        numeric: g.numeric || state.apn.numeric || ''
      }, 'ag_');
      state.apnGuardFilled = true;
    }
    return state.apn;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('apnMsg', e.message, 'err');
  });
}
function openApnForm(apn) {
  state.apnEditId = (apn && apn.id > 0) ? apn.id : -1;
  var values = {};
  if (apn) for (var k in apn) values[k] = apn[k];
  if (!values.type) values.type = 'default,supl';
  if (!values.protocol) values.protocol = 'IPV4V6';
  if (!values.roamingProtocol) values.roamingProtocol = 'IPV4V6';
  if (values.carrierEnabled === undefined) values.carrierEnabled = true;
  if (values.authtype === undefined) values.authtype = 0;
  if (values.bearer === undefined) values.bearer = 0;
  fillForm('apnDlgForm', APN_DLG_SCHEMA, values, 'apn_');
  el('apnDlgTitle').textContent = state.apnEditId > 0 ? 'Ubah APN' : 'Tambah APN';
  setMsg('apnDlgMsg', '', '');
  var dlg = el('apnDlg');
  if (typeof dlg.showModal === 'function') { if (!dlg.open) dlg.showModal(); }
  else dlg.setAttribute('open', 'open');
  setTimeout(function () { var f = el('apn_name'); if (f) f.focus(); }, 30);
}
function closeApnDlg() {
  var d = el('apnDlg');
  if (typeof d.close === 'function') { if (d.open) d.close(); }
  else d.removeAttribute('open');
}
function saveApnForm() {
  setMsg('apnDlgMsg', '', '');
  var body;
  try {
    body = collectForm('apnDlgForm', APN_DLG_SCHEMA);
  } catch (e) {
    setMsg('apnDlgMsg', e.message, 'err');
    return;
  }
  if (state.apnEditId > 0) {
    body.id = state.apnEditId;
    if (!body.password) delete body.password;
  } else {
    body.id = -1;
  }
  run('apnSave', 'Menyimpan APN…', function () {
    return post('/apn/save', body).then(function (res) {
      closeApnDlg();
      toast((res && res.message) || 'APN tersimpan', 'ok');
      state.apnGuardFilled = false;
      return loadApn(true).then(function () { loadStatus(); });
    });
  }, 'apnDlgMsg');
}
function bindApn() {
  el('btnApnRefresh').addEventListener('click', function () {
    run('btnApnRefresh', 'Memuat APN…', function () { return loadApn(true); }, 'apnMsg');
  });
  el('btnApnAdd').addEventListener('click', function () { openApnForm(null); });
  el('btnApnBackup').addEventListener('click', function () {
    run('btnApnBackup', 'Membuat cadangan APN…', function () {
      return post('/apn/backup').then(function (res) {
        toast((res && res.message) || 'Cadangan APN dibuat', 'ok');
        return loadApn(true);
      });
    }, 'apnMsg');
  });
  el('btnApnRestore').addEventListener('click', function () {
    confirmAction('Pulihkan cadangan APN?',
      'APN yang hilang dari cadangan akan ditambahkan (tidak menimpa yang sudah ada) dan APN utama dipilih ulang. Cadangan saat ini disimpan ke cadangan sebelumnya.',
      'Pulihkan', false, function () {
        run('btnApnRestore', 'Memulihkan cadangan…', function () {
          return post('/apn/restore').then(function (res) {
            toast((res && res.message) || 'Cadangan dipulihkan', 'ok');
            state.apnGuardFilled = false;
            return loadApn(true).then(function () { return loadStatus(); });
          });
        }, 'apnMsg');
      });
  });
  el('btnApnExport').addEventListener('click', function () {
    confirmAction('Ekspor cadangan APN?',
      'File backup APN tanpa password (password APN tidak diekspor lewat HTTP; ekspor lengkap dengan kredensial tetap tersedia dari APK).',
      'Ekspor', false, function () {
        run('btnApnExport', 'Mengekspor cadangan…', function () {
          return apiText('/apn/export').then(function (txt) {
            downloadText('modemagent-apn-backup.json', txt, 'application/json');
            toast('Cadangan APN diekspor', 'ok');
          });
        }, 'apnMsg');
      });
  });
  el('btnApnImport').addEventListener('click', function () { el('apnFile').click(); });
  el('apnFile').addEventListener('change', function () {
    var f = this.files && this.files[0];
    this.value = '';
    if (!f) return;
    if (f.size > 262144) {
      setMsg('apnMsg', 'File cadangan APN terlalu besar (maks 256 KB)', 'err');
      return;
    }
    var reader = new FileReader();
    reader.onload = function () {
      var obj = null;
      try { obj = JSON.parse(String(reader.result)); } catch (e) {
        setMsg('apnMsg', 'File cadangan APN tidak valid', 'err');
        return;
      }
      if (!obj || typeof obj !== 'object' || !Array.isArray(obj.apns)) {
        setMsg('apnMsg', 'File cadangan APN tidak valid', 'err');
        return;
      }
      run(null, 'Mengimpor cadangan…', function () {
        return post('/apn/import', obj).then(function (res) {
          toast((res && res.message) || 'Cadangan diimpor', 'ok');
          return loadApn(true);
        });
      }, 'apnMsg');
    };
    reader.readAsText(f);
  });
  el('btnApnGuardSave').addEventListener('click', function () {
    run('btnApnGuardSave', 'Menyimpan guard APN…', function () {
      var body = collectForm('apnGuardForm', APN_GUARD_SCHEMA);
      return post('/apn/guard', body).then(function () {
        toast('Target pemulihan APN tersimpan', 'ok');
        setMsg('apnGuardMsg', 'Target pemulihan APN tersimpan', 'ok');
        state.apnGuardFilled = false;
        return loadApn(true);
      });
    }, 'apnGuardMsg');
  });
  el('apnDlgClose').addEventListener('click', closeApnDlg);
  el('apnCancel').addEventListener('click', closeApnDlg);
  el('apnSave').addEventListener('click', saveApnForm);
  el('apnList').addEventListener('click', function (ev) {
    var b = ev.target && ev.target.closest ? ev.target.closest('button[data-apn-act]') : null;
    if (!b) return;
    var act = b.getAttribute('data-apn-act');
    var id = Number(b.getAttribute('data-id'));
    if (!id || id <= 0) return;
    var list = (state.apn && state.apn.apns) || [];
    var apn = null;
    for (var i = 0; i < list.length; i++) if (list[i].id === id) apn = list[i];
    if (!apn) return;
    if (act === 'edit') { openApnForm(apn); return; }
    if (act === 'select') {
      confirmAction('Pilih APN ini?',
        'Jadikan "' + apn.name + '" sebagai APN utama lalu terapkan sekarang (pemulihan koneksi jika agent aktif)?',
        'Pilih & Terapkan', false, function () {
          run(null, 'Memilih & menerapkan APN…', function () {
            return post('/apn/select', {id: id, apply: true}).then(function (res) {
              toast((res && res.message) || 'APN dipilih', 'ok');
              state.apnGuardFilled = false;
              return loadApn(true).then(function () { return loadStatus(); });
            });
          }, 'apnMsg');
        });
      return;
    }
    if (act === 'delete') {
      confirmAction('Hapus APN?',
        'Hapus "' + apn.name + '" (' + apn.apn + ')? Cadangan otomatis dibuat sebelum menghapus.',
        'Hapus', true, function () {
          run(null, 'Menghapus APN…', function () {
            return post('/apn/delete', {id: id}).then(function (res) {
              toast((res && res.message) || 'APN dihapus', 'ok');
              state.apnGuardFilled = false;
              return loadApn(true).then(function () { return loadStatus(); });
            });
          }, 'apnMsg');
        });
      return;
    }
    if (act === 'target') {
      confirmAction('Jadikan target pemulihan otomatis?',
        'APN "' + apn.name + '" (' + apn.apn + ') akan menjadi target Pemulihan APN Otomatis dan guard diaktifkan.',
        'Jadikan Target', false, function () {
          run(null, 'Menyimpan target guard…', function () {
            return post('/apn/guard', {targetId: id}).then(function (res) {
              toast((res && res.message) || 'Target pemulihan disimpan', 'ok');
              state.apnGuardFilled = false;
              return loadApn(true);
            });
          }, 'apnMsg');
        });
    }
  });
  el('apnPresetsBox').addEventListener('click', function (ev) {
    var b = ev.target && ev.target.closest ? ev.target.closest('button[data-apn-preset]') : null;
    if (!b) return;
    var idx = Number(b.getAttribute('data-apn-preset'));
    var all = (state.apnPresets && state.apnPresets.allPresets) || [];
    for (var i = 0; i < all.length; i++) {
      if (all[i].index === idx) { openApnForm(all[i]); return; }
    }
  });
}
</script>
"""

    private const val JS_TABS_C = """<script>
// ----------------------------------------------------------------------- Band

var COMMON_BANDS = [1, 2, 3, 4, 5, 7, 8, 9, 12, 20, 28, 38, 40, 41];
function parseBandsCsv(s) {
  var out = [];
  String(s || '').split(/[,\s;]+/).forEach(function (x) {
    var n = parseInt(x, 10);
    if (!isNaN(n) && n >= 1 && n <= 71 && out.indexOf(n) < 0) out.push(n);
  });
  out.sort(function (a, b) { return a - b; });
  return out;
}
function bandLabel(bands) {
  if (!bands || bands.length === 0) return 'Semua band';
  return bands.map(function (b) { return 'B' + b; }).join(', ');
}
function lockStateLabel(s) {
  var map = {applied: 'Aktif', manual: 'Perlu diatur manual lewat menu MTK', unsupported: 'Tidak didukung di perangkat ini', reverted: 'Dilepas otomatis (pemulihan aman)', error: 'Gagal', off: 'Tidak aktif'};
  return map[s] || (s || 'Tidak aktif');
}
function renderBandInfo(b) {
  var status = lockStateLabel(b.lockState);
  var target = b.lockEnabled ? bandLabel(b.lockBands) : 'Semua band';
  var applied = b.lockAppliedAt ? fmtAgo(b.lockAppliedAt) : '—';
  el('bandInfo').innerHTML = [
    kpiHtml('Band Aktif', b.servingBand ? ('Band ' + b.servingBand) : 'Belum terbaca', netTypeLabel(b.networkType)),
    kpiHtml('Target Kunci', target, b.lockEnabled ? 'Kunci aktif' : 'Kunci nonaktif'),
    kpiHtml('Status Kunci', status, b.lockError || ''),
    kpiHtml('Metode Kunci', b.backendLabel || '—', 'AT ' + (b.atWriteConfigured ? 'siap' : 'belum diatur') + (b.atNode ? (' · ' + b.atNode) : '')),
    kpiHtml('Pemulihan Aman', Math.round(b.failSafeMs / 1000) + ' detik', 'Diterapkan ' + applied),
    kpiHtml('Akses Root', b.rootAvailable ? 'Tersedia' : 'Tidak tersedia', b.engineerAvailable ? 'EngineerMode tersedia' : '')
  ].join('');
}
function renderBandChips(selected) {
  var all = COMMON_BANDS.slice();
  for (var i = 0; i < selected.length; i++) if (all.indexOf(selected[i]) < 0) all.push(selected[i]);
  all.sort(function (a, b) { return a - b; });
  var html = '';
  for (var j = 0; j < all.length; j++) {
    var b = all[j];
    html += '<label class="check" style="padding:0 9px;border:1px solid var(--outline);border-radius:999px;background:var(--surface2);min-height:44px">' +
      '<input type="checkbox" data-band-chip="' + b + '"' + (selected.indexOf(b) >= 0 ? ' checked' : '') + '> B' + b + '</label>';
  }
  el('bandChips').innerHTML = html || '<span class="muted">—</span>';
  el('bandCsv').value = selected.join(',');
}
function renderBandPresets(b, force) {
  var presets = b.presets || [];
  var html = '';
  for (var i = 0; i < presets.length; i++) {
    var p = presets[i];
    html += '<button class="btn small" data-band-preset="' + i + '" title="' + esc(p.description || '') + '">' + esc(p.label) + '</button>';
  }
  setHtml('bandPresetsBox', html || '<span class="muted">Tidak ada preset.</span>', force);
}
function loadBand(force) {
  return Promise.all([api('/band'), ensureConfig(force || !state.bandFilled)]).then(function (arr) {
    var b = arr[0];
    state.band = b;
    renderBandInfo(b);
    renderBandPresets(b, force);
    if (force || !state.bandFilled) {
      fillForm('bandForm', BAND_SCHEMA, state.config || {}, 'bd_');
      state.bandSelected = (b.lockBands || []).slice();
      renderBandChips(state.bandSelected);
      state.bandFilled = true;
    }
    return b;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('bandMsg', e.message, 'err');
  });
}
function bindBand() {
  el('bandChips').addEventListener('change', function () {
    var boxes = el('bandChips').querySelectorAll('input[data-band-chip]');
    var sel = [];
    for (var i = 0; i < boxes.length; i++) if (boxes[i].checked) sel.push(Number(boxes[i].getAttribute('data-band-chip')));
    sel.sort(function (a, b) { return a - b; });
    state.bandSelected = sel;
    el('bandCsv').value = sel.join(',');
  });
  el('bandCsv').addEventListener('input', function () {
    var sel = parseBandsCsv(this.value);
    state.bandSelected = sel;
    var boxes = el('bandChips').querySelectorAll('input[data-band-chip]');
    for (var i = 0; i < boxes.length; i++) boxes[i].checked = sel.indexOf(Number(boxes[i].getAttribute('data-band-chip'))) >= 0;
  });
  el('bandCsv').addEventListener('change', function () {
    state.bandSelected = parseBandsCsv(this.value);
    renderBandChips(state.bandSelected);
  });
  el('bandPresetsBox').addEventListener('click', function (ev) {
    var b = ev.target && ev.target.closest ? ev.target.closest('button[data-band-preset]') : null;
    if (!b) return;
    var idx = Number(b.getAttribute('data-band-preset'));
    var presets = (state.band && state.band.presets) || [];
    if (!presets[idx]) return;
    state.bandSelected = (presets[idx].bands || []).slice();
    renderBandChips(state.bandSelected);
    toast('Preset ' + presets[idx].label + ' dipilih — tekan Terapkan Kunci', 'ok');
  });
  el('btnBandApply').addEventListener('click', function () {
    var bands = parseBandsCsv(el('bandCsv').value);
    if (bands.length === 0) { setMsg('bandMsg', 'Pilih minimal satu band LTE', 'err'); return; }
    confirmAction('Kunci band LTE?',
      'Modem akan dibatasi ke ' + bandLabel(bands) + '. Bila band tersebut tidak tersedia, sinyal bisa hilang; pemulihan aman akan melepas kunci bila internet mati.',
      'Terapkan', false, function () {
        run('btnBandApply', 'Menerapkan kunci band…', function () {
          return post('/band/lock', {bands: bands, reconnect: true}).then(function (res) {
            toast(res.message || 'Kunci band diterapkan', 'ok');
            state.bandFilled = false;
            return loadBand(true).then(function () { loadStatus(); loadNetwork(false); });
          });
        }, 'bandMsg');
      });
  });
  el('btnBandReset').addEventListener('click', function () {
    confirmAction('Reset ke semua band?',
      'Kunci band dilepas dan modem kembali memakai semua band yang didukung.',
      'Reset', true, function () {
        run('btnBandReset', 'Melepas kunci band…', function () {
          return post('/band/reset', {reconnect: true}).then(function (res) {
            toast(res.message || 'Kunci band dilepas ke semua band', 'ok');
            state.bandFilled = false;
            return loadBand(true).then(function () { loadStatus(); });
          });
        }, 'bandMsg');
      });
  });
  el('btnBandEngineer').addEventListener('click', function () {
    confirmAction('Buka Menu MTK?', 'Aplikasi EngineerMode MediaTek akan dibuka di layar HP (butuh root). Pilih Band Mode di sana.', 'Buka', false, function () {
      run('btnBandEngineer', 'Membuka Menu MTK…', function () {
        return post('/band/engineer').then(function (res) {
          toast(res.message || 'Menu MTK dibuka', 'ok');
        });
      }, 'bandMsg');
    });
  });
  el('btnBandSave').addEventListener('click', function () {
    run('btnBandSave', 'Menyimpan pengaturan band…', function () {
      var body = collectForm('bandForm', BAND_SCHEMA);
      return post('/config', body).then(function (res) {
        if (res && res.config) state.config = res.config;
        toast('Pengaturan kunci band tersimpan', 'ok');
        setMsg('bandMsg2', 'Tersimpan', 'ok');
        return loadBand(true);
      });
    }, 'bandMsg2');
  });
}

// ------------------------------------------------------------------ tethering

function renderTetheringInfo(t) {
  el('tethInfo').innerHTML = [
    kpiHtml('Sharing USB', t.tetheringOn === true ? 'Aktif' : (t.tetheringOn === false ? 'Mati' : 'Belum diketahui'), t.tetheringOn === true ? 'Perangkat lain bisa memakai internet HP' : 'Belum tersambung ke perangkat lain'),
    kpiHtml('Trafik Data USB', fmtBytes(t.tetherRxBytes), 'Masuk ' + fmtBytes(t.tetherRxBytes) + ' · keluar ' + fmtBytes(t.tetherTxBytes)),
    kpiHtml('Otomatis', t.autoTether ? 'Aktif' : 'Nonaktif', 'Tunggu ' + Math.round(t.tetherWaitMs / 1000) + ' detik'),
    kpiHtml('Pulihkan Jika Macet', t.tetherStallRecover ? 'Aktif' : 'Nonaktif', 'Batas ' + t.tetherStallMin + ' menit'),
    kpiHtml('Akses Root', t.rootAvailable ? 'Tersedia' : 'Tidak tersedia', '')
  ].join('');
}
function stbStatusLabel(stb, cfgEnabled) {
  if (!cfgEnabled) return 'Nonaktif';
  if (stb.tetheringOn !== true) return 'Menunggu Sharing USB';
  if (stb.active === true) return 'Aktif';
  if (stb.error) return 'Gagal';
  if (stb.active === false) return 'Belum aktif';
  return 'Memeriksa…';
}
function renderStbInfo(stb) {
  var cfg = state.config || {};
  var enabled = stb.enabled === true;
  state.stbSuppress = true;
  el('chkStbEnabled').checked = enabled;
  state.stbSuppress = false;
  el('stbInfo').innerHTML = [
    kpiHtml('Routing STB', stbStatusLabel(stb, enabled), enabled ? 'Sakelar aktif' : 'Sakelar nonaktif'),
    kpiHtml('IP STB', stb.peerIp || '—', stb.interface || ''),
    kpiHtml('Rule', stb.active === true ? 'Aktif (table 100)' : 'Nonaktif', ''),
    kpiHtml('Error', stb.error || '—', ''),
    kpiHtml('Syarat', (stb.rootAvailable ? 'Root OK' : 'Butuh root') + ' · ' + (stb.tetheringOn === true ? 'USB OK' : 'USB belum aktif'), 'Tailscale STB wajib OFF')
  ].join('');
}
function loadTethering(force) {
  return api('/tethering').then(function (t) {
    state.tethering = t;
    renderTetheringInfo(t);
    renderStbInfo(t.stb || {enabled: false, requirements: {}});
    if (force || !state.tethFilled) {
      fillForm('tethForm', TETH_SCHEMA, t, 'tt_');
      state.tethFilled = true;
    }
    return t;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('tethMsg', e.message, 'err');
  });
}
function bindTethering() {
  el('btnTethRefresh').addEventListener('click', function () {
    run('btnTethRefresh', 'Memuat tethering…', function () { return loadTethering(true); }, 'tethMsg');
  });
  el('btnTethEnsure').addEventListener('click', function () {
    confirmAction('Pastikan Sharing USB aktif?', 'Agent akan menyalakan Sharing USB (butuh root) dan menerapkan ulang routing STB bila aktif.', 'Pastikan', false, function () {
      run('btnTethEnsure', 'Menyalakan sharing USB…', function () {
        return post('/tethering/ensure').then(function (res) {
          toast(res.message || 'Sharing USB aktif', 'ok');
          return loadTethering(true).then(function () { return loadStatus(); });
        });
      }, 'tethMsg');
    });
  });
  el('btnTethRestart').addEventListener('click', function () {
    confirmAction('Mulai ulang Sharing USB?', 'Koneksi USB ke perangkat lain akan terputus sebentar lalu disambung ulang (butuh root).', 'Mulai Ulang', true, function () {
      run('btnTethRestart', 'Memulai ulang sharing USB…', function () {
        return post('/tethering/restart').then(function (res) {
          toast(res.message || 'Sharing USB dimulai ulang', 'ok');
          return loadTethering(true).then(function () { return loadStatus(); });
        });
      }, 'tethMsg');
    });
  });
  el('btnTethSave').addEventListener('click', function () {
    run('btnTethSave', 'Menyimpan pengaturan tethering…', function () {
      var body = collectForm('tethForm', TETH_SCHEMA);
      return post('/config', body).then(function (res) {
        if (res && res.config) state.config = res.config;
        toast('Pengaturan tethering tersimpan', 'ok');
        setMsg('tethMsg2', 'Tersimpan', 'ok');
        return loadTethering(true);
      });
    }, 'tethMsg2');
  });
  el('chkStbEnabled').addEventListener('change', function () {
    if (state.stbSuppress) return;
    var box = this;
    var want = box.checked;
    if (want) {
      confirmAction('Aktifkan Internet via STB?',
        '• Hanya app ini yang lewat STB\n• Butuh root, Sharing USB, inject STB\n• Matikan Tailscale STB (route 192.168.42.0/24)\n• Tidak mengubah pengaturan STB',
        'Aktifkan', false, function () {
          run(null, 'Menerapkan routing STB…', function () {
            return post('/stb/enable', {enabled: true}).then(function (res) {
              toast(res.message || 'Routing STB diaktifkan', 'ok');
              return loadStatus();
            });
          }, 'stbMsg').then(function () { loadTethering(true); });
        }, function () { box.checked = false; });
    } else {
      confirmAction('Matikan routing STB?', 'Rule routing STB milik app ini akan dibersihkan (butuh root).', 'Matikan', true, function () {
        run(null, 'Membersihkan routing STB…', function () {
          return post('/stb/enable', {enabled: false}).then(function (res) {
            toast(res.message || 'Routing STB dinonaktifkan', 'ok');
            return loadStatus();
          });
        }, 'stbMsg').then(function () { loadTethering(true); });
      }, function () { box.checked = true; });
    }
  });
  el('btnStbReapply').addEventListener('click', function () {
    confirmAction('Terapkan ulang routing STB?', 'Rule/route STB akan dibersihkan lalu dipasang ulang dengan deteksi peer terbaru (butuh root & Sharing USB).', 'Terapkan Ulang', false, function () {
      run('btnStbReapply', 'Menerapkan ulang routing STB…', function () {
        return post('/stb/reapply').then(function (res) {
          toast(res.message || 'Routing STB diterapkan ulang', 'ok');
          return loadTethering(true).then(function () { return loadStatus(); });
        });
      }, 'stbMsg');
    });
  });
  el('btnStbCleanup').addEventListener('click', function () {
    confirmAction('Bersihkan rule routing STB?', 'Rule/table routing milik app ini akan dihapus (butuh root). Bila sakelar STB aktif, service akan menerapkannya ulang otomatis.', 'Bersihkan', true, function () {
      run('btnStbCleanup', 'Membersihkan rule routing STB…', function () {
        return post('/stb/cleanup').then(function (res) {
          toast(res.message || 'Rule STB dibersihkan', 'ok');
          return loadTethering(true).then(function () { return loadStatus(); });
        });
      }, 'stbMsg');
    });
  });
}

// ------------------------------------------------------------------------ ADB

function copyText(text) {
  function fallback() {
    var ta = document.createElement('textarea');
    ta.value = text;
    ta.style.position = 'fixed';
    ta.style.left = '-999px';
    document.body.appendChild(ta);
    ta.select();
    var ok = false;
    try { ok = document.execCommand('copy'); } catch (e) {}
    document.body.removeChild(ta);
    toast(ok ? 'Disalin ke clipboard' : 'Gagal menyalin — pilih teks manual', ok ? 'ok' : 'err');
  }
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(text).then(function () { toast('Disalin ke clipboard', 'ok'); }, fallback);
  } else {
    fallback();
  }
}
function renderAdbInfo(a) {
  var cfg = state.config || {};
  var port = a.configAdbTcpPort;
  var tcpText = a.adbTcpListening === true ? 'Port ' + port + ' · siap diakses' : ('Port ' + port + ' · belum aktif');
  if (port <= 0) tcpText = 'Nonaktif';
  el('adbInfo').innerHTML = [
    kpiHtml('ADB Lewat USB', (a.adbEnabled === true && a.adbdRunning === true) ? 'Aktif' : (a.adbEnabled === false ? 'Nonaktif' : 'Belum diketahui'), a.usbFunctions || ''),
    kpiHtml('ADB Lewat Jaringan', tcpText, 'Watchdog ' + (a.adbWatchdog ? 'aktif' : 'nonaktif')),
    kpiHtml('Host Laptop', a.lanIp || '—', 'Port ' + (port > 0 ? port : 'nonaktif')),
    kpiHtml('Akses Root', a.rootAvailable ? 'Tersedia' : 'Tidak tersedia', '')
  ].join('');
  el('adbCmds').textContent = a.laptopCommands || '—';
  el('adbRemoteNote').textContent = 'Host ' + (a.lanIp || '-') + ' · Port ' + (port > 0 ? port : 'nonaktif');
}
function loadAdb(force) {
  return api('/adb').then(function (a) {
    state.adb = a;
    renderAdbInfo(a);
    if (force || !state.adbFilled) {
      fillForm('adbForm', ADB_SCHEMA, {adbWatchdog: a.adbWatchdog, adbTcpPort: a.configAdbTcpPort}, 'adb_');
      state.adbFilled = true;
    }
    return a;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('adbMsg', e.message, 'err');
  });
}
function bindAdb() {
  el('btnAdbRepair').addEventListener('click', function () {
    confirmAction('Perbaiki ADB?', 'Agent akan memulihkan adb_enabled, persist.sys.usb.config, dan fungsi USB ADB (butuh root).', 'Perbaiki', false, function () {
      run('btnAdbRepair', 'Memperbaiki ADB…', function () {
        return post('/adb/repair').then(function (res) {
          toast(res.message || 'ADB berhasil diperbaiki', 'ok');
          return loadAdb(true).then(function () { return loadStatus(); });
        });
      }, 'adbMsg');
    });
  });
  el('btnAdbTcpEnable').addEventListener('click', function () {
    var port = state.adb ? state.adb.configAdbTcpPort : (state.config ? state.config.adbTcpPort : 0);
    if (!port || port <= 0) { setMsg('adbMsg', 'Atur Port ADB TCP terlebih dahulu (bukan 0)', 'err'); return; }
    confirmAction('Aktifkan ADB lewat jaringan?', 'adbd akan listen di port ' + port + ' (butuh root). ADB USB dari STB akan terputus sementara.', 'Aktifkan', false, function () {
      run('btnAdbTcpEnable', 'Mengaktifkan ADB lewat jaringan…', function () {
        return post('/adb/tcp/enable', {port: port}).then(function (res) {
          toast(res.message || 'ADB lewat jaringan aktif', 'ok');
          return loadAdb(true).then(function () { return loadStatus(); });
        });
      }, 'adbMsg');
    });
  });
  el('btnAdbTcpDisable').addEventListener('click', function () {
    confirmAction('Matikan ADB TCP?', 'Port ADB TCP akan diubah ke 0 dan listener adbd di jaringan dihentikan (butuh root).', 'Matikan', true, function () {
      run('btnAdbTcpDisable', 'Mematikan ADB TCP…', function () {
        return post('/adb/tcp/disable').then(function (res) {
          toast(res.message || 'ADB TCP dimatikan', 'ok');
          return loadAdb(true).then(function () { return loadStatus(); });
        });
      }, 'adbMsg');
    });
  });
  el('btnAdbSave').addEventListener('click', function () {
    run('btnAdbSave', 'Menyimpan pengaturan ADB…', function () {
      var body = collectForm('adbForm', ADB_SCHEMA);
      if (body.adbTcpPort !== 0 && (body.adbTcpPort < 1024 || body.adbTcpPort > 65535)) {
        throw new Error('Port ADB TCP harus 0 atau 1024–65535');
      }
      return post('/config', body).then(function (res) {
        if (res && res.config) state.config = res.config;
        toast('Pengaturan ADB tersimpan', 'ok');
        setMsg('adbMsg2', 'Tersimpan', 'ok');
        state.adbFilled = false;
        return loadAdb(true);
      });
    }, 'adbMsg2');
  });
  el('btnAdbKeyInstall').addEventListener('click', function () {
    var key = el('adbKeyInput').value.trim();
    if (key.length < 40 || key.length > 2048) { setMsg('adbKeyMsg', 'Format kunci publik tidak valid', 'err'); return; }
    confirmAction('Pasang kunci publik ADB?', 'Kunci akan ditambahkan ke /data/misc/adb/adb_keys di HP (butuh root).', 'Pasang', false, function () {
      run('btnAdbKeyInstall', 'Memasang kunci publik…', function () {
        return api('/adbkey', {method: 'POST', body: key, headers: {'Content-Type': 'text/plain; charset=utf-8'}}).then(function () {
          el('adbKeyInput').value = '';
          toast('Kunci publik berhasil dipasang', 'ok');
          setMsg('adbKeyMsg', 'Kunci publik berhasil dipasang', 'ok');
        });
      }, 'adbKeyMsg');
    });
  });
  el('btnAdbCopy').addEventListener('click', function () {
    copyText(el('adbCmds').textContent || '');
  });
}

// ---------------------------------------------------------------------- baterai

function renderPowerInfo(p) {
  var plugged = p.batteryPlugged === true ? 'dicas' : (p.batteryPlugged === false ? 'tidak dicas' : 'status cas belum diketahui');
  var btemp = p.batteryTempC !== null && p.batteryTempC !== undefined ? (p.batteryTempC + '°C') : 'Belum terbaca';
  var ctemp = p.cpuTempC !== null && p.cpuTempC !== undefined ? (p.cpuTempC + '°C') : 'Belum terbaca';
  el('powerInfo').innerHTML = [
    kpiHtml('Baterai', p.batteryPct >= 0 ? (p.batteryPct + '%') : 'Belum terbaca', plugged),
    kpiHtml('Pengisian', p.chargingPaused === true ? 'Dijeda (batas tercapai)' : (p.chargingPaused === false ? 'Normal' : 'Belum diketahui'), ''),
    kpiHtml('Suhu Baterai', btemp, ''),
    kpiHtml('Suhu CPU', ctemp, p.thermalHot ? 'Panas — pemulihan dijeda' : 'Normal'),
    kpiHtml('Sensor Pengisian', p.chargingNode ? 'Terdeteksi' : (p.rootAvailable ? 'Tidak tersedia' : 'Perlu akses root'), p.chargingNode || '')
  ].join('');
}
function loadPower(force) {
  return api('/power').then(function (p) {
    state.power = p;
    renderPowerInfo(p);
    if (force || !state.powerFilled) {
      fillForm('powerForm', POWER_SCHEMA, p.config || {}, 'pw_');
      state.powerFilled = true;
    }
    return p;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('powerMsg', e.message, 'err');
  });
}
function bindPower() {
  el('btnPowerSave').addEventListener('click', function () {
    run('btnPowerSave', 'Menyimpan pengaturan baterai…', function () {
      var body = collectForm('powerForm', POWER_SCHEMA);
      return post('/config', body).then(function (res) {
        if (res && res.config) state.config = res.config;
        toast('Pengaturan baterai tersimpan', 'ok');
        setMsg('powerMsg', 'Tersimpan', 'ok');
        return loadPower(true);
      });
    }, 'powerMsg');
  });
}

// ------------------------------------------------------------------ notifikasi

function renderNotifInfo(n) {
  el('notifInfo').innerHTML = [
    kpiHtml('Telegram', n.telegramConfigured ? 'Siap' : 'Belum diatur', 'Token ' + (n.telegramTokenSet ? 'terisi' : 'kosong') + ' · Chat ' + (n.telegramChatIdSet ? 'terisi' : 'kosong')),
    kpiHtml('Notifikasi Telegram', n.telegramNotifyEnabled ? 'Aktif' : 'Nonaktif', 'Sakelar utama'),
    kpiHtml('SMS ke Telegram', n.smsForwardEnabled ? 'Aktif' : 'Nonaktif', 'Izin SMS ' + (n.smsPermissionGranted ? 'diberikan' : 'belum diberikan')),
    kpiHtml('Peringatan Baterai', n.batteryAlertEnabled ? 'Aktif' : 'Nonaktif', 'Ambang ' + n.batteryAlertLowPct + '%'),
    kpiHtml('Peringatan Suhu', n.thermalAlertEnabled ? 'Aktif' : 'Nonaktif', ''),
    kpiHtml('Peringatan Kuota', n.dataAlertEnabled ? 'Aktif' : 'Nonaktif', 'Ambang ' + n.dataAlertPct + '%'),
    kpiHtml('Jaringan Turun', n.signalAlertEnabled ? 'Aktif' : 'Nonaktif', '')
  ].join('');
}
function loadNotifications(force) {
  return api('/notifications').then(function (n) {
    state.notifications = n;
    renderNotifInfo(n);
    if (force || !state.notifFilled) {
      fillForm('notifForm', NOTIF_SCHEMA, n, 'nt_');
      state.notifFilled = true;
    }
    return n;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('notifMsg', e.message, 'err');
  });
}
function bindNotifications() {
  el('btnTgSave').addEventListener('click', function () {
    var token = el('tgToken').value.trim();
    var chat = el('tgChat').value.trim();
    if (!token && !chat) { setMsg('tgMsg', 'Isi token bot atau chat ID terlebih dahulu', 'err'); return; }
    var body = {};
    if (token) body.botToken = token;
    if (chat) body.chatId = chat;
    run('btnTgSave', 'Menyimpan kredensial Telegram…', function () {
      return post('/notifications/telegram', body).then(function () {
        el('tgToken').value = '';
        el('tgChat').value = '';
        toast('Kredensial Telegram tersimpan', 'ok');
        setMsg('tgMsg', 'Kredensial Telegram tersimpan', 'ok');
        return loadNotifications(true);
      });
    }, 'tgMsg');
  });
  el('btnTgClearToken').addEventListener('click', function () {
    confirmAction('Hapus token bot Telegram?', 'Token bot akan dikosongkan. Notifikasi Telegram dan SMS forward tidak akan berfungsi sampai token diisi lagi.', 'Hapus', true, function () {
      run('btnTgClearToken', 'Menghapus token…', function () {
        return post('/notifications/telegram', {botToken: ''}).then(function () {
          toast('Token bot dihapus', 'ok');
          return loadNotifications(true);
        });
      }, 'tgMsg');
    });
  });
  el('btnTgClearChat').addEventListener('click', function () {
    confirmAction('Hapus Chat ID Telegram?', 'Chat ID akan dikosongkan. Notifikasi Telegram dan SMS forward tidak akan berfungsi sampai Chat ID diisi lagi.', 'Hapus', true, function () {
      run('btnTgClearChat', 'Menghapus Chat ID…', function () {
        return post('/notifications/telegram', {chatId: ''}).then(function () {
          toast('Chat ID dihapus', 'ok');
          return loadNotifications(true);
        });
      }, 'tgMsg');
    });
  });
  el('btnNotifTest').addEventListener('click', function () {
    run('btnNotifTest', 'Mengirim tes notifikasi…', function () {
      return post('/notifications/test').then(function (res) {
        toast((res && res.message) || 'Tes notifikasi terkirim', 'ok');
        setMsg('tgMsg', (res && res.message) || 'Tes notifikasi terkirim', 'ok');
      });
    }, 'tgMsg');
  });
  el('btnNotifSave').addEventListener('click', function () {
    run('btnNotifSave', 'Menyimpan pengaturan notifikasi…', function () {
      var body = collectForm('notifForm', NOTIF_SCHEMA);
      return post('/config', body).then(function (res) {
        if (res && res.config) state.config = res.config;
        toast('Pengaturan notifikasi tersimpan', 'ok');
        setMsg('notifMsg', 'Tersimpan', 'ok');
        return loadNotifications(true);
      });
    }, 'notifMsg');
  });
}
</script>
"""

    private const val JS_TABS_D = """<script>
// ------------------------------------------------------------------- keamanan

function conflictKey(c, index) {
  if (c && c.id) return String(c.id);
  if (c && (c.kind || c.path)) return (c.kind || '') + ':' + (c.path || '');
  return String(index);
}
function conflictHtml(c, index, checked) {
  return '<label class="checkRow"><input type="checkbox" data-conflict-index="' + index + '"' + (checked ? ' checked' : '') + ' aria-label="Pilih konflik ' + esc(c.title || c.path) + '">' +
    '<div class="txt"><b>' + esc(c.title || c.path) + ' <span class="badge">' + esc(c.kind || '') + '</span>' +
    (c.risk ? ' <span class="badge warn">' + esc(c.risk) + '</span>' : '') + '</b>' +
    '<span>' + esc(c.detail || '') + '</span><span class="mono">' + esc(c.path || '') + '</span></div></label>';
}
function renderSecurityResult(sec, force) {
  var list = (sec && Array.isArray(sec.lastScan)) ? sec.lastScan : [];
  var sig = list.map(function (c, i) { return conflictKey(c, i); }).join('|');
  if (state.conflictSig !== sig) {
    state.conflictSig = sig;
    state.conflictChecked = {};
  }
  if (!state.conflictChecked) state.conflictChecked = {};
  var h = '';
  if (list.length) {
    h += '<div class="muted" style="margin-top:6px">' + list.length + ' konflik ditemukan — pilih yang akan dinonaktifkan.</div>';
    for (var i = 0; i < list.length; i++) {
      var key = conflictKey(list[i], i);
      h += conflictHtml(list[i], i, state.conflictChecked[key] !== false);
    }
  } else if (sec && sec.lastScanAt) {
    h = '<span class="muted">Tidak ada konflik yang terdeteksi.</span>';
  } else {
    h = '<span class="muted">Belum ada hasil. Tekan Cari Konflik atau Analisa dengan AI.</span>';
  }
  if (state.takeoverLines && state.takeoverLines.length) {
    h += '<div class="okBox" style="margin-top:10px"><b>Hasil pembersihan:</b><pre>' + esc(state.takeoverLines.join('\n')) + '</pre></div>';
  }
  setHtml('securityResult', h, force);
}
function renderSecurityInfo(sec, force) {
  var scan = sec.lastScan;
  var scanCount = Array.isArray(scan) ? scan.length : null;
  var aiDetail = (sec.aiBaseUrl || '') + (sec.aiModel ? (' · ' + sec.aiModel) : '') + ' · key ' + (sec.aiKeySet ? 'terisi' : 'kosong');
  var lastAiText = 'Belum ada';
  var lastAiDetail = '';
  if (sec.lastAiScan) {
    if (sec.lastAiScan.ok) {
      lastAiText = (sec.lastAiScan.conflicts || []).length + ' konflik';
    } else {
      lastAiText = 'Gagal';
      lastAiDetail = sec.lastAiScan.error || '';
    }
  }
  el('securityInfo').innerHTML = [
    kpiHtml('Blokir Panggilan', sec.rejectCalls ? 'Aktif' : 'Nonaktif', 'Cegah panggilan masuk menurunkan 4G'),
    kpiHtml('Konflik Terakhir', scanCount === null ? 'Belum discan' : (scanCount + ' konflik'), sec.lastScanAt ? fmtAgo(sec.lastScanAt) : ''),
    kpiHtml('Status AI', sec.aiConfigured ? 'Siap dipakai' : 'Belum diatur', aiDetail),
    kpiHtml('Analisa AI Terakhir', lastAiText, sec.lastAiScanAt ? fmtAgo(sec.lastAiScanAt) : lastAiDetail)
  ].join('');
  if (force || !state.rejectDirty) el('chkRejectCalls').checked = sec.rejectCalls === true;
  renderSecurityResult(sec, force);
}
function loadSecurity(force) {
  return Promise.all([api('/security'), ensureConfig(force || !state.aiFilled)]).then(function (arr) {
    var sec = arr[0];
    state.security = sec;
    renderSecurityInfo(sec, force);
    if (force || !state.aiFilled) {
      fillForm('aiForm', AI_SCHEMA, {
        aiBaseUrl: sec.aiBaseUrl || (state.config ? state.config.aiBaseUrl : ''),
        aiModel: sec.aiModel || (state.config ? state.config.aiModel : '')
      }, 'ai_');
      state.aiFilled = true;
    }
    return sec;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('secMsg', e.message, 'err');
  });
}
function bindSecurity() {
  el('chkRejectCalls').addEventListener('change', function () { state.rejectDirty = true; });
  el('securityResult').addEventListener('change', function (ev) {
    var cb = ev.target;
    if (!cb || !cb.getAttribute) return;
    var idx = cb.getAttribute('data-conflict-index');
    if (idx === null) return;
    var list = (state.security && Array.isArray(state.security.lastScan)) ? state.security.lastScan : [];
    var c = list[Number(idx)];
    if (!c) return;
    if (!state.conflictChecked) state.conflictChecked = {};
    state.conflictChecked[conflictKey(c, Number(idx))] = cb.checked;
  });
  el('btnRejectSave').addEventListener('click', function () {
    run('btnRejectSave', 'Menyimpan pengaturan panggilan…', function () {
      return post('/config', {rejectCalls: el('chkRejectCalls').checked}).then(function (res) {
        if (res && res.config) state.config = res.config;
        state.rejectDirty = false;
        toast('Pengaturan blokir panggilan tersimpan', 'ok');
        setMsg('secMsg', 'Tersimpan', 'ok');
        return loadSecurity(true);
      });
    }, 'secMsg');
  });
  el('btnSecScan').addEventListener('click', function () {
    confirmAction('Cari konflik lama?', 'Agent akan memindai script, modul Magisk, aplikasi, dan pengaturan lama yang bentrok (butuh root).', 'Cari', false, function () {
      state.takeoverLines = null;
      run('btnSecScan', 'Mencari konflik…', function () {
        return post('/security/scan').then(function (res) {
          toast(res.message || 'Pemindaian selesai', 'ok');
          return loadSecurity(true);
        });
      }, 'secMsg');
    });
  });
  el('btnSecTakeoverAll').addEventListener('click', function () {
    var list = (state.security && Array.isArray(state.security.lastScan)) ? state.security.lastScan : [];
    if (!list.length) { setMsg('secMsg', 'Cari konflik terlebih dahulu', 'err'); return; }
    confirmAction('Nonaktifkan ' + list.length + ' item yang bentrok?',
      'File dipindahkan ke folder cadangan, modul/aplikasi dinonaktifkan, dan pengaturan dikembalikan. Tindakan ini bisa dikembalikan manual dari folder cadangan.',
      'Nonaktifkan', true, function () {
        run('btnSecTakeoverAll', 'Menonaktifkan konflik…', function () {
          return post('/security/takeover', {all: true}).then(function (res) {
            state.takeoverLines = res.lines || [];
            toast(res.message || 'Pembersihan selesai', 'ok');
            return loadSecurity(true);
          });
        }, 'secMsg');
      });
  });
  el('btnSecTakeoverSelected').addEventListener('click', function () {
    var list = (state.security && Array.isArray(state.security.lastScan)) ? state.security.lastScan : [];
    var boxes = el('securityResult').querySelectorAll('input[data-conflict-index]');
    var items = [];
    for (var i = 0; i < boxes.length; i++) {
      if (!boxes[i].checked) continue;
      var idx = Number(boxes[i].getAttribute('data-conflict-index'));
      if (list[idx]) items.push(list[idx]);
    }
    if (!items.length) { setMsg('secMsg', 'Pilih minimal satu konflik', 'err'); return; }
    confirmAction('Nonaktifkan ' + items.length + ' item terpilih?',
      'File dipindahkan ke folder cadangan, modul/aplikasi dinonaktifkan, dan pengaturan dikembalikan.',
      'Nonaktifkan', true, function () {
        run('btnSecTakeoverSelected', 'Menonaktifkan konflik terpilih…', function () {
          return post('/security/takeover', {items: items}).then(function (res) {
            state.takeoverLines = res.lines || [];
            toast(res.message || 'Pembersihan selesai', 'ok');
            return loadSecurity(true);
          });
        }, 'secMsg');
      });
  });
  el('btnAiSave').addEventListener('click', function () {
    run('btnAiSave', 'Menyimpan kredensial AI…', function () {
      var body = collectForm('aiForm', AI_SCHEMA);
      if (!body.aiApiKey) delete body.aiApiKey;
      if (!body.aiBaseUrl && !body.aiModel && !body.aiApiKey) throw new Error('Isi alamat, model, atau kunci API AI');
      return post('/security/ai-config', body).then(function () {
        var keyInput = el('ai_aiApiKey');
        if (keyInput) keyInput.value = '';
        toast('Kredensial AI tersimpan', 'ok');
        setMsg('aiMsg', 'Tersimpan', 'ok');
        return loadSecurity(true);
      });
    }, 'aiMsg');
  });
  el('btnSecAiScan').addEventListener('click', function () {
    var sec = state.security || {};
    if (!sec.aiConfigured) { setMsg('aiMsg', 'Atur Alamat Layanan AI dan Model AI terlebih dahulu', 'err'); return; }
    confirmAction('Mulai analisa AI?',
      'Data perangkat (settings, isi script, modul, daftar package) akan dikirim ke layanan AI yang Anda atur. Proses bisa 10–40 detik dan butuh root.',
      'Analisa', false, function () {
        state.takeoverLines = null;
        run('btnSecAiScan', 'AI sedang menganalisa… (bisa 10–40 detik)', function () {
          return post('/security/ai-scan').then(function (res) {
            toast(res.message || 'Analisa AI selesai', 'ok');
            return res;
          });
        }, 'aiMsg').then(function () { loadSecurity(true); });
      });
  });
}

// -------------------------------------------------------------------- update

function renderUpdateInfo(u) {
  var latest = u.latest;
  var dl = {none: 'Belum ada', downloading: 'Mengunduh…', complete: 'Selesai — siap dipasang', failed: 'Gagal'}[u.downloadState] || u.downloadState;
  var updText = (u.updateAvailable && latest) ? ('Tersedia v' + latest.versionName) : 'Sudah terbaru';
  el('updateInfo').innerHTML = [
    kpiHtml('Versi Terpasang', 'v' + u.versionName, 'code ' + u.versionCode),
    kpiHtml('Pembaruan', updText, u.lastCheckAt ? ('dicek ' + fmtAgo(u.lastCheckAt)) : 'Belum dicek'),
    kpiHtml('Izin Pasang Aplikasi', u.unknownSourcesAllowed ? 'Diizinkan' : 'Belum diizinkan', 'Atur di HP bila perlu'),
    kpiHtml('Unduhan', dl, u.lastInstallMessage || u.lastCheckError || ''),
    kpiHtml('Alamat Pembaruan', u.updateUrl || 'Belum diatur', '')
  ].join('');
  var notes = el('updateNotes');
  if (latest && latest.notes) {
    notes.hidden = false;
    notes.textContent = latest.notes;
  } else {
    notes.hidden = true;
    notes.textContent = '';
  }
  var link = el('lnkRelease');
  var url = (latest && latest.apkUrl) ? latest.apkUrl : '';
  if (url && /^https?:\/\//i.test(url)) {
    link.href = url;
    link.hidden = false;
  } else {
    link.hidden = true;
    link.removeAttribute('href');
  }
  el('btnUpdateDownload').disabled = !(latest && u.updateAvailable);
  el('btnUpdateInstall').disabled = u.downloadState !== 'complete';
  if (u.lastInstallMessage) setMsg('updateMsg', u.lastInstallMessage, 'ok');
  else if (u.lastCheckError) setMsg('updateMsg', u.lastCheckError, 'err');
}
function loadUpdate(force) {
  return api('/update').then(function (u) {
    state.update = u;
    renderUpdateInfo(u);
    if (force || !state.updFilled) {
      el('updUrl').value = u.updateUrl || '';
      state.updFilled = true;
    }
    return u;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('updateMsg', e.message, 'err');
  });
}
function bindUpdate() {
  el('btnUpdateCheck').addEventListener('click', function () {
    run('btnUpdateCheck', 'Memeriksa pembaruan…', function () {
      return post('/update/check').then(function (res) {
        toast(res.message || 'Pemeriksaan selesai', 'ok');
        return res;
      });
    }, 'updateMsg').then(function () { loadUpdate(true); });
  });
  el('btnUpdateDownload').addEventListener('click', function () {
    confirmAction('Unduh pembaruan?', 'DownloadManager akan mengunduh APK ke penyimpanan aplikasi di HP. Setelah selesai, pasang lewat tombol Pasang Sekarang.', 'Unduh', false, function () {
      run('btnUpdateDownload', 'Memulai unduhan…', function () {
        return post('/update/download').then(function (res) {
          toast(res.message || 'Mengunduh pembaruan…', 'ok');
          return loadUpdate(true);
        });
      }, 'updateMsg');
    });
  });
  el('btnUpdateInstall').addEventListener('click', function () {
    confirmAction('Pasang pembaruan sekarang?', 'APK akan diverifikasi (paket, versi, sertifikat) lalu penginstel sistem Android dibuka di layar HP. Izin pasang aplikasi harus aktif.', 'Pasang', false, function () {
      run('btnUpdateInstall', 'Menyalin & memverifikasi APK…', function () {
        return post('/update/install').then(function (res) {
          toast(res.message || 'Penginstel aplikasi dibuka di HP', 'ok');
          return loadUpdate(true);
        });
      }, 'updateMsg');
    });
  });
  el('btnUpdateUrlSave').addEventListener('click', function () {
    run('btnUpdateUrlSave', 'Menyimpan alamat pembaruan…', function () {
      var url = el('updUrl').value.trim();
      if (url && !/^https?:\/\//i.test(url)) throw new Error('Alamat harus http:// atau https:// yang valid');
      return post('/config', {updateUrl: url}).then(function (res) {
        if (res && res.config) state.config = res.config;
        toast('Alamat pembaruan tersimpan', 'ok');
        return loadUpdate(true);
      });
    }, 'updateMsg');
  });
}

// --------------------------------------------------------------------- sistem

function renderSystemInfo(sys) {
  el('sysInfo').innerHTML = [
    kpiHtml('Versi', 'v' + sys.versionName, 'code ' + sys.versionCode),
    kpiHtml('Perangkat', sys.device || '—', 'Android ' + (sys.android || '?') + ' (API ' + (sys.sdk || '?') + ')'),
    kpiHtml('Akses Root', sys.rootAvailable ? 'Tersedia' : 'Tidak tersedia', ''),
    kpiHtml('LAN IP', sys.lanIp || '—', sys.dashboardUrl || ''),
    kpiHtml('Server API', sys.httpApiEnabled ? 'Aktif' : 'Nonaktif', 'Port ' + sys.httpApiPort),
    kpiHtml('Password API', sys.passwordSet ? 'Tersimpan' : 'Belum diatur', ''),
    kpiHtml('Mode Teknis', sys.techMode ? 'Aktif' : 'Nonaktif', ''),
    kpiHtml('Layanan', sys.serviceRunning ? 'Berjalan' : 'Berhenti', phaseLabel(sys.phase))
  ].join('');
  el('endpointsList').textContent = (sys.endpoints || []).join('\n');
}
function renderReadiness(d) {
  var r = d.readiness || {};
  var c = d.checks || {};
  var blockers = r.blockers || [];
  var html = '<div class="muted" style="margin-bottom:6px">' + esc(r.summary || 'Belum diperiksa') + '</div>';
  if (blockers.length) html += '<div class="warnBox">Perlu perhatian: ' + esc(blockers.join(', ')) + '</div>';
  function row(label, ok, detail) {
    return '<div class="checkRow"><span class="mark ' + (ok ? 'ok' : 'bad') + '">' + (ok ? 'OK' : '!') + '</span>' +
      '<div class="txt"><b>' + esc(label) + '</b><span>' + esc(detail || '') + '</span></div></div>';
  }
  html += row('Optimasi baterai', c.batteryOptimizationIgnored === true, c.batteryOptimizationIgnored === true ? 'Aktif (dikecualikan)' : 'Nonaktif — bisa dibatasi');
  var perms = c.runtimePermissions || {};
  var permDetail = Object.keys(perms).map(function (k) { return (perms[k] ? 'OK ' : 'BELUM ') + k.split('.').pop(); }).join(' · ');
  html += row('Izin aplikasi', c.runtimeAllGranted === true, (c.runtimeSummary || '') + ' · ' + permDetail);
  html += row('Izin sistem tulis', c.canWriteSettings === true && c.appopsWriteSettings === true, 'canWrite=' + c.canWriteSettings + ' · writeSecure=' + c.hasWriteSecurePermission + ' · appops=' + c.appopsWriteSettings);
  html += row('Launcher boot service.d', c.serviceLauncherInstalled === true, c.serviceLauncherInstalled === true ? 'Terpasang & executable' : 'Belum terpasang');
  html += row('Izin pasang aplikasi', c.unknownSourcesAllowed === true, c.unknownSourcesAllowed === true ? 'Diizinkan' : 'Belum diizinkan');
  html += row('Penghemat data', c.dataSaverRestricted !== true, c.dataSaverLabel || '');
  html += row('Akses root', d.rootAvailable === true, d.rootAvailable === true ? 'Tersedia' : 'Tidak tersedia');
  el('readinessBox').innerHTML = html;
}
function renderDoctorResult(d) {
  var last = d.lastResult;
  if (!last) {
    el('doctorResult').innerHTML = '<span class="muted">Belum ada hasil. Tekan Jalankan Pemeriksaan.</span>';
    return;
  }
  var checks = last.checks || [];
  var tech = state.config && state.config.techMode;
  var html = '<div class="muted">' + esc((last.summary && last.summary.summary) || '') + (last.ranAt ? (' · ' + fmtAgo(last.ranAt)) : '') + '</div>';
  checks.forEach(function (c) {
    var cls = c.optionalOff ? 'off' : (c.pass ? 'ok' : 'bad');
    var mark = c.optionalOff ? '–' : (c.pass ? 'OK' : '!');
    var detail = c.optionalOff ? 'Nonaktif (opsional)' : ((c.pass && !tech) ? 'Siap' : c.detail);
    html += '<div class="checkRow"><span class="mark ' + cls + '">' + mark + '</span>' +
      '<div class="txt"><b>' + esc(c.name) + '</b><span>' + esc(detail) + '</span></div></div>';
  });
  el('doctorResult').innerHTML = html;
}
function loadSystem(force) {
  return Promise.all([api('/system'), api('/doctor')]).then(function (arr) {
    var sys = arr[0], doc = arr[1];
    state.system = sys;
    state.doctor = doc;
    renderSystemInfo(sys);
    renderReadiness(doc);
    renderDoctorResult(doc);
    return sys;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('doctorMsg', e.message, 'err');
  });
}
function bindSystem() {
  el('btnDoctorRun').addEventListener('click', function () {
    run('btnDoctorRun', 'Memeriksa perangkat…', function () {
      return post('/doctor/run').then(function (res) {
        toast(res.message || 'Pemeriksaan selesai', 'ok');
        return res;
      });
    }, 'doctorMsg').then(function () { loadSystem(true); });
  });
  el('btnDoctorRefresh').addEventListener('click', function () {
    run('btnDoctorRefresh', 'Memuat kesiapan perangkat…', function () { return loadSystem(true); }, 'doctorMsg');
  });
  el('btnDoctorGrant').addEventListener('click', function () {
    confirmAction('Aktifkan izin via root?', 'Agent akan memberi izin runtime, WRITE_SECURE_SETTINGS, dan appops write_settings lewat root (Magisk).', 'Aktifkan', false, function () {
      run('btnDoctorGrant', 'Mengaktifkan izin via root…', function () {
        return post('/doctor/grant').then(function (res) {
          toast(res.message || 'Izin khusus diaktifkan', 'ok');
          return loadSystem(true);
        });
      }, 'doctorMsg');
    });
  });
  el('btnDoctorLauncher').addEventListener('click', function () {
    confirmAction('Pasang launcher boot?', 'Script /data/adb/service.d/01-modem-agent.sh akan dipasang agar Agent berjalan otomatis saat boot (butuh root).', 'Pasang', false, function () {
      run('btnDoctorLauncher', 'Memasang launcher boot…', function () {
        return post('/doctor/launcher').then(function (res) {
          toast(res.message || 'Launcher service.d terpasang', 'ok');
          return loadSystem(true);
        });
      }, 'doctorMsg');
    });
  });
}

// ------------------------------------------------------------------------ log

function parseRawLogLine(line) {
  var parts = String(line).split(' | ');
  if (parts.length >= 4) {
    var msg = parts.slice(3).join(' | ');
    var stamp = parts[0].trim();
    var time = stamp.length >= 19 ? stamp.substring(11, 19) : (stamp.length >= 8 ? stamp.substring(0, 8) : '');
    return {time: time, level: parts[1].trim(), tag: parts[2].trim(), message: msg, raw: line};
  }
  return {time: '', level: 'INFO', tag: '', message: line, raw: line};
}
function renderLogEntries(entries, rawMode) {
  var html = '';
  var shown = 0;
  for (var i = entries.length - 1; i >= 0; i--) {
    var e = entries[i];
    if (!rawMode && !e.friendly) continue;
    var msg = rawMode ? e.raw : e.friendly;
    var lvl = String(e.level || 'INFO').trim();
    html += '<div class="logEntry' + (rawMode ? ' raw' : '') + '"><span class="lt">' + esc(e.time || '') + '</span>' +
      '<span class="lv ' + esc(lvl) + '" aria-hidden="true"></span><span class="sr-only">' + esc(lvl) + '</span><span class="lm">' + esc(msg) + '</span></div>';
    shown++;
    if (shown >= 500) break;
  }
  el('logList').innerHTML = html || '<span class="muted">Belum ada aktivitas tercatat.</span>';
  el('logInfo').textContent = shown + ' baris ditampilkan · ' + (rawMode ? 'log mentah' : 'log humanis') + ' · diperbarui otomatis';
}
function loadLog(force) {
  var mode = el('logMode').value;
  var lines = el('logLines').value;
  state.logMode = mode;
  state.logLines = Number(lines);
  if (mode === 'raw') {
    return api('/log?lines=' + lines).then(function (data) {
      var arr = (data && data.log) || [];
      renderLogEntries(arr.map(parseRawLogLine), true);
    }).catch(function (e) {
      if (e && e.status !== 401) setMsg('logInfo', e.message, 'err');
    });
  }
  return api('/log/friendly?lines=' + lines).then(function (data) {
    renderLogEntries((data && data.entries) || [], false);
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('logInfo', e.message, 'err');
  });
}
function bindLog() {
  el('logMode').addEventListener('change', function () { loadLog(true); });
  el('logLines').addEventListener('change', function () { loadLog(true); });
  el('btnLogRefresh').addEventListener('click', function () {
    run('btnLogRefresh', 'Memuat log…', function () { return loadLog(true); }, 'logInfo');
  });
  el('btnLogExport').addEventListener('click', function () {
    run('btnLogExport', 'Mengekspor log…', function () {
      return apiText('/log/export?lines=' + el('logLines').value).then(function (txt) {
        downloadText('modemagent-log.txt', txt, 'text/plain');
        toast('Log diekspor', 'ok');
      });
    }, 'logInfo');
  });
}

// ------------------------------------------------------------------ pengaturan

function loadGeneral(force) {
  return ensureConfig(force).then(function (c) {
    if (force || !state.generalFilled) {
      fillForm('generalForm', GENERAL_SCHEMA, c, 'gn_');
      state.generalFilled = true;
    }
    if (!state.cfgDirty || !el('cfgJson').value) {
      el('cfgJson').value = JSON.stringify(c, null, 2);
      state.cfgDirty = false;
    }
    return c;
  }).catch(function (e) {
    if (e && e.status !== 401) setMsg('generalMsg', e.message, 'err');
  });
}
function apiChangeMessage(cur, next) {
  var oldEnabled = cur.httpApiEnabled !== false;
  var oldPort = cur.httpApiPort || 8080;
  var newEnabled = next.httpApiEnabled !== false;
  var newPort = next.httpApiPort || 8080;
  var parts = [];
  if (oldEnabled !== newEnabled) {
    parts.push(newEnabled ? 'Server API lokal akan diaktifkan.' : 'Server API lokal akan dinonaktifkan dan dashboard ini akan terputus.');
  }
  if (oldPort !== newPort) {
    parts.push('Port server API berubah dari ' + oldPort + ' ke ' + newPort + '; server akan restart di port baru. Setelah tersimpan, buka dashboard di http://<ip-modem>:' + newPort + '/.');
  }
  return parts.join('\n');
}
function confirmApiChange(next, proceed) {
  var cur = state.config || {};
  var msg = apiChangeMessage(cur, next);
  if (!msg) { proceed(); return; }
  confirmAction('Perubahan server API', msg, 'Simpan', false, proceed);
}
function bindGeneral() {
  el('cfgJson').addEventListener('input', function () { state.cfgDirty = true; });
  el('btnGeneralSave').addEventListener('click', function () {
    var body;
    try {
      body = collectForm('generalForm', GENERAL_SCHEMA);
    } catch (e) {
      setMsg('generalMsg', e.message, 'err');
      return;
    }
    function save() {
      run('btnGeneralSave', 'Menyimpan pengaturan…', function () {
        return post('/config', body).then(function (res) {
          if (res && res.config) state.config = res.config;
          toast('Pengaturan tersimpan', 'ok');
          setMsg('generalMsg', 'Tersimpan', 'ok');
          state.generalFilled = false;
          state.cfgDirty = false;
          return loadGeneral(true).then(function () { return loadStatus(); });
        });
      }, 'generalMsg');
    }
    confirmApiChange(body, save);
  });
  el('btnCfgExport').addEventListener('click', function () {
    run('btnCfgExport', 'Mengekspor konfigurasi…', function () {
      return apiText('/config/export').then(function (txt) {
        downloadText('modemagent-config.json', txt, 'application/json');
        toast('Konfigurasi diekspor (tanpa secret)', 'ok');
      });
    }, 'cfgMsg');
  });
  el('btnCfgImport').addEventListener('click', function () { el('cfgFile').click(); });
  el('cfgFile').addEventListener('change', function () {
    var f = this.files && this.files[0];
    this.value = '';
    if (!f) return;
    if (f.size > 262144) { setMsg('cfgMsg', 'File konfigurasi terlalu besar (maks 256 KB)', 'err'); return; }
    var reader = new FileReader();
    reader.onload = function () {
      var obj = null;
      try { obj = JSON.parse(String(reader.result)); } catch (e) {
        setMsg('cfgMsg', 'Format JSON tidak valid', 'err');
        return;
      }
      if (!obj || typeof obj !== 'object' || Array.isArray(obj)) { setMsg('cfgMsg', 'Format JSON tidak valid', 'err'); return; }
      var cur = state.config || {};
      var next = {
        httpApiEnabled: obj.httpApiEnabled !== undefined ? obj.httpApiEnabled : cur.httpApiEnabled,
        httpApiPort: obj.httpApiPort !== undefined ? obj.httpApiPort : cur.httpApiPort
      };
      var apiMsg = apiChangeMessage(cur, next);
      confirmAction('Impor konfigurasi?', 'Nilai akan digabung dengan konfigurasi saat ini. Hash password API tidak berubah; secret yang tidak ada di file tetap dipertahankan.' + (apiMsg ? '\n\n' + apiMsg : ''), 'Impor', false, function () {
        run('btnCfgImport', 'Mengimpor konfigurasi…', function () {
          return post('/config/import', obj).then(function (res) {
            if (res && res.config) state.config = res.config;
            state.generalFilled = false;
            state.cfgDirty = false;
            toast('Konfigurasi berhasil diimpor', 'ok');
            setMsg('cfgMsg', 'Konfigurasi berhasil diimpor', 'ok');
            return loadGeneral(true).then(function () { return loadStatus(); });
          });
        }, 'cfgMsg');
      });
    };
    reader.readAsText(f);
  });
  el('btnCfgReset').addEventListener('click', function () {
    var apiMsg = apiChangeMessage(state.config || {}, {httpApiEnabled: true, httpApiPort: 8080});
    confirmAction('Kembalikan ke pengaturan bawaan?',
      'Semua pengaturan fitur dikembalikan ke nilai awal. Password API saat ini dipertahankan (tidak direset lewat HTTP).' + (apiMsg ? '\n\n' + apiMsg : ''),
      'Kembalikan', true, function () {
        run('btnCfgReset', 'Mengembalikan konfigurasi…', function () {
          return post('/config/reset').then(function (res) {
            if (res && res.config) state.config = res.config;
            state.generalFilled = false;
            state.cfgDirty = false;
            state.netFilled = false;
            state.recoveryFilled = false;
            toast('Pengaturan dikembalikan ke nilai bawaan', 'ok');
            setMsg('cfgMsg', 'Pengaturan dikembalikan ke nilai bawaan', 'ok');
            return loadGeneral(true).then(function () { return loadStatus(); });
          });
        }, 'cfgMsg');
      });
  });
  el('btnCfgReload').addEventListener('click', function () {
    run('btnCfgReload', 'Memuat konfigurasi…', function () {
      return ensureConfig(true).then(function (c) {
        el('cfgJson').value = JSON.stringify(c, null, 2);
        state.cfgDirty = false;
        toast('Konfigurasi dimuat ke editor', 'ok');
      });
    }, 'cfgMsg');
  });
  el('btnJsonSave').addEventListener('click', function () {
    var obj;
    try { obj = JSON.parse(el('cfgJson').value); } catch (e) {
      setMsg('cfgMsg', 'Format JSON tidak valid', 'err');
      return;
    }
    if (!obj || typeof obj !== 'object' || Array.isArray(obj)) {
      setMsg('cfgMsg', 'Format JSON tidak valid', 'err');
      return;
    }
    var cur = state.config || {};
    var next = {
      httpApiEnabled: obj.httpApiEnabled !== undefined ? obj.httpApiEnabled : cur.httpApiEnabled,
      httpApiPort: obj.httpApiPort !== undefined ? obj.httpApiPort : cur.httpApiPort
    };
    confirmApiChange(next, function () {
      run('btnJsonSave', 'Menyimpan konfigurasi JSON…', function () {
        return post('/config', obj).then(function (res) {
          if (res && res.config) state.config = res.config;
          state.generalFilled = false;
          state.netFilled = false;
          state.recoveryFilled = false;
          state.cfgDirty = false;
          if (res && res.config) el('cfgJson').value = JSON.stringify(res.config, null, 2);
          toast('Konfigurasi JSON tersimpan', 'ok');
          setMsg('cfgMsg', 'Konfigurasi JSON tersimpan', 'ok');
          return loadStatus();
        });
      }, 'cfgMsg');
    });
  });
  el('btnJsonDefault').addEventListener('click', function () {
    run('btnJsonDefault', 'Memuat nilai bawaan…', function () {
      return api('/config/defaults').then(function (d) {
        el('cfgJson').value = JSON.stringify(d, null, 2);
        state.cfgDirty = true;
        toast('Nilai bawaan dimuat — tekan Simpan JSON', 'ok');
      });
    }, 'cfgMsg');
  });
}
</script>
"""

    private const val JS_TABS_E = """<script>
// ------------------------------------------------------------- home & jaringan

function doRefresh() {
  run(null, 'Mengantrekan pemulihan…', function () {
    return post('/refresh').then(function () {
      toast('Pemulihan koneksi dimasukkan ke antrean', 'ok');
      return loadStatus();
    });
  }, null);
}
function bindHome() {
  el('btnLogout').addEventListener('click', logout);
  el('presetsBox').addEventListener('click', handlePresetClick);
  el('btnTopRefresh').addEventListener('click', doRefresh);
  el('btnRefresh').addEventListener('click', doRefresh);
  el('btnProbe').addEventListener('click', function () {
    run('btnProbe', 'Menguji koneksi…', function () {
      return post('/probe').then(function (r) {
        var m = r.reachable ? ('Terhubung · ' + r.host + ' · ' + r.latencyMs + ' ms') : ('Gagal terhubung · ' + r.detail);
        setMsg('homeProbeResult', m, r.reachable ? 'ok' : 'err');
        toast(m, r.reachable ? 'ok' : 'err');
        return r;
      });
    }, 'homeProbeResult');
  });
  el('btnAirplaneTest').addEventListener('click', function () {
    confirmAction('Tes Auto Mode Pesawat?', 'Mode pesawat akan dinyalakan sebentar lalu dimatikan sebagai diagnostik (butuh root).', 'Mulai Tes', false, function () {
      run('btnAirplaneTest', 'Mengantrekan tes mode pesawat…', function () {
        return post('/airplane-test').then(function () {
          toast('Tes Auto Mode Pesawat dimasukkan ke antrean', 'ok');
        });
      }, null);
    });
  });
  el('btnReboot').addEventListener('click', function () {
    confirmAction('Reboot HP sekarang?', 'HP akan mulai ulang. Agent, pemulihan otomatis, dan dashboard akan berhenti sementara sampai HP menyala kembali.', 'Reboot', true, function () {
      run('btnReboot', 'Mengantrekan reboot…', function () {
        return post('/reboot').then(function () {
          toast('Reboot dimasukkan ke antrean', 'ok');
        });
      }, null);
    });
  });
  el('btnStartService').addEventListener('click', function () {
    run('btnStartService', 'Menjalankan agent…', function () {
      return post('/service/start').then(function () {
        toast('Agent dijalankan', 'ok');
        return loadStatus();
      });
    }, null);
  });
  el('btnStopService').addEventListener('click', function () {
    confirmAction('Hentikan Agent?', 'Pemulihan otomatis dan server API/dashboard akan berhenti sampai Agent dijalankan lagi dari APK atau setelah boot.', 'Hentikan', true, function () {
      run('btnStopService', 'Menghentikan agent…', function () {
        return post('/service/stop').then(function () {
          toast('Agent dihentikan', 'ok');
        });
      }, null);
    });
  });
  el('chkEnabled').addEventListener('change', function () {
    var box = this;
    var want = box.checked;
    function apply() {
      run(null, want ? 'Mengaktifkan agent…' : 'Menjeda agent…', function () {
        return post('/agent', {enabled: want}).then(function () {
          toast(want ? 'Agent diaktifkan' : 'Agent dijeda', 'ok');
          return loadStatus();
        });
      }, null).then(function () { loadStatus(); });
    }
    if (!want) {
      confirmAction('Jeda dan hentikan Agent?', 'Agent dan server API/dashboard akan berhenti sampai dijalankan lagi dari APK atau setelah boot. Konfigurasi tetap tersimpan.', 'Hentikan', false, apply, function () { box.checked = true; });
    } else {
      apply();
    }
  });
  el('btnRecoverySave').addEventListener('click', function () {
    run('btnRecoverySave', 'Menyimpan pemulihan…', function () {
      var body = collectForm('recoveryForm', RECOVERY_SCHEMA);
      return post('/config', body).then(function (res) {
        if (res && res.config) state.config = res.config;
        state.recoveryFilled = false;
        toast('Pengaturan pemulihan tersimpan', 'ok');
        setMsg('recoveryMsg', 'Pengaturan pemulihan tersimpan', 'ok');
        return loadStatus().then(function () { return loadRecovery(true); });
      });
    }, 'recoveryMsg');
  });
  el('btnRecoveryReload').addEventListener('click', function () {
    run('btnRecoveryReload', 'Memuat ulang pemulihan…', function () {
      state.recoveryFilled = false;
      return loadRecovery(true).then(function () { return loadStatus(); });
    }, 'recoveryMsg');
  });
}
function bindNetwork() {
  el('btnNetSave').addEventListener('click', function () {
    run('btnNetSave', 'Menyimpan pengaturan jaringan…', function () {
      var body = collectForm('netForm', NET_SCHEMA);
      return post('/config', body).then(function (res) {
        if (res && res.config) state.config = res.config;
        toast('Pengaturan jaringan tersimpan', 'ok');
        setMsg('netMsg', 'Tersimpan', 'ok');
        state.netFilled = false;
        return loadNetwork(true);
      });
    }, 'netMsg');
  });
  el('btnRatApply').addEventListener('click', function () {
    var sel = el('ratMode');
    var mode = Number(sel.value);
    var label = sel.options[sel.selectedIndex] ? sel.options[sel.selectedIndex].text : String(mode);
    if (!(mode >= 0 && mode <= 22)) { setMsg('ratMsg', 'Mode RAT tidak valid', 'err'); return; }
    confirmAction('Ubah mode jaringan?', 'Mode jaringan akan diubah ke "' + label + '" dan koneksi disambung ulang (butuh root).', 'Terapkan', false, function () {
      run('btnRatApply', 'Mengubah mode jaringan…', function () {
        return post('/band/rat', {mode: mode, reconnect: true}).then(function (res) {
          toast(res.message || 'Mode jaringan diubah', 'ok');
          setMsg('ratMsg', res.message || 'Mode jaringan diubah', 'ok');
          state.netFilled = false;
          return loadNetwork(true).then(function () { loadBand(false); loadStatus(); });
        });
      }, 'ratMsg');
    });
  });
  el('btnGuardApply').addEventListener('click', function () {
    confirmAction('Terapkan guard jaringan sekarang?', 'Agent akan menulis mode jaringan pilihan dan SIM data sesuai konfigurasi saat ini (butuh root).', 'Terapkan', false, function () {
      run('btnGuardApply', 'Menerapkan guard jaringan…', function () {
        return post('/network/apply').then(function (res) {
          var msg = (res.changes && res.changes.length) ? res.changes.join('; ') : 'Tidak ada perubahan';
          toast(msg, 'ok');
          setMsg('netMsg', msg, 'ok');
          return loadNetwork(false);
        });
      }, 'netMsg');
    });
  });
}

function initDash() {
  el('nav').setAttribute('role', 'tablist');
  var nb = document.querySelectorAll('#nav button[data-tab]');
  for (var i = 0; i < nb.length; i++) {
    var tab = nb[i].getAttribute('data-tab');
    nb[i].setAttribute('role', 'tab');
    nb[i].setAttribute('id', 'nav-' + tab);
    nb[i].setAttribute('aria-controls', 'tab-' + tab);
    nb[i].setAttribute('aria-selected', tab === state.tab ? 'true' : 'false');
    nb[i].tabIndex = tab === state.tab ? 0 : -1;
    nb[i].addEventListener('click', function () { switchTab(this.getAttribute('data-tab')); });
  }
  for (var p = 0; p < TABS.length; p++) {
    var panel = el('tab-' + TABS[p]);
    if (panel) {
      panel.setAttribute('role', 'tabpanel');
      panel.setAttribute('aria-labelledby', 'nav-' + TABS[p]);
      panel.setAttribute('tabindex', '-1');
    }
  }
  var msgs = document.querySelectorAll('.inlineMsg');
  for (var m = 0; m < msgs.length; m++) {
    if (!msgs[m].getAttribute('role')) {
      msgs[m].setAttribute('role', 'status');
      msgs[m].setAttribute('aria-live', 'polite');
    }
  }
  el('nav').addEventListener('keydown', function (ev) {
    var cur = document.activeElement;
    if (!cur || cur.getAttribute('role') !== 'tab') return;
    var idx = TABS.indexOf(cur.getAttribute('data-tab'));
    if (idx < 0) return;
    var next = -1;
    if (ev.key === 'ArrowRight' || ev.key === 'ArrowDown') next = (idx + 1) % TABS.length;
    else if (ev.key === 'ArrowLeft' || ev.key === 'ArrowUp') next = (idx - 1 + TABS.length) % TABS.length;
    else if (ev.key === 'Home') next = 0;
    else if (ev.key === 'End') next = TABS.length - 1;
    if (next < 0) return;
    ev.preventDefault();
    var b = el('nav-' + TABS[next]);
    if (b) {
      b.focus();
      switchTab(TABS[next]);
    }
  });
  bindHome();
  bindNetwork();
  bindApn();
  bindBand();
  bindTethering();
  bindAdb();
  bindPower();
  bindNotifications();
  bindSecurity();
  bindUpdate();
  bindSystem();
  bindLog();
  bindGeneral();
  window.addEventListener('hashchange', function () {
    var t = (location.hash || '#beranda').substring(1);
    if (t && t !== state.tab && TABS.indexOf(t) >= 0) switchTab(t);
  });
  document.addEventListener('visibilitychange', function () {
    if (!document.hidden && T && !state.pollTimer) startPolling();
  });
  if (T) startApp(); else showLogin();
}
initDash();
</script>
"""

    private const val PART_END = "</body></html>"
}
