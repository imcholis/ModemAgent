package com.modemagent.core

/**
 * Pure helpers for the MediaTek AT backend (experimental).
 * Actual command syntax differs per ROM, so lock/reset commands come from optional
 * user-configured templates (Config.bandAtLockCmd / bandAtResetCmd). Placeholders:
 *   {bands}   comma list e.g. 3,8,40
 *   {mask}    decimal bitmask (bands 1..64)
 *   {hexmask} hex bitmask e.g. 0x104
 * Response parsing tolerates echoes, URC lines and noise.
 */
data class BandAtInfo(val rat: String = "", val band: Int? = null, val earfcn: Int? = null)

object BandAt {
    const val QUERY_INFO = "AT+EEMGINFO?"
    private val NODE_REGEX = Regex("^/dev/[A-Za-z0-9_-]+$")

    /** Device node AT harus satu komponen di /dev (tanpa `/`, `..`, spasi, atau karakter shell). */
    fun isAllowedDeviceNode(path: String): Boolean = NODE_REGEX.matches(path.trim())

    fun isValidTemplate(template: String): Boolean {
        val t = template.trim()
        return t.isNotEmpty() && t.length <= 200 && t.none { it.isISOControl() }
    }

    /** Build a command from a template; null when the template is blank/invalid. */
    fun buildCommand(template: String, bands: List<Int>): String? {
        if (!isValidTemplate(template)) return null
        val mask = BandLock.toMask(bands)?.toString() ?: ""
        val hex = BandLock.maskHex(bands) ?: ""
        return template.trim()
            .replace("{bands}", BandLock.csv(bands))
            .replace("{hexmask}", hex)
            .replace("{mask}", mask)
    }

    fun parseInfoResponse(raw: String): BandAtInfo {
        val text = raw.uppercase()
        val rat = when {
            "LTE" in text -> "LTE"
            "WCDMA" in text || "UMTS" in text -> "WCDMA"
            "GSM" in text -> "GSM"
            "CDMA" in text -> "CDMA"
            else -> ""
        }
        val band = Regex("(?:BAND|B)\\s*[:=]?\\s*(\\d{1,2})\\b").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val earfcn = Regex("(?:EARFCN|CHANNEL|DL_?CHAN|DLCHANNEL|CH)\\s*[:=]?\\s*(\\d{1,6})")
            .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return BandAtInfo(rat, band, earfcn)
    }

    fun isSuccessResponse(raw: String): Boolean {
        val text = raw.uppercase()
        if ("ERROR" in text || "NO CARRIER" in text) return false
        return "OK" in text || "+EEMGINFO" in text || "BAND" in text
    }
}
