package com.modemagent.net

import android.content.Context
import com.modemagent.core.AgentLog
import com.modemagent.core.AgentState
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.core.PasswordAuth
import com.modemagent.core.Stats
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Semaphore

/**
 * Tiny HTTP JSON API so the OpenWrt STB (or a PC on the USB subnet) can read the
 * agent status and trigger a refresh without ADB:
 *
 *   GET  /status   -> AgentState + public config + last 20 log lines
 *   POST /refresh  -> queue a manual refresh (202)
 *   GET  /config   -> config tanpa secret (auth)
 *   POST /config   -> merge + validate + save config (tanpa password hash)
 *   POST /password -> ubah password API (wajib password lama)
 *   GET  /log?lines=100
 *   GET  /health   -> {"ok":true} (no auth)
 *
 * Setiap route selain /health memerlukan password via header `X-Password` (password
 * lewat query tidak didukung agar tidak tercatat di URL/log/proxy).
 */
object HttpRouter {
    data class Req(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val body: String
    )

    data class Resp(val code: Int, val body: String, val contentType: String = "application/json; charset=utf-8")

    fun parse(raw: String): Req? {
        val idx = raw.indexOf("\r\n\r\n")
        val head = if (idx >= 0) raw.substring(0, idx) else raw
        val body = if (idx >= 0) raw.substring(idx + 4) else ""
        val lines = head.split("\r\n")
        if (lines.isEmpty()) return null
        val parts = lines[0].split(" ")
        if (parts.size < 2) return null
        val method = parts[0].uppercase()
        val target = parts[1]
        val qIdx = target.indexOf('?')
        val path = if (qIdx >= 0) target.substring(0, qIdx) else target
        val query = HashMap<String, String>()
        if (qIdx >= 0) {
            for (kv in target.substring(qIdx + 1).split('&')) {
                val eq = kv.indexOf('=')
                if (eq > 0) {
                    val k = decode(kv.substring(0, eq))
                    val v = decode(kv.substring(eq + 1))
                    query[k] = v
                }
            }
        }
        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val c = lines[i].indexOf(':')
            if (c > 0) headers[lines[i].substring(0, c).trim().lowercase()] = lines[i].substring(c + 1).trim()
        }
        return Req(method, path, query, headers, body)
    }

    private fun decode(s: String): String = try {
        URLDecoder.decode(s, "UTF-8")
    } catch (_: Throwable) {
        s
    }

    /** Verifikasi password terhadap hash tersimpan (constant-time di dalam PasswordAuth). */
    fun passwordMatches(expectedHash: String, provided: String): Boolean =
        PasswordAuth.verifyHash(expectedHash, provided)

    private const val PUBKEY_PATTERN =
        "^(ssh-(rsa|dss|ed25519)|ecdsa-sha2-nistp(256|384|521))\\s+[A-Za-z0-9+/=]{32,}\\s*[^\\r\\n]{0,120}$"
    private val pubkeyRegex = Regex(PUBKEY_PATTERN)

    fun isValidPubkey(line: String): Boolean {
        if (line.length < 40 || line.length > 2048) return false
        return pubkeyRegex.matches(line.trim())
    }

    fun route(
        req: Req,
        expectedPasswordHash: String,
        status: () -> JSONObject,
        config: () -> Config,
        onRefresh: () -> Unit,
        onSaveConfig: (Config) -> Config,
        logTail: (Int) -> List<String>,
        onAdbKey: (String) -> Boolean = { false },
        versionInfo: () -> JSONObject = { JSONObject() },
        statsInfo: () -> JSONObject = { JSONObject() },
        onReboot: () -> Boolean = { false },
        onAirplaneTest: () -> Boolean = { false },
        onApn: (String, JSONObject) -> Resp = { _, _ ->
            Resp(503, JSONObject().put("ok", false).put("error", "APN manager tidak tersedia").toString())
        },
        onBand: (String, JSONObject) -> Resp = { _, _ ->
            Resp(503, JSONObject().put("ok", false).put("error", "Band manager tidak tersedia").toString())
        }
    ): Resp {
        // The dashboard is a static HTML page; it asks the user for the password client-side.
        if (req.method == "GET" && (req.path == "/" || req.path == "/dashboard")) {
            return Resp(200, dashboardHtml(), "text/html; charset=utf-8")
        }
        if (req.path == "/health") return Resp(200, "{\"ok\":true}")
        val password = req.headers["x-password"] ?: ""
        if (!passwordMatches(expectedPasswordHash, password)) return Resp(401, err("unauthorized"))
        return when {
            req.method == "GET" && req.path == "/status" -> {
                val o = status()
                o.put("config", config().toPublicJson())
                val arr = JSONArray()
                for (l in logTail(20)) arr.put(l)
                o.put("log", arr)
                Resp(200, o.toString())
            }
            req.method == "POST" && req.path == "/refresh" -> {
                onRefresh()
                Resp(202, "{\"ok\":true,\"queued\":true}")
            }
            req.method == "GET" && req.path == "/config" -> Resp(200, config().toPublicJson().toString())
            req.method == "POST" && req.path == "/config" -> {
                try {
                    val body = JSONObject(req.body)
                    // Password hanya bisa diubah lewat POST /password (dengan konfirmasi password lama).
                    body.remove("httpApiPasswordHash")
                    val merged = Config.fromJson(body, config()).sanitized()
                    val errors = merged.validate()
                    if (errors.isNotEmpty()) {
                        Resp(400, err("invalid config: ${errors.joinToString("; ")}"))
                    } else {
                        val saved = onSaveConfig(merged)
                        Resp(200, JSONObject().put("ok", true).put("config", saved.toPublicJson()).toString())
                    }
                } catch (t: Throwable) {
                    Resp(400, err("invalid json: ${t.message}"))
                }
            }
            req.method == "POST" && req.path == "/password" -> {
                try {
                    val body = JSONObject(req.body)
                    val oldPassword = body.optString("oldPassword", "")
                    val newPassword = body.optString("newPassword", "")
                    if (!passwordMatches(expectedPasswordHash, oldPassword)) {
                        Resp(403, err("password lama salah"))
                    } else {
                        val invalid = PasswordAuth.validateNewPassword(newPassword)
                        when {
                            invalid != null -> Resp(400, err(invalid))
                            newPassword == oldPassword -> Resp(400, err("password baru tidak boleh sama dengan password lama"))
                            else -> {
                                onSaveConfig(config().copy(httpApiPasswordHash = PasswordAuth.createHash(newPassword)))
                                Resp(200, "{\"ok\":true}")
                            }
                        }
                    }
                } catch (t: Throwable) {
                    Resp(400, err("invalid json: ${t.message}"))
                }
            }
            req.method == "GET" && req.path == "/log" -> {
                val n = (req.query["lines"]?.toIntOrNull() ?: 100).coerceIn(1, 500)
                val arr = JSONArray()
                for (l in logTail(n)) arr.put(l)
                Resp(200, JSONObject().put("log", arr).toString())
            }
            req.method == "POST" && req.path == "/adbkey" -> {
                val key = req.body.trim()
                if (!isValidPubkey(key)) {
                    Resp(400, err("invalid adb public key"))
                } else if (onAdbKey(key)) {
                    Resp(200, "{\"ok\":true}")
                } else {
                    Resp(500, err("failed to install key"))
                }
            }
            req.method == "GET" && req.path == "/version" -> {
                val o = versionInfo()
                o.put("ok", true)
                Resp(200, o.toString())
            }
            req.method == "GET" && req.path == "/stats" -> Resp(200, statsInfo().toString())
            req.method == "POST" && req.path == "/reboot" -> {
                if (onReboot()) Resp(202, "{\"ok\":true,\"queued\":true}")
                else Resp(403, err("reboot tidak tersedia (butuh root)"))
            }
            req.method == "POST" && req.path == "/airplane-test" -> {
                if (onAirplaneTest()) Resp(202, "{\"ok\":true,\"queued\":true}")
                else Resp(403, err("airplane-test tidak tersedia (butuh root / sedang berjalan)"))
            }
            req.method == "GET" && req.path == "/apn" -> onApn("list", JSONObject())
            req.method == "POST" && req.path == "/apn/save" -> parseApnBody(req.body)?.let { onApn("save", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/apn/delete" -> parseApnBody(req.body)?.let { onApn("delete", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/apn/select" -> parseApnBody(req.body)?.let { onApn("select", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/apn/restore" -> {
                val body = if (req.body.isBlank()) JSONObject() else parseApnBody(req.body)
                if (body == null) Resp(400, err("invalid json")) else onApn("restore", body)
            }
            req.method == "GET" && req.path == "/band" -> onBand("info", JSONObject())
            req.method == "POST" && req.path == "/band/lock" -> parseApnBody(req.body)?.let { onBand("lock", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/band/rat" -> parseApnBody(req.body)?.let { onBand("rat", it) } ?: Resp(400, err("invalid json"))
            req.method == "POST" && req.path == "/band/reset" -> {
                val body = if (req.body.isBlank()) JSONObject() else parseApnBody(req.body)
                if (body == null) Resp(400, err("invalid json")) else onBand("reset", body)
            }
            req.path == "/status" || req.path == "/refresh" || req.path == "/config" || req.path == "/password" || req.path == "/log" ||
                req.path == "/adbkey" || req.path == "/version" || req.path == "/stats" ||
                req.path == "/reboot" || req.path == "/airplane-test" ||
                req.path == "/apn" || req.path == "/apn/save" || req.path == "/apn/delete" ||
                req.path == "/apn/select" || req.path == "/apn/restore" ||
                req.path == "/band" || req.path == "/band/lock" || req.path == "/band/rat" ||
                req.path == "/band/reset" -> Resp(405, err("method not allowed"))
            else -> Resp(404, err("not found"))
        }
    }

    private fun parseApnBody(text: String): JSONObject? {
        return try {
            JSONObject(text)
        } catch (_: Throwable) {
            null
        }
    }

    /** Self-contained status dashboard served at GET /. Password is entered client-side and kept in localStorage. */
    private fun dashboardHtml(): String = """<!doctype html>
<html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Modem Agent</title>
<style>
body{margin:0;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:#0d0f12;color:#f3f5f7;padding:16px}
.wrap{max-width:720px;margin:0 auto}h1{font-size:20px;margin:0 0 2px}.sub{color:#9aa4b2;font-size:12px;margin-bottom:14px}
.card{background:#161a1f;border:1px solid #2d343d;border-radius:16px;padding:14px;margin-bottom:12px}
.big{font-size:26px;font-weight:700}.muted{color:#9aa4b2;font-size:12px}
.row{display:grid;grid-template-columns:1fr 1fr;gap:10px}.stat{background:#1f252c;border-radius:12px;padding:10px;font-size:12px;color:#9aa4b2}
.stat b{display:block;font-size:16px;margin-top:2px;color:#f3f5f7}
input{width:100%;box-sizing:border-box;background:#1f252c;border:1px solid #2d343d;color:#f3f5f7;border-radius:10px;padding:10px;font-size:13px;margin-top:6px}
button{background:#2f7df6;color:#ffffff;border:0;border-radius:12px;padding:11px 14px;font-weight:700;font-size:13px;cursor:pointer;margin-right:8px;margin-top:8px}
button.sec{background:#1f252c;color:#f3f5f7;border:1px solid #2d343d}
pre{white-space:pre-wrap;font-size:12px;color:#9aa4b2;margin:8px 0 0;max-height:260px;overflow:auto}
.apn{display:flex;justify-content:space-between;align-items:center;gap:8px;background:#1f252c;border-radius:10px;padding:8px;margin-top:6px;font-size:12px}
#dot{width:14px;height:14px;border-radius:50%;background:#fbbf24;display:inline-block}
</style></head><body><div class="wrap">
<h1>Modem Agent</h1><div class="sub" id="ver">—</div>
<div class="card"><div style="display:flex;align-items:center;gap:10px"><span id="dot"></span><div class="big" id="net">Memuat…</div></div><div class="muted" id="sub">—</div></div>
<div class="card"><div class="row" id="stats"></div></div>
<div class="card"><b style="font-size:13px">Aksi</b><br>
<button onclick="post('refresh')">Pulihkan Koneksi</button>
<button class="sec" onclick="post('airplane-test')">Tes Auto Mode Pesawat</button>
<button class="sec" onclick="post('reboot')">Reboot</button></div>
<div class="card"><b style="font-size:13px">APN</b><div class="muted" id="apnin" style="margin-top:6px">—</div><div id="apnlist"></div></div>
<div class="card"><b style="font-size:13px">Jaringan &amp; Band</b><div class="muted" id="bandin" style="margin-top:6px">—</div><div id="bandbtns"></div></div>
<div class="card"><b style="font-size:13px">Password API</b><input id="pwd" type="password" placeholder="Password API (default 123456)" onchange="savePwd()"><div class="muted">Default: 123456 · reset hanya dari APK Android</div><pre id="msg"></pre></div>
<div class="card"><b style="font-size:13px">Ubah Password API</b>
<input id="pwdOld" type="password" placeholder="Password lama">
<input id="pwdNew" type="password" placeholder="Password baru (min 6 karakter)">
<input id="pwdConfirm" type="password" placeholder="Konfirmasi password baru">
<button onclick="changePwd()">Ubah Password</button><div class="muted" id="pwdMsg" style="margin-top:6px"></div></div>
<div class="card"><b style="font-size:13px">Aktivitas (20 terakhir)</b><pre id="log">—</pre></div>
</div><script>
var T=localStorage.getItem('modemagent_password')||'';
try{localStorage.removeItem('modemagent_token');}catch(e){}
var tick=0;
function savePwd(){T=document.getElementById('pwd').value;localStorage.setItem('modemagent_password',T);tick=0;loadVersion();load();}
function api(path,opt){var o=opt||{};o.headers=o.headers||{};o.headers['X-Password']=T;return fetch(path,o).then(function(r){if(r.status===401)throw new Error('Password salah / unauthorized');return r.json();});}
function changePwd(){
 var o=document.getElementById('pwdOld').value,n=document.getElementById('pwdNew').value,c=document.getElementById('pwdConfirm').value,m=document.getElementById('pwdMsg');
 m.textContent='';
 if(n.length<6){m.textContent='Password baru minimal 6 karakter';return;}
 if(n!==c){m.textContent='Konfirmasi password tidak sama';return;}
 fetch('/password',{method:'POST',headers:{'X-Password':o,'Content-Type':'application/json'},body:JSON.stringify({oldPassword:o,newPassword:n})})
  .then(function(r){return r.json().then(function(j){return {status:r.status,j:j};});})
  .then(function(x){
   if(x.j&&x.j.ok){T=n;localStorage.setItem('modemagent_password',T);document.getElementById('pwd').value=T;document.getElementById('pwdOld').value='';document.getElementById('pwdNew').value='';document.getElementById('pwdConfirm').value='';m.textContent='Password berhasil diubah';tick=0;loadVersion();load();}
   else{m.textContent=(x.j&&x.j.error)||('Gagal ('+x.status+')');}
  }).catch(function(e){m.textContent='Gagal: '+e;});
}
function post(p){
 if(p==='reboot'&&!confirm('Reboot HP sekarang?'))return;
 api('/'+p,{method:'POST'}).then(function(r){show(JSON.stringify(r));}).catch(function(e){show('ERR '+e);});
}
function show(t){document.getElementById('msg').textContent=t;}
function esc(s){return String(s==null?'':s).replace(/[&<>"']/g,function(c){return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c];});}
function selectApn(id){
 if(!confirm('Pilih APN ini dan terapkan ulang koneksi?'))return;
 api('/apn/select',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({id:id,apply:true})}).then(function(r){show(JSON.stringify(r));load();}).catch(function(e){show('ERR '+e);});
}
function setBand(mode){
 var path=mode==='reset'?'/band/reset':'/band/rat';
 var body=mode==='reset'?{reconnect:true}:{mode:mode,reconnect:true};
 api(path,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)}).then(function(r){show(JSON.stringify(r));load();}).catch(function(e){show('ERR '+e);});
}
function loadVersion(){
 api('/version').then(function(v){document.getElementById('ver').textContent='v'+v.versionName+' (code '+v.versionCode+')';}).catch(function(){});
}
function loadApn(){
 api('/apn').then(function(a){
  var info=document.getElementById('apnin'),box=document.getElementById('apnlist');
  if(!a||a.ok===false){info.textContent=(a&&a.error)||'tidak tersedia';box.innerHTML='';return;}
  var pref=a.preferred&&a.preferred.name?a.preferred.name:'—';
  info.textContent=(a.operator||'-')+' · '+(a.numeric||'-')+' · preferred: '+pref+' · '+((a.apns||[]).length)+' APN';
  var h='',list=a.apns||[];
  for(var i=0;i<list.length;i++){
   var p=list[i],mark=p.preferred?' ★':(p.current?' ●':'');
   h+='<div class="apn"><span>'+esc(p.name)+' <span class="muted">'+esc(p.apn)+' · '+esc(p.type||'')+'</span>'+mark+'</span>'+(p.id>0?'<button class="sec" style="margin:0;padding:6px 10px;font-size:11px" onclick="selectApn('+p.id+')">Pilih</button>':'')+'</div>';
  }
  box.innerHTML=h;
 }).catch(function(){});
}
function loadBand(){
 api('/band').then(function(b){
  var info=document.getElementById('bandin'),box=document.getElementById('bandbtns');
  if(!b||b.ok===false){info.textContent=(b&&b.error)||'tidak tersedia';box.innerHTML='';return;}
  var lock=b.lockEnabled?('lock '+(b.lockBands||[]).map(function(x){return 'B'+x;}).join('+')+' ['+(b.lockState||'-')+']'):'lock off';
  info.textContent=(b.networkType||'-')+' · band '+(b.servingBand||'-')+' · EARFCN '+(b.earfcn||'-')+' · '+lock+' · '+(b.backendLabel||'-');
  var h='',ro=b.ratOptions||[];
  for(var i=0;i<ro.length;i++){h+='<button class="sec" style="margin:4px 4px 0 0;padding:6px 10px;font-size:11px" onclick="setBand('+ro[i].mode+')">'+esc(ro[i].label)+'</button>';}
  h+='<button class="sec" style="margin:4px 4px 0 0;padding:6px 10px;font-size:11px" onclick="setBand(\'reset\')">Reset band</button>';
  box.innerHTML=h;
 }).catch(function(){});
}
function load(){
 if(!T)return;
 api('/status').then(function(s){
  var n=document.getElementById('net'),d=document.getElementById('dot'),sub=document.getElementById('sub');
  if(!s.serviceRunning){n.textContent='Agent berhenti';d.style.background='#fbbf24';sub.textContent='phase '+s.phase;}
  else if(s.internetOk===true){n.textContent='Terhubung';d.style.background='#22c55e';sub.textContent=(s.lastProbeHost||'')+' · '+s.lastProbeLatencyMs+' ms · '+(s.networkType||'')+' · '+(s.operator||'');}
  else if(s.internetOk===false){n.textContent='Terputus';d.style.background='#f87171';sub.textContent='gagal '+s.consecutiveFailures+' · '+s.lastProbeDetail;}
  else{n.textContent='Menunggu…';d.style.background='#fbbf24';sub.textContent='';}
  var st=s.stats||{};
  var rows=[['Sharing USB',s.tetheringOn===true?'Aktif':(s.tetheringOn===false?'Mati':'—')],['Baterai',(s.batteryPct>=0?s.batteryPct+'%':'—')],['ADB',(s.adbEnabled===true&&s.adbdRunning===true)?'OK':'—'],['IP',s.mobileIp||'—'],['Pemulihan',(st.refreshTotal||0)+'x (OK '+(st.refreshOk||0)+')'],['Internet Putus',(st.outageTotal||0)+'x']];
  var html='';for(var i=0;i<rows.length;i++){html+='<div class="stat">'+esc(rows[i][0])+'<b>'+esc(rows[i][1])+'</b></div>';}
  document.getElementById('stats').innerHTML=html;
  document.getElementById('log').textContent=(s.log||[]).slice(-20).join('\n');
 }).catch(function(e){document.getElementById('sub').textContent='Gagal: '+e;});
 if(tick%3===0){loadApn();loadBand();}
 tick++;
}
document.getElementById('pwd').value=T;if(T){loadVersion();load();}setInterval(load,5000);
</script></body></html>"""

    private fun err(msg: String): String =
        JSONObject().put("ok", false).put("error", msg).toString()
}

class HttpApi(
    private val context: Context,
    private val onRefresh: () -> Unit,
    private val onAdbKey: (String) -> Boolean = { false },
    private val onReboot: () -> Boolean = { false },
    private val onAirplaneTest: () -> Boolean = { false },
    private val versionInfo: () -> JSONObject = { JSONObject() },
    private val statsInfo: () -> JSONObject = { JSONObject() },
    private val onApn: ((String, JSONObject) -> HttpRouter.Resp)? = null,
    private val onBand: ((String, JSONObject) -> HttpRouter.Resp)? = null,
    private val headerTimeoutMs: Int = 10_000,
    maxClients: Int = 8,
    rateLimitPerMinute: Int = 240,
    rateLimitWindowMs: Long = 60_000L
) {
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var thread: Thread? = null
    @Volatile private var running = false
    private val clientSlots = Semaphore(maxClients.coerceAtLeast(1))
    private val rateLimiter = IpRateLimiter(rateLimitPerMinute, rateLimitWindowMs)

    fun isRunning(): Boolean = running

    fun start(port: Int): Boolean {
        stop()
        return try {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress("0.0.0.0", port), 8)
            serverSocket = ss
            running = true
            val t = Thread { acceptLoop(ss) }
            t.isDaemon = true
            t.start()
            thread = t
            AgentLog.i("HTTP", "listening 0.0.0.0:$port")
            true
        } catch (t: Throwable) {
            AgentLog.w("HTTP", "bind port $port gagal: ${t.message}")
            false
        }
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (_: Throwable) {
        }
        serverSocket = null
        thread = null
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running) {
            try {
                val c = ss.accept()
                if (!clientSlots.tryAcquire()) {
                    try {
                        c.close()
                    } catch (_: Throwable) {
                    }
                    continue
                }
                val worker = Thread {
                    try {
                        handleClient(c)
                    } finally {
                        clientSlots.release()
                    }
                }
                worker.isDaemon = true
                try {
                    c.soTimeout = headerTimeoutMs.coerceIn(100, 60_000)
                    worker.start()
                } catch (t: Throwable) {
                    clientSlots.release()
                    try {
                        c.close()
                    } catch (_: Throwable) {
                    }
                    throw t
                }
            } catch (t: Throwable) {
                if (running) AgentLog.w("HTTP", "accept: ${t.message}")
            }
        }
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            try {
                val input = sock.getInputStream()
                val out = sock.getOutputStream()
                val ip = try {
                    sock.inetAddress?.hostAddress ?: "unknown"
                } catch (_: Throwable) {
                    "unknown"
                }
                if (!rateLimiter.allow(ip)) {
                    writeResponse(out, 429, "{\"ok\":false,\"error\":\"rate limit\"}")
                    return
                }
                val timeoutMs = headerTimeoutMs.coerceIn(100, 60_000).toLong()
                val headerDeadline = System.nanoTime() + timeoutMs * 1_000_000L
                val raw = readRaw(input, MAX_HEADER, headerDeadline)
                val sep = findHeaderEnd(raw)
                if (sep < 0) {
                    writeResponse(out, 400, "{\"ok\":false,\"error\":\"bad request\"}")
                    return
                }
                val headStr = String(raw, 0, sep, Charsets.ISO_8859_1)
                val already = raw.copyOfRange(sep + 4, raw.size)
                val probeReq = HttpRouter.parse(headStr + "\r\n\r\n")
                if (probeReq == null) {
                    writeResponse(out, 400, "{\"ok\":false,\"error\":\"bad request\"}")
                    return
                }
                val len = probeReq.headers["content-length"]?.toIntOrNull() ?: 0
                if (len < 0 || len > MAX_BODY) {
                    writeResponse(out, 413, "{\"ok\":false,\"error\":\"body too large\"}")
                    return
                }
                val bodyBytes = ByteArray(len)
                val fromAlready = minOf(already.size, bodyBytes.size)
                if (fromAlready > 0) System.arraycopy(already, 0, bodyBytes, 0, fromAlready)
                var read = fromAlready
                val bodyDeadline = System.nanoTime() + timeoutMs * 1_000_000L
                while (read < bodyBytes.size) {
                    if (System.nanoTime() > bodyDeadline) {
                        writeResponse(out, 400, "{\"ok\":false,\"error\":\"body timeout\"}")
                        return
                    }
                    val n = input.read(bodyBytes, read, bodyBytes.size - read)
                    if (n < 0) break
                    read += n
                }
                if (read < bodyBytes.size) {
                    writeResponse(out, 400, "{\"ok\":false,\"error\":\"incomplete body\"}")
                    return
                }
                val req = HttpRouter.parse(headStr + "\r\n\r\n" + String(bodyBytes, 0, read, Charsets.UTF_8))
                if (req == null) {
                    writeResponse(out, 400, "{\"ok\":false,\"error\":\"bad request\"}")
                    return
                }
                val resp = HttpRouter.route(
                    req = req,
                    expectedPasswordHash = ConfigStore.get().httpApiPasswordHash,
                    status = { AgentState.snapshot().put("stats", Stats.snapshot()) },
                    config = { ConfigStore.get() },
                    onRefresh = { onRefresh() },
                    onSaveConfig = { ConfigStore.update(it) },
                    logTail = { n -> AgentLog.tail(n) },
                    onAdbKey = { key -> onAdbKey(key) },
                    versionInfo = { versionInfo() },
                    statsInfo = { statsInfo() },
                    onReboot = { onReboot() },
                    onAirplaneTest = { onAirplaneTest() },
                    onApn = { action, body ->
                        onApn?.invoke(action, body)
                            ?: HttpRouter.Resp(
                                503,
                                JSONObject().put("ok", false).put("error", "APN manager tidak tersedia").toString()
                            )
                    },
                    onBand = { action, body ->
                        onBand?.invoke(action, body)
                            ?: HttpRouter.Resp(
                                503,
                                JSONObject().put("ok", false).put("error", "Band manager tidak tersedia").toString()
                            )
                    }
                )
                writeResponse(out, resp.code, resp.body, resp.contentType)
            } catch (t: Throwable) {
                AgentLog.w("HTTP", "client error: ${t.message}")
            }
        }
    }

    private fun readRaw(input: InputStream, max: Int, deadlineNanos: Long): ByteArray {
        val buf = ByteArrayOutputStream()
        var last4 = 0
        while (buf.size() < max) {
            if (System.nanoTime() > deadlineNanos) break
            val b = input.read()
            if (b < 0) break
            buf.write(b)
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break
        }
        return buf.toByteArray()
    }

    private fun findHeaderEnd(b: ByteArray): Int {
        for (i in 0..b.size - 4) {
            if (b[i] == 13.toByte() && b[i + 1] == 10.toByte() && b[i + 2] == 13.toByte() && b[i + 3] == 10.toByte()) return i
        }
        return -1
    }

    private fun writeResponse(out: OutputStream, code: Int, body: String, contentType: String = "application/json; charset=utf-8") {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val status = when (code) {
            200 -> "OK"
            202 -> "Accepted"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            413 -> "Payload Too Large"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val head = "HTTP/1.1 $code $status\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        try {
            out.write(head.toByteArray(Charsets.US_ASCII))
            out.write(bytes)
            out.flush()
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val MAX_BODY = 8 * 1024
        private const val MAX_HEADER = 16 * 1024
    }
}
