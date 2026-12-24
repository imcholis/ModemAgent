package com.modemagent.sys

import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/**
 * Internet reachability probe. ICMP through /system/bin/ping (same as the old
 * script) with a TCP-connect fallback so a network that blocks ICMP still reads
 * as healthy. A probe succeeds if any configured host answers.
 */
object NetworkProbe {
    data class ProbeResult(val ok: Boolean, val host: String, val latencyMs: Long, val detail: String)

    fun probeIcmp(host: String, timeoutMs: Int, root: Boolean = false): ProbeResult {
        val t0 = System.currentTimeMillis()
        val waitSec = ((timeoutMs + 999) / 1000).coerceAtLeast(1)
        val r = Shell.run(
            "/system/bin/ping -c 1 -W $waitSec ${Shell.quote(host)}",
            timeoutMs = timeoutMs.toLong() + 2_000L,
            root = root
        )
        val dt = System.currentTimeMillis() - t0
        val ok = r.rc == 0
        val detail = if (ok) "icmp ok" else "icmp fail rc=${r.rc} ${r.out.replace('\n', ' ').take(100)}"
        return ProbeResult(ok, host, if (ok) dt else -1L, detail)
    }

    fun probeTcp(host: String, timeoutMs: Int, port: Int = 443): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun probeAny(hosts: List<String>, timeoutMs: Int, root: Boolean = false): ProbeResult {
        var last = ProbeResult(false, "", -1L, "no hosts configured")
        for (h in hosts) {
            val icmp = probeIcmp(h, timeoutMs, root)
            if (icmp.ok) return icmp
            last = icmp
            val t0 = System.currentTimeMillis()
            if (probeTcp(h, timeoutMs)) {
                return ProbeResult(true, h, System.currentTimeMillis() - t0, "tcp:443 ok (icmp failed)")
            }
        }
        return last
    }

    /** True if a network interface whose name starts with [prefix] is up with an IPv4 address. */
    fun ifaceUp(prefix: String): Boolean {
        return try {
            val en = NetworkInterface.getNetworkInterfaces() ?: return false
            while (en.hasMoreElements()) {
                val ni = en.nextElement()
                if (ni.name.startsWith(prefix) && ni.isUp) {
                    for (a in ni.interfaceAddresses) {
                        if (a.address is Inet4Address && !a.address.isLoopbackAddress) return true
                    }
                }
            }
            false
        } catch (_: Throwable) {
            false
        }
    }
}
