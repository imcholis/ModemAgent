package com.modemagent.sys

import android.telephony.TelephonyManager
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

/**
 * Mobile radio / network info for the Status "Jaringan" card:
 * operator & network type (TelephonyManager), signal level/dBm (SignalWatcher),
 * mobile data IP (rmnet* interface) and USB tether traffic counters.
 * Pure helpers are unit-tested.
 */
object RadioInfo {
    private val IPV4_REGEX = Regex("inet\\s+(\\d{1,3}(?:\\.\\d{1,3}){3})")
    private val IFACE_HEADER = Regex("^\\d+:\\s+([^:@]+)")

    /** NETWORK_TYPE_LTE_CA (19) is @hide in the public SDK, so use the literal. */
    private const val NETWORK_TYPE_LTE_CA_VALUE = 19

    fun netTypeName(type: Int): String = when (type) {
        TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
        NETWORK_TYPE_LTE_CA_VALUE -> "LTE+"
        TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA,
        TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA -> "H+"
        TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
        TelephonyManager.NETWORK_TYPE_EDGE -> "EDGE"
        TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_GSM -> "2G"
        TelephonyManager.NETWORK_TYPE_EVDO_0, TelephonyManager.NETWORK_TYPE_EVDO_A,
        TelephonyManager.NETWORK_TYPE_EVDO_B -> "EVDO"
        TelephonyManager.NETWORK_TYPE_1xRTT -> "1x"
        TelephonyManager.NETWORK_TYPE_EHRPD -> "eHRPD"
        TelephonyManager.NETWORK_TYPE_IDEN -> "iDEN"
        TelephonyManager.NETWORK_TYPE_IWLAN -> "IWLAN"
        else -> "?"
    }

    /** True for the LTE family labels produced by [netTypeName]. */
    fun isLteName(name: String): Boolean = name == "LTE" || name == "LTE+"

    /** LTE band from EARFCN (3GPP TS 36.101, common bands). */
    fun lteBandFromEarfcn(earfcn: Int): Int? = when (earfcn) {
        in 0..599 -> 1
        in 600..1199 -> 2
        in 1200..1949 -> 3
        in 1950..2399 -> 4
        in 2400..2649 -> 5
        in 2750..3449 -> 7
        in 3450..3799 -> 8
        in 3800..3899 -> 9
        in 5010..5179 -> 12
        in 5180..5279 -> 13
        in 5280..5379 -> 14
        in 5730..5849 -> 17
        in 5850..5999 -> 18
        in 6000..6149 -> 19
        in 6150..6449 -> 20
        in 6450..6599 -> 21
        in 8040..8689 -> 25
        in 8690..9039 -> 26
        in 9210..9659 -> 28
        in 9770..9869 -> 30
        in 9920..10359 -> 32
        in 37750..38249 -> 38
        in 38250..38649 -> 39
        in 38650..39649 -> 40
        in 39650..41589 -> 41
        in 41590..43589 -> 42
        in 43590..45589 -> 43
        in 65536..66435 -> 65
        in 66436..67335 -> 66
        else -> null
    }

    fun lteBandLabel(earfcn: Int): String? = lteBandFromEarfcn(earfcn)?.let { "B$it" }

    /** First non-loopback IPv4 found after `inet ` in [text] (e.g. `ip addr` output). */
    fun parseIpv4(text: String): String? {
        for (m in IPV4_REGEX.findAll(text)) {
            val ip = m.groupValues[1]
            if (!ip.startsWith("127.")) return ip
        }
        return null
    }

    /** IPv4 of a mobile interface (rmnet, ccmni, pdp, seth) from `ip addr` output. */
    fun parseMobileIp(text: String): String? {
        var iface = ""
        for (line in text.lineSequence()) {
            val h = IFACE_HEADER.find(line)
            if (h != null) {
                iface = h.groupValues[1].trim()
                continue
            }
            val mobile = iface.startsWith("rmnet") || iface.startsWith("ccmni") ||
                iface.startsWith("pdp") || iface.startsWith("seth")
            if (mobile) {
                val ip = parseIpv4(line)
                if (ip != null) return ip
            }
        }
        return null
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "—"
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatSignal(level: Int, dbm: Int): String {
        if (level < 0) return "—"
        val l = level.coerceIn(0, 4)
        val dots = "●".repeat(l) + "○".repeat(4 - l)
        val d = if (dbm != Int.MIN_VALUE && dbm < 0) " ($dbm dBm)" else ""
        return "$dots$d"
    }

    /** Mobile data IPv4 (prefers rmnet*), or "" when not on mobile data. */
    fun mobileIp(allowShellFallback: Boolean = true): String {
        try {
            val en = NetworkInterface.getNetworkInterfaces()
            if (en != null) {
                var fallback = ""
                while (en.hasMoreElements()) {
                    val ni = en.nextElement()
                    val name = ni.name ?: continue
                    if (!ni.isUp) continue
                    val mobile = name.startsWith("rmnet") || name.startsWith("ccmni") ||
                        name.startsWith("pdp") || name.startsWith("seth")
                    if (!mobile) continue
                    for (a in ni.interfaceAddresses) {
                        val addr = a.address
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            val ip = addr.hostAddress ?: continue
                            if (name.startsWith("rmnet")) return ip
                            if (fallback.isEmpty()) fallback = ip
                        }
                    }
                }
                if (fallback.isNotEmpty()) return fallback
            }
        } catch (_: Throwable) {
        }
        if (!allowShellFallback) return ""
        // fallback: ask the shell
        val r = Shell.run("ip -4 addr show 2>/dev/null", 3_000L)
        if (r.rc == 0) return parseMobileIp(r.out) ?: ""
        return ""
    }

    /**
     * IPv4 yang bisa dijangkau dari LAN/laptop: utamakan USB tether (rndis), lalu Wi-Fi,
     * lalu Ethernet; fallback 192.168.42.129 (default rndis0).
     */
    fun pickLanIp(interfaces: List<Pair<String, String>>): String {
        for (prefix in listOf("rndis", "wlan", "eth")) {
            interfaces.firstOrNull { it.first.startsWith(prefix) && it.second.isNotBlank() }?.let { return it.second }
        }
        return "192.168.42.129"
    }

    internal fun localIpv4Interfaces(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        try {
            val en = NetworkInterface.getNetworkInterfaces() ?: return out
            while (en.hasMoreElements()) {
                val ni = en.nextElement()
                val name = ni.name ?: continue
                if (!ni.isUp) continue
                for (a in ni.interfaceAddresses) {
                    val addr = a.address
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        out.add(name to ip)
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    fun lanIp(): String = pickLanIp(localIpv4Interfaces())

    /** (rxBytes, txBytes) of the USB tether interface (rndis0), or (-1,-1) when absent. */
    fun tetherTraffic(): Pair<Long, Long> {
        val rx = Shell.readFile("/sys/class/net/rndis0/statistics/rx_bytes", root = false)?.trim()?.toLongOrNull() ?: -1L
        val tx = Shell.readFile("/sys/class/net/rndis0/statistics/tx_bytes", root = false)?.trim()?.toLongOrNull() ?: -1L
        return Pair(rx, tx)
    }
}
