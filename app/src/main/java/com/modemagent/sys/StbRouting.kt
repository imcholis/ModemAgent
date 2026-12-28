package com.modemagent.sys

import android.content.Context
import android.os.Process
import com.modemagent.core.AgentLog
import java.util.Locale

/**
 * Per-app policy routing lewat STB OpenWRT (USB tethering).
 *
 * Aturan yang dipasang:
 *  - table 100: route subnet tethering + default via IP STB yang terdeteksi dari neighbor/ARP.
 *  - rule: `uidrange <uid>-<uid> lookup 100 pref 12000`.
 *
 * Priority 12000 (bukan 21000): di LineageOS 14.1 / Android 7.1.2 netd menandai socket
 * aplikasi dengan fwmark jaringan seluler (mis. 0x10064) dan rule fwmark netd berada di
 * priority 13000/19000. Rule uidrange di 21000 selalu didahului rule fwmark itu sehingga
 * tidak pernah match; 12000 bebas dan dievaluasi sebelum 13000 (terverifikasi di J2 Prime
 * 2026-12-26). Priority 21000 tetap dibersihkan untuk kompatibilitas sisa uji manual.
 *
 * Tidak mengubah table main/default Android: UID lain tetap memakai jalur normal. Bila
 * table 100 dipakai rule milik UID lain, enable/cleanup menolak/flush dilewati agar rule
 * tersebut tidak rusak. Semua perintah lewat `su` (Shell.run root) dengan argumen di-quote;
 * parser dipisahkan sebagai fungsi murni agar bisa di-unit-test tanpa device.
 */
object StbRouting {
    const val TABLE = 100
    const val PREF = 12000
    internal const val LEGACY_PREF = 21000
    private const val TAG = "STBROUTE"
    private const val TIMEOUT_MS = 6_000L
    private const val TETHERING_IP_PREFIX = "192.168.42."
    private val PEER_STATE_ORDER = listOf("REACHABLE", "DELAY", "PROBE", "STALE")
    private val NEIGHBOR_STATES = setOf(
        "REACHABLE", "STALE", "DELAY", "PROBE", "INCOMPLETE", "FAILED", "PERMANENT", "NOARP"
    )

    /** Hasil deteksi antarmuka tethering + peer STB (semua dinamis, tanpa hardcode IP peer). */
    data class Detection(
        val iface: String,
        val localIp: String,
        val prefixLen: Int,
        val subnet: String,
        val peerIp: String
    )

    data class IfaceAddr(val iface: String, val ip: String, val prefixLen: Int)

    data class Neighbor(val ip: String, val state: String)

    /** Satu baris `ip rule show` yang relevan (uidrange + lookup table numerik). */
    data class Rule(val pref: Int, val uidRange: String, val table: Int?)

    /** Satu baris `ip route show table 100`. */
    data class Route(val dst: String, val via: String, val dev: String)

    data class Status(
        val active: Boolean,
        val peerIp: String,
        val iface: String,
        val uid: Int,
        val table: Int,
        val pref: Int,
        val error: String = ""
    )

    data class Result(val ok: Boolean, val status: Status, val error: String = "")

    /** Hasil deteksi internal: membedakan command gagal (transient) dari STB memang tidak ada. */
    internal data class DetectOutcome(
        val detection: Detection?,
        val error: String = "",
        val commandError: Boolean = false
    )

    // ------------------------------------------------------------------ pure parsers

    internal fun parseIpv4(ip: String): Long? {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return null
        var v = 0L
        for (p in parts) {
            if (p.isEmpty() || p.length > 3 || !p.all { it.isDigit() }) return null
            val n = p.toIntOrNull() ?: return null
            if (n !in 0..255) return null
            v = (v shl 8) or n.toLong()
        }
        return v
    }

    internal fun isValidIpv4(ip: String): Boolean = parseIpv4(ip) != null

    internal fun isValidCidr(dst: String): Boolean {
        val slash = dst.indexOf('/')
        if (slash <= 0 || slash == dst.length - 1) return false
        val ip = dst.substring(0, slash)
        val len = dst.substring(slash + 1).toIntOrNull() ?: return false
        return isValidIpv4(ip) && len in 0..32
    }

    private fun maskFor(prefixLen: Int): Long =
        if (prefixLen == 0) 0L else (0xFFFFFFFFL shl (32 - prefixLen)) and 0xFFFFFFFFL

    private fun longToIpv4(v: Long): String =
        "${(v shr 24) and 0xFF}.${(v shr 16) and 0xFF}.${(v shr 8) and 0xFF}.${v and 0xFF}"

    /** Network address `a.b.c.d/len` untuk [ip]/[prefixLen], atau null bila input tidak valid. */
    internal fun subnetOf(ip: String, prefixLen: Int): String? {
        if (prefixLen !in 0..32) return null
        val v = parseIpv4(ip) ?: return null
        val net = v and maskFor(prefixLen)
        return "${longToIpv4(net)}/$prefixLen"
    }

    internal fun inSubnet(ip: String, subnet: String): Boolean {
        val slash = subnet.indexOf('/')
        if (slash <= 0) return false
        val base = subnet.substring(0, slash)
        val len = subnet.substring(slash + 1).toIntOrNull() ?: return false
        if (len !in 0..32) return false
        val v = parseIpv4(ip) ?: return false
        val b = parseIpv4(base) ?: return false
        val mask = maskFor(len)
        return (v and mask) == (b and mask)
    }

    private val ADDR_LINE = Regex(
        "^\\s*\\d+:\\s+([^\\s:@]+)(?:@\\S+)?\\s+inet\\s+(\\d{1,3}(?:\\.\\d{1,3}){3})/(\\d{1,2})\\b.*$"
    )

    /** Parse `ip -o -4 addr show`. Baris noise/non-IPv4 diabaikan. */
    internal fun parseAddrs(text: String): List<IfaceAddr> {
        val out = ArrayList<IfaceAddr>()
        for (raw in text.lineSequence()) {
            val m = ADDR_LINE.matchEntire(raw.trimEnd()) ?: continue
            val iface = m.groupValues[1]
            val ip = m.groupValues[2]
            val len = m.groupValues[3].toIntOrNull() ?: continue
            if (!isValidIpv4(ip) || len !in 0..32) continue
            out.add(IfaceAddr(iface, ip, len))
        }
        return out
    }

    /** Utamakan rndis0/rndis*, lalu interface USB lain yang punya IPv4 di subnet tethering Android. */
    internal fun chooseTetheringAddr(addrs: List<IfaceAddr>): IfaceAddr? {
        addrs.firstOrNull { it.iface == "rndis0" }?.let { return it }
        addrs.firstOrNull { it.iface.startsWith("rndis") }?.let { return it }
        return addrs.firstOrNull { it.ip.startsWith(TETHERING_IP_PREFIX) && !isNonTetherName(it.iface) }
    }

    /** Hindari memilih Wi-Fi/loopback/seluler sebagai fallback tethering walau kebetulan satu subnet. */
    private fun isNonTetherName(name: String): Boolean =
        name.startsWith("wlan") || name.startsWith("wifi") || name.startsWith("lo") ||
            name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("pdp")

    /** Parse `ip neigh show`: setiap baris bernama state neighbor yang dikenal. */
    internal fun parseNeighbors(text: String): List<Neighbor> {
        val out = ArrayList<Neighbor>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val tok = line.split(Regex("\\s+"))
            if (tok.size < 2) continue
            val ip = tok[0]
            if (!isValidIpv4(ip)) continue
            val state = tok.last().uppercase(Locale.US)
            if (state !in NEIGHBOR_STATES) continue
            out.add(Neighbor(ip, state))
        }
        return out
    }

    /**
     * Pilih peer STB dari daftar neighbor: state valid, di subnet yang sama, bukan IP sendiri.
     * REACHABLE diutamakan, lalu DELAY/PROBE, terakhir STALE. INCOMPLETE/FAILED diabaikan.
     */
    internal fun pickPeer(neighbors: List<Neighbor>, subnet: String, selfIp: String): String? {
        for (want in PEER_STATE_ORDER) {
            for (n in neighbors) {
                if (n.state != want) continue
                if (n.ip == selfIp) continue
                if (!inSubnet(n.ip, subnet)) continue
                return n.ip
            }
        }
        return null
    }

    /** Parse fallback `/proc/net/arp`; hanya entri lengkap (flag 0x2) di iface/subnet yang sama. */
    internal fun parseArp(text: String, iface: String, subnet: String, selfIp: String): String? {
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("IP address")) continue
            val tok = line.split(Regex("\\s+"))
            if (tok.size < 6) continue
            val ip = tok[0]
            if (!isValidIpv4(ip) || ip == selfIp) continue
            val flags = tok[2].removePrefix("0x").removePrefix("0X").toIntOrNull(16) ?: continue
            if (flags and 0x2 == 0) continue
            if (tok.last() != iface) continue
            if (!inSubnet(ip, subnet)) continue
            return ip
        }
        return null
    }

    /** Parse `ip rule show` menjadi daftar [Rule] (pref, uidrange, lookup numerik). */
    internal fun parseRules(text: String): List<Rule> {
        val out = ArrayList<Rule>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            val m = Regex("^(\\d+):\\s+(.*)$").matchEntire(line) ?: continue
            val pref = m.groupValues[1].toIntOrNull() ?: continue
            val tok = m.groupValues[2].trim().split(Regex("\\s+"))
            var uidRange = ""
            var table: Int? = null
            var i = 0
            while (i < tok.size) {
                when (tok[i]) {
                    "uidrange" -> if (i + 1 < tok.size) uidRange = tok[i + 1]
                    "lookup" -> if (i + 1 < tok.size) table = tok[i + 1].toIntOrNull()
                }
                i++
            }
            out.add(Rule(pref, uidRange, table))
        }
        return out
    }

    internal fun matchingRules(rules: List<Rule>, uid: Int, table: Int): List<Rule> =
        rules.filter { it.uidRange == "$uid-$uid" && it.table == table }

    /** Rule lain (UID lain / tanpa uidrange) yang menunjuk table yang sama. */
    internal fun foreignTableRules(rules: List<Rule>, uid: Int, table: Int = TABLE): List<Rule> =
        rules.filter { it.table == table && it.uidRange != "$uid-$uid" }

    /** Parse `ip route show table 100`; hanya baris route valid (default / IPv4 CIDR + dev). */
    internal fun parseRoutes(text: String): List<Route> {
        val out = ArrayList<Route>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val tok = line.split(Regex("\\s+"))
            if (tok.isEmpty()) continue
            val dst = tok[0]
            if (dst != "default" && !isValidCidr(dst)) continue
            var via = ""
            var dev = ""
            var i = 1
            while (i < tok.size) {
                when (tok[i]) {
                    "via" -> if (i + 1 < tok.size) via = tok[i + 1]
                    "dev" -> if (i + 1 < tok.size) dev = tok[i + 1]
                }
                i++
            }
            if (dev.isEmpty()) continue
            if (via.isNotEmpty() && !isValidIpv4(via)) continue
            out.add(Route(dst, via, dev))
        }
        return out
    }

    // -------------------------------------------------------------- command builders

    internal fun enableCommands(det: Detection, uid: Int): List<String> {
        val table = Shell.quote(TABLE.toString())
        return listOf(
            "ip route replace ${Shell.quote(det.subnet)} dev ${Shell.quote(det.iface)} " +
                "src ${Shell.quote(det.localIp)} table $table",
            "ip route replace default via ${Shell.quote(det.peerIp)} dev ${Shell.quote(det.iface)} table $table",
            "ip rule add uidrange ${Shell.quote("$uid-$uid")} lookup $table pref ${Shell.quote(PREF.toString())}"
        )
    }

    /**
     * Perintah pembersihan: hapus hanya rule milik [uid] yang menunjuk [TABLE] (difilter ulang
     * di sini agar aman dari caller yang salah), lalu opsional flush table tersebut.
     */
    internal fun cleanupCommands(rules: List<Rule>, uid: Int, flushTable: Boolean = false): List<String> {
        val out = ArrayList<String>()
        val table = Shell.quote(TABLE.toString())
        for (r in matchingRules(rules, uid, TABLE)) {
            val t = r.table ?: continue
            out.add(
                "ip rule del uidrange ${Shell.quote(r.uidRange)} lookup ${Shell.quote(t.toString())} " +
                    "pref ${Shell.quote(r.pref.toString())}"
            )
        }
        if (flushTable) out.add("ip route flush table $table")
        return out
    }

    private fun detail(res: Shell.Result): String {
        val line = res.firstLine.take(80)
        return "rc=${res.rc}" + if (line.isNotEmpty()) " $line" else ""
    }

    internal fun isFibTableMissing(text: String): Boolean =
        text.contains("FIB table does not exist", ignoreCase = true)

    /** Status dari hasil `ip rule show` dan `ip route show table 100` (murni untuk test). */
    internal fun statusFrom(uid: Int, rulesRes: Shell.Result, routesRes: Shell.Result): Status {
        if (!rulesRes.ok) {
            return Status(false, "", "", uid, TABLE, PREF, "Gagal membaca ip rule (${detail(rulesRes)})")
        }
        val matching = matchingRules(parseRules(rulesRes.out), uid, TABLE)
        val routeError = when {
            routesRes.ok -> ""
            isFibTableMissing(routesRes.out) -> ""
            else -> "Gagal membaca table $TABLE (${detail(routesRes)})"
        }
        val routes = if (routesRes.ok) parseRoutes(routesRes.out) else emptyList()
        val def = routes.firstOrNull { it.dst == "default" && it.via.isNotEmpty() && it.dev.isNotEmpty() }
        val hasLink = def != null && routes.any { it.dst != "default" && it.dev == def.dev }
        val expected = matching.firstOrNull { it.pref == PREF }
        val stale = matching.filter { it.pref != PREF }
        val duplicate = matching.size > 1
        val active = routeError.isEmpty() && matching.size == 1 && expected != null && def != null && hasLink
        val pref = if (expected != null) PREF else matching.minOfOrNull { it.pref } ?: PREF
        val error = when {
            routeError.isNotEmpty() -> routeError
            stale.isNotEmpty() -> "Rule Internet via STB memakai priority lama (${stale.joinToString(",") { it.pref.toString() }})"
            duplicate -> "Rule Internet via STB ganda (${matching.size})"
            matching.isNotEmpty() && (def == null || !hasLink) -> "Route table $TABLE belum lengkap"
            else -> ""
        }
        return Status(active, def?.via ?: "", def?.dev ?: "", uid, TABLE, pref, error)
    }

    /** Deteksi murni dari output `ip -o -4 addr`, `ip neigh`, dan `/proc/net/arp`. */
    internal fun detectFrom(addrOut: String, neighOut: String, arpOut: String): Detection? {
        val chosen = chooseTetheringAddr(parseAddrs(addrOut)) ?: return null
        val subnet = subnetOf(chosen.ip, chosen.prefixLen) ?: return null
        val peer = pickPeer(parseNeighbors(neighOut), subnet, chosen.ip)
            ?: parseArp(arpOut, chosen.iface, subnet, chosen.ip)
            ?: return null
        return Detection(chosen.iface, chosen.ip, chosen.prefixLen, subnet, peer)
    }

    // ------------------------------------------------------------------ device I/O

    internal fun detectDetailed(@Suppress("UNUSED_PARAMETER") context: Context? = null): DetectOutcome {
        val addrRes = Shell.run("ip -o -4 addr show", TIMEOUT_MS, root = true)
        if (!addrRes.ok) {
            val msg = "Gagal membaca interface (${detail(addrRes)})"
            AgentLog.w(TAG, msg)
            return DetectOutcome(null, msg, commandError = true)
        }
        val chosen = chooseTetheringAddr(parseAddrs(addrRes.out))
            ?: return DetectOutcome(null, "Interface tethering tidak ditemukan")
        val subnet = subnetOf(chosen.ip, chosen.prefixLen)
            ?: return DetectOutcome(null, "Alamat tethering tidak valid")
        val neighRes = Shell.run("ip neigh show dev ${Shell.quote(chosen.iface)}", TIMEOUT_MS, root = true)
        val neighOk = neighRes.ok
        if (!neighOk) AgentLog.w(TAG, "ip neigh gagal (${detail(neighRes)})")
        var peer = if (neighOk) pickPeer(parseNeighbors(neighRes.out), subnet, chosen.ip) else null
        if (peer == null) {
            val arpRes = Shell.run("cat /proc/net/arp", TIMEOUT_MS, root = true)
            if (arpRes.ok) {
                peer = parseArp(arpRes.out, chosen.iface, subnet, chosen.ip)
            } else {
                AgentLog.w(TAG, "baca /proc/net/arp gagal (${detail(arpRes)})")
                if (!neighOk) return DetectOutcome(null, "Gagal membaca neighbor/ARP", commandError = true)
            }
        }
        if (peer == null) {
            if (!neighOk) return DetectOutcome(null, "Gagal membaca neighbor/ARP", commandError = true)
            return DetectOutcome(null, "STB tidak ditemukan di subnet $subnet")
        }
        return DetectOutcome(Detection(chosen.iface, chosen.ip, chosen.prefixLen, subnet, peer))
    }

    /** Deteksi interface tethering + IP/prefix HP + IP peer STB (neighbor, fallback ARP). */
    fun detect(context: Context? = null): Detection? = detectDetailed(context).detection

    internal fun readStatus(uid: Int = Process.myUid()): Status {
        val rules = Shell.run("ip rule show", TIMEOUT_MS, root = true)
        val routes = Shell.run("ip route show table ${Shell.quote(TABLE.toString())}", TIMEOUT_MS, root = true)
        return statusFrom(uid, rules, routes)
    }

    /** Baca kondisi aktual rule/table untuk UID proses ini. */
    fun status(): Status = readStatus()

    /** Hapus rule milik [uid] untuk [TABLE] dari [allRules]; kembalikan pesan error bila gagal. */
    private fun removeOwnRules(allRules: List<Rule>, uid: Int): String {
        val own = matchingRules(allRules, uid, TABLE)
        if (own.isEmpty()) return ""
        var firstError = ""
        for (cmd in cleanupCommands(allRules, uid, flushTable = false)) {
            val r = Shell.run(cmd, TIMEOUT_MS, root = true)
            if (!r.ok) {
                val msg = "Gagal menghapus rule (${detail(r)})"
                AgentLog.w(TAG, "${msg}: ${cmd.take(80)}")
                if (firstError.isEmpty()) firstError = msg
            }
        }
        if (firstError.isEmpty()) return ""
        // Verifikasi ulang: ENOENT/race bisa saja berarti rule sudah hilang.
        val after = Shell.run("ip rule show", TIMEOUT_MS, root = true)
        if (!after.ok) return firstError
        val remaining = matchingRules(parseRules(after.out), uid, TABLE)
        return if (remaining.isEmpty()) "" else "$firstError; rule masih ada (${remaining.map { it.pref }})"
    }

    /**
     * Verifikasi state bersih: tidak ada rule milik [uid] di table 100, dan (bila table milik
     * kita, [flushTable] true) table 100 kosong. Mengembalikan pesan error atau "" bila bersih.
     */
    private fun verifyClean(uid: Int, flushTable: Boolean): String {
        val rulesRes = Shell.run("ip rule show", TIMEOUT_MS, root = true)
        if (!rulesRes.ok) return "Gagal verifikasi ip rule (${detail(rulesRes)})"
        val remaining = matchingRules(parseRules(rulesRes.out), uid, TABLE)
        if (remaining.isNotEmpty()) {
            return "Rule Internet via STB masih ada (${remaining.map { it.pref }})"
        }
        if (!flushTable) return ""
        val routesRes = Shell.run("ip route show table ${Shell.quote(TABLE.toString())}", TIMEOUT_MS, root = true)
        if (routesRes.ok) {
            return if (parseRoutes(routesRes.out).isEmpty()) "" else "Route table $TABLE masih berisi"
        }
        return if (isFibTableMissing(routesRes.out)) "" else "Gagal verifikasi table $TABLE (${detail(routesRes)})"
    }

    /** Error root tanpa memanggil shell tambahan (su sudah gagal/tidak tersedia). */
    private fun rootError(uid: Int): Result =
        Result(false, Status(false, "", "", uid, TABLE, PREF, "Butuh root"), "Butuh root")

    /** Bersihkan rule/table milik UID ini saja (flush dilewati bila table dipakai rule lain). */
    private fun cleanupOwn(uid: Int): String {
        val ruleRes = Shell.run("ip rule show", TIMEOUT_MS, root = true)
        if (!ruleRes.ok) return "Gagal membaca ip rule (${detail(ruleRes)})"
        val allRules = parseRules(ruleRes.out)
        val foreign = foreignTableRules(allRules, uid).isNotEmpty()
        val delErr = removeOwnRules(allRules, uid)
        val errors = ArrayList<String>()
        if (delErr.isNotEmpty()) {
            // Jangan flush table selama rule sendiri masih menunjuk ke sana.
            errors.add(delErr)
            val verifyErr = verifyClean(uid, flushTable = false)
            if (verifyErr.isNotEmpty() && verifyErr != delErr) errors.add(verifyErr)
            return errors.joinToString("; ")
        }
        if (!foreign) {
            val flush = Shell.run("ip route flush table ${Shell.quote(TABLE.toString())}", TIMEOUT_MS, root = true)
            if (!flush.ok && !isFibTableMissing(flush.out)) {
                errors.add("Gagal flush table $TABLE (${detail(flush)})")
            }
        } else {
            AgentLog.w(TAG, "Table $TABLE dipakai rule lain; flush dilewati")
        }
        val verifyErr = verifyClean(uid, flushTable = !foreign)
        if (verifyErr.isNotEmpty()) errors.add(verifyErr)
        return errors.joinToString("; ")
    }

    /** Hapus rule/route milik sendiri untuk rollback. */
    private fun rollbackOwn(uid: Int): String = cleanupOwn(uid)

    /** Terapkan route/rule baru; pemanggil wajib sudah memegang lock. */
    private fun applyLocked(det: Detection, uid: Int): Result {
        val ruleRes = Shell.run("ip rule show", TIMEOUT_MS, root = true)
        if (!ruleRes.ok) return Result(false, status(), "Gagal membaca ip rule (${detail(ruleRes)})")
        val allRules = parseRules(ruleRes.out)
        if (foreignTableRules(allRules, uid).isNotEmpty()) {
            return Result(false, status(), "Table $TABLE dipakai rule lain; Internet via STB tidak diterapkan")
        }
        val delErr = removeOwnRules(allRules, uid)
        if (delErr.isNotEmpty()) {
            return Result(false, status(), "Gagal membersihkan rule lama: $delErr")
        }
        val flush = Shell.run("ip route flush table ${Shell.quote(TABLE.toString())}", TIMEOUT_MS, root = true)
        if (!flush.ok && !isFibTableMissing(flush.out)) {
            return Result(false, status(), "Gagal membersihkan table $TABLE (${detail(flush)})")
        }
        for (cmd in enableCommands(det, uid)) {
            val r = Shell.run(cmd, TIMEOUT_MS, root = true)
            if (!r.ok) {
                val applyErr = "Gagal menerapkan Internet via STB (${detail(r)})"
                AgentLog.w(TAG, "$applyErr: ${cmd.take(80)}")
                val rollbackErr = rollbackOwn(uid)
                val msg = if (rollbackErr.isEmpty()) applyErr else "$applyErr; rollback gagal: $rollbackErr"
                return Result(false, status(), msg)
            }
        }
        val st = status()
        if (!st.active) {
            val verifyErr = st.error.ifBlank { "Rule Internet via STB tidak aktif setelah diterapkan" }
            AgentLog.w(TAG, verifyErr)
            val rollbackErr = rollbackOwn(uid)
            val msg = if (rollbackErr.isEmpty()) verifyErr else "$verifyErr; rollback gagal: $rollbackErr"
            return Result(false, status(), msg)
        }
        AgentLog.event("STBROUTE", "aktif uid=$uid via ${det.peerIp} dev ${det.iface}", 0)
        return Result(true, st)
    }

    /**
     * Pasang route table 100 + rule UID. Idempoten dan diserialisasi lock object. Gagal di
     * tengah jalan di-rollback sehingga app tidak terjebak pada rule tanpa route.
     */
    @Synchronized
    fun enable(@Suppress("UNUSED_PARAMETER") context: Context? = null): Result {
        val uid = Process.myUid()
        if (!Shell.isRoot()) return rootError(uid)
        val outcome = detectDetailed(context)
        val det = outcome.detection
        if (det == null) {
            if (outcome.commandError) {
                // Error shell sementara: jangan rusak routing yang mungkin masih sehat.
                return Result(false, status(), outcome.error)
            }
            val cleanupErr = cleanupOwn(uid)
            val msg = if (cleanupErr.isEmpty()) outcome.error else "${outcome.error}; pembersihan gagal: $cleanupErr"
            return Result(false, status(), msg)
        }
        return applyLocked(det, uid)
    }

    /** Hapus rule milik UID ini untuk table 100 lalu flush table 100. Idempoten. */
    @Synchronized
    fun disable(): Result {
        val uid = Process.myUid()
        if (!Shell.isRoot()) return rootError(uid)
        val ruleRes = Shell.run("ip rule show", TIMEOUT_MS, root = true)
        if (!ruleRes.ok) return Result(false, status(), "Gagal membaca ip rule (${detail(ruleRes)})")
        val allRules = parseRules(ruleRes.out)
        val foreign = foreignTableRules(allRules, uid).isNotEmpty()
        val delErr = removeOwnRules(allRules, uid)
        if (delErr.isNotEmpty()) return Result(false, status(), delErr)
        var flushErr = ""
        if (!foreign) {
            val flush = Shell.run("ip route flush table ${Shell.quote(TABLE.toString())}", TIMEOUT_MS, root = true)
            if (!flush.ok && !isFibTableMissing(flush.out)) {
                flushErr = "Gagal flush table $TABLE (${detail(flush)})"
            }
        } else {
            AgentLog.w(TAG, "Table $TABLE dipakai rule lain; flush table dilewati")
        }
        val verifyErr = verifyClean(uid, flushTable = !foreign)
        val st = status()
        val errors = ArrayList<String>()
        if (flushErr.isNotEmpty()) errors.add(flushErr)
        if (verifyErr.isNotEmpty()) errors.add(verifyErr)
        if (st.error.isNotEmpty()) errors.add(st.error)
        if (st.active) errors.add("Rule Internet via STB masih aktif setelah dibersihkan")
        if (errors.isNotEmpty()) return Result(false, st, errors.joinToString("; "))
        AgentLog.i(TAG, "nonaktif uid=$uid (rule & table $TABLE bersih)")
        return Result(true, st)
    }

    fun cleanup(): Result = disable()

    /** Terapkan ulang: bersihkan sisa lama lalu pasang lagi dengan deteksi terbaru. */
    @Synchronized
    fun reapply(@Suppress("UNUSED_PARAMETER") context: Context? = null): Result {
        val d = disable()
        if (!d.ok) return d
        return enable(context)
    }

    /**
     * Dipanggil berkala oleh service. Bila sudah aktif dengan peer/interface yang sama dan
     * rule/route lengkap, tidak menulis ulang rule. Bila STB/interface hilang (terkonfirmasi),
     * sisa rule dibersihkan supaya app kembali memakai jalur internet normal.
     */
    @Synchronized
    fun ensure(@Suppress("UNUSED_PARAMETER") context: Context? = null): Result {
        val uid = Process.myUid()
        if (!Shell.isRoot()) return rootError(uid)
        val outcome = detectDetailed(context)
        val det = outcome.detection
        if (det == null) {
            if (outcome.commandError) {
                return Result(false, status(), outcome.error)
            }
            val cleanupErr = cleanupOwn(uid)
            val msg = if (cleanupErr.isEmpty()) outcome.error else "${outcome.error}; pembersihan gagal: $cleanupErr"
            return Result(false, status(), msg)
        }
        val st = status()
        if (st.active && st.peerIp == det.peerIp && st.iface == det.iface) {
            return Result(true, st)
        }
        return applyLocked(det, uid)
    }
}
