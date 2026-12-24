package com.modemagent.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * One APN entry from the Android telephony provider (`carriers` table).
 * Pure model: validation, JSON (de)serialization and root-CLI response parsing
 * are unit-tested without Android framework classes.
 */
data class Apn(
    val id: Long = -1L,
    val name: String = "",
    val apn: String = "",
    val numeric: String = "",
    val mcc: String = "",
    val mnc: String = "",
    val type: String = DEFAULT_TYPE,
    val protocol: String = DEFAULT_PROTOCOL,
    val roamingProtocol: String = DEFAULT_PROTOCOL,
    val authtype: Int = 0,
    val user: String = "",
    val password: String = "",
    val server: String = "",
    val proxy: String = "",
    val port: String = "",
    val mmsc: String = "",
    val mmsproxy: String = "",
    val mmsport: String = "",
    val carrierEnabled: Boolean = true,
    val bearer: Int = 0,
    val preferred: Boolean = false,
    val current: Boolean = false
) {
    /**
     * Normalizes user input, fills numeric/mcc/mnc from [defaultNumeric] when blank
     * and returns a cleaned copy. Call [validate] on the result before writing.
     */
    fun normalized(defaultNumeric: String = ""): Apn {
        val base = copy(
            name = name.trim(),
            apn = apn.trim(),
            numeric = numeric.trim(),
            mcc = mcc.trim(),
            mnc = mnc.trim(),
            type = normalizeTypes(type),
            protocol = protocol.trim().uppercase(Locale.US).ifEmpty { DEFAULT_PROTOCOL },
            roamingProtocol = roamingProtocol.trim().uppercase(Locale.US).ifEmpty { DEFAULT_PROTOCOL },
            user = user.trim(),
            password = password.trim(),
            server = server.trim(),
            proxy = proxy.trim(),
            port = port.trim(),
            mmsc = mmsc.trim(),
            mmsproxy = mmsproxy.trim(),
            mmsport = mmsport.trim()
        )
        val num = base.numeric.ifBlank { defaultNumeric.trim() }
        val mccFinal = base.mcc.ifBlank { if (num.length >= 5) num.substring(0, 3) else "" }
        val mncFinal = base.mnc.ifBlank { if (num.length >= 5) num.substring(3) else "" }
        return base.copy(numeric = num, mcc = mccFinal, mnc = mncFinal)
    }

    /** Returns human-readable problems; empty means valid. */
    fun validate(): List<String> {
        val e = ArrayList<String>()
        if (name.isBlank()) e.add("Nama APN wajib diisi")
        if (apn.isBlank()) {
            e.add("APN wajib diisi")
        } else if (!APN_REGEX.matches(apn.trim())) {
            e.add("APN hanya boleh huruf, angka, titik, strip, underscore (maks 100)")
        }
        val num = numeric.trim()
        if (num.isEmpty()) {
            e.add("numeric wajib diisi (5-6 digit)")
        } else if (!NUMERIC_REGEX.matches(num)) {
            e.add("numeric harus 5-6 digit")
        }
        if (mcc.isNotBlank() && !MCC_REGEX.matches(mcc.trim())) e.add("mcc harus 3 digit")
        if (mnc.isNotBlank() && !MNC_REGEX.matches(mnc.trim())) e.add("mnc harus 2-3 digit")
        for (t in normalizeTypes(type).split(',')) {
            if (t.isNotEmpty() && t !in ALLOWED_TYPES) e.add("type tidak dikenal: $t")
        }
        val proto = protocol.trim().uppercase(Locale.US)
        if (proto !in ALLOWED_PROTOCOLS) e.add("protocol harus IP/IPV6/IPV4V6/PPP")
        val rproto = roamingProtocol.trim().uppercase(Locale.US)
        if (rproto !in ALLOWED_PROTOCOLS) e.add("roamingProtocol harus IP/IPV6/IPV4V6/PPP")
        if (authtype !in 0..3) e.add("authtype harus 0..3")
        if (bearer !in 0..255) e.add("bearer harus 0..255")
        for ((label, p) in listOf("port" to port, "mmsport" to mmsport)) {
            if (p.isNotBlank()) {
                val n = p.trim().toIntOrNull()
                if (n == null || n !in 1..65535) e.add("$label harus 1..65535")
            }
        }
        val textFields = listOf(
            "name" to name, "apn" to apn, "user" to user, "password" to password,
            "server" to server, "proxy" to proxy, "mmsc" to mmsc, "mmsproxy" to mmsproxy
        )
        for ((label, v) in textFields) {
            if (v.length > 255) e.add("$label terlalu panjang (maks 255)")
            if (v.any { it.isISOControl() }) e.add("$label mengandung karakter tidak valid")
        }
        return e.distinct()
    }

    /** Matches the configured auto-guard target (name + apn, plus type when set). */
    fun matchesTarget(target: ApnTarget): Boolean {
        if (!name.trim().equals(target.name.trim(), ignoreCase = true)) return false
        if (!apn.trim().equals(target.apn.trim(), ignoreCase = true)) return false
        val tt = typeSet(target.type)
        return tt.isEmpty() || typeSet(type) == tt
    }

    fun toJson(includePassword: Boolean = true): JSONObject {
        val o = JSONObject()
            .put("id", id)
            .put("name", name)
            .put("apn", apn)
            .put("numeric", numeric)
            .put("mcc", mcc)
            .put("mnc", mnc)
            .put("type", type)
            .put("protocol", protocol)
            .put("roamingProtocol", roamingProtocol)
            .put("authtype", authtype)
            .put("user", user)
            .put("server", server)
            .put("proxy", proxy)
            .put("port", port)
            .put("mmsc", mmsc)
            .put("mmsproxy", mmsproxy)
            .put("mmsport", mmsport)
            .put("carrierEnabled", carrierEnabled)
            .put("bearer", bearer)
            .put("preferred", preferred)
            .put("current", current)
        if (includePassword) o.put("password", password)
        return o
    }

    fun toPublicJson(): JSONObject = toJson(includePassword = false)

    companion object {
        const val DEFAULT_TYPE = "default,supl"
        const val DEFAULT_PROTOCOL = "IPV4V6"
        val ALLOWED_TYPES = setOf(
            "default", "mms", "supl", "dun", "hipri", "fota", "ims", "ia",
            "emergency", "mcx", "rcs", "xcap", "cbs"
        )
        val ALLOWED_PROTOCOLS = setOf("IP", "IPV6", "IPV4V6", "PPP")
        private val APN_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,99}$")
        private val NUMERIC_REGEX = Regex("^\\d{5,6}$")
        private val MCC_REGEX = Regex("^\\d{3}$")
        private val MNC_REGEX = Regex("^\\d{2,3}$")

        fun typeSet(raw: String): Set<String> =
            raw.split(',').map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()

        fun normalizeTypes(raw: String): String {
            val types = raw.split(',').map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.distinct()
            return if (types.isEmpty()) DEFAULT_TYPE else types.joinToString(",")
        }

        fun fromJson(o: JSONObject): Apn = Apn(
            id = o.optLong("id", -1L),
            name = o.optString("name", ""),
            apn = o.optString("apn", ""),
            numeric = o.optString("numeric", ""),
            mcc = o.optString("mcc", ""),
            mnc = o.optString("mnc", ""),
            type = o.optString("type", DEFAULT_TYPE),
            protocol = o.optString("protocol", DEFAULT_PROTOCOL),
            roamingProtocol = o.optString("roamingProtocol", DEFAULT_PROTOCOL),
            authtype = o.optInt("authtype", 0),
            user = o.optString("user", ""),
            password = o.optString("password", ""),
            server = o.optString("server", ""),
            proxy = o.optString("proxy", ""),
            port = o.optString("port", ""),
            mmsc = o.optString("mmsc", ""),
            mmsproxy = o.optString("mmsproxy", ""),
            mmsport = o.optString("mmsport", ""),
            carrierEnabled = o.optBoolean("carrierEnabled", true),
            bearer = o.optInt("bearer", 0),
            preferred = o.optBoolean("preferred", false),
            current = o.optBoolean("current", false)
        )

        fun parseList(arr: JSONArray?): List<Apn> {
            if (arr == null) return emptyList()
            val out = ArrayList<Apn>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(fromJson(o))
            }
            return out
        }

        /**
         * Parses stdout of [com.modemagent.sys.ApnCli]: finds the last JSON line
         * starting with `{` so framework noise before it does not break parsing.
         */
        fun parseCliResponse(output: String): ApnCliResponse {
            val lines = output.lines().map { it.trim() }.filter { it.startsWith("{") }
            for (line in lines.asReversed()) {
                try {
                    val o = JSONObject(line)
                    return ApnCliResponse(
                        ok = o.optBoolean("ok", false),
                        error = o.optString("error", ""),
                        id = o.optLong("id", -1L),
                        preferredId = o.optLong("preferredId", -1L),
                        currentId = o.optLong("currentId", -1L),
                        apns = parseList(o.optJSONArray("apns"))
                    )
                } catch (_: Throwable) {
                    // try an earlier JSON line
                }
            }
            return ApnCliResponse(false, error = "output ApnCli tidak valid: ${output.trim().take(200)}")
        }
    }
}

data class ApnCliResponse(
    val ok: Boolean,
    val error: String = "",
    val id: Long = -1L,
    val preferredId: Long = -1L,
    val currentId: Long = -1L,
    val apns: List<Apn> = emptyList()
)

data class ApnOpResult(
    val ok: Boolean,
    val id: Long = -1L,
    val message: String = "",
    val error: String = ""
)
