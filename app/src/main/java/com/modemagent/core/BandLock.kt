package com.modemagent.core

/**
 * Pure band-lock model: band list parsing/normalization, presets, mask helpers and
 * guard/fail-safe decisions. No Android dependencies so everything is unit-tested.
 */
data class BandPreset(val label: String, val bands: List<Int>, val description: String = "")

object BandPresets {
    val ALL: List<BandPreset> = listOf(
        BandPreset("Semua band (otomatis)", emptyList(), "Tidak mengunci band (mode bawaan modem)"),
        BandPreset("LTE B3+B8", listOf(3, 8), "1800 + 900 MHz (umum di Indonesia)"),
        BandPreset("LTE B1+B3+B8", listOf(1, 3, 8), "2100 + 1800 + 900 MHz"),
        BandPreset("LTE B40", listOf(40), "2300 MHz TDD (Telkomsel/XL/Tri area tertentu)"),
        BandPreset("LTE B1+B3+B8+B40", listOf(1, 3, 8, 40), "Kombinasi LTE Indonesia")
    )
}

object BandLock {
    const val MIN_BAND = 1
    const val MAX_BAND = 71
    val BACKENDS = setOf("auto", "engineer", "at", "settings")

    /** Parse CSV "3, 8, 40" into a sorted distinct list (invalid tokens dropped). */
    fun parseCsv(csv: String): List<Int> {
        return csv.split(',', ' ', ';', '\n')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in MIN_BAND..MAX_BAND }
            .distinct()
            .sorted()
    }

    fun csv(bands: List<Int>): String =
        bands.map { it }.filter { it in MIN_BAND..MAX_BAND }.distinct().sorted().joinToString(",")

    fun normalizeCsv(csv: String): String = csv(parseCsv(csv))

    fun validateBands(bands: List<Int>): List<String> {
        val errors = ArrayList<String>()
        if (bands.isEmpty()) errors.add("Pilih minimal satu band LTE")
        for (b in bands) {
            if (b !in MIN_BAND..MAX_BAND) errors.add("band $b di luar rentang 1..71")
        }
        if (bands.size != bands.distinct().size) errors.add("band duplikat")
        return errors.distinct()
    }

    /** Bitmask for bands 1..64 (bit band-1); null if a band > 64 is present. */
    fun toMask(bands: List<Int>): Long? {
        if (bands.any { it !in 1..64 }) return null
        var mask = 0L
        for (b in bands) mask = mask or (1L shl (b - 1))
        return mask
    }

    fun maskHex(bands: List<Int>): String? = toMask(bands)?.let { "0x%X".format(it) }

    /** Extract numeric band from labels like "B3", "LTE B40" or "3". */
    fun bandNumberOf(label: String): Int? {
        val t = label.trim().uppercase()
        if (t.isEmpty()) return null
        Regex("(?:^|[^A-Z0-9])B?(\\d{1,2})(?:$|[^0-9])").find(t)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        return null
    }

    /** True when label is unknown/empty or the serving band is in [bands]. */
    fun servingAllowed(servingLabel: String, bands: List<Int>): Boolean {
        if (bands.isEmpty()) return true
        val n = bandNumberOf(servingLabel) ?: return true
        return n in bands
    }

    fun label(bands: List<Int>): String =
        if (bands.isEmpty()) "Semua band" else bands.sorted().joinToString(", ") { "B$it" }
    /** Runtime status for the Menu tile; never claims "Aktif" from config alone. */
    fun menuStatus(enabled: Boolean, bandsCsv: String, lockState: String, backendLabel: String): String {
        if (!enabled) return "Tidak aktif"
        val backendUnsupported = backendLabel.trim().startsWith("Tidak tersedia", ignoreCase = true)
        val bands = label(parseCsv(bandsCsv))
        return when {
            backendUnsupported || lockState == "unsupported" -> "Tidak didukung"
            lockState == "applied" && backendLabel.isNotBlank() -> "Aktif · $bands"
            lockState == "error" -> "Gagal · $bands"
            lockState == "reverted" -> "Dilepas otomatis"
            else -> "Belum diterapkan"
        }
    }
}

enum class BandGuardAction { NONE, APPLY, REVERT }

object BandGuard {
    /** Re-apply when lock is enabled and a known serving band is outside the allowed set. */
    fun decideGuard(enabled: Boolean, bands: List<Int>, servingBand: String): BandGuardAction {
        if (!enabled || bands.isEmpty()) return BandGuardAction.NONE
        val n = BandLock.bandNumberOf(servingBand) ?: return BandGuardAction.NONE
        return if (n in bands) BandGuardAction.NONE else BandGuardAction.APPLY
    }

    /** Auto-revert when a recent lock left the modem without internet past failSafeMs. */
    fun shouldFailSafeRevert(
        enabled: Boolean,
        bands: List<Int>,
        appliedAtMs: Long,
        nowMs: Long,
        failSafeMs: Long,
        internetOk: Boolean?
    ): Boolean {
        if (!enabled || bands.isEmpty() || appliedAtMs <= 0L) return false
        if (failSafeMs <= 0L || nowMs < appliedAtMs) return false
        return nowMs - appliedAtMs >= failSafeMs && internetOk == false
    }

    data class FailSafeDecision(
        val disableConfig: Boolean,
        val state: String,
        val error: String,
        val notifyKey: String,
        val notifyText: String
    )

    /** Hasil fail-safe hanya boleh mengklaim "reverted" bila reset band benar-benar berhasil. */
    fun failSafeOutcome(resetOk: Boolean, resetError: String): FailSafeDecision =
        if (resetOk) {
            FailSafeDecision(
                disableConfig = true,
                state = "reverted",
                error = "",
                notifyKey = "band_reverted",
                notifyText = "📶 Band lock di-revert otomatis ke semua band (fail-safe: internet mati setelah lock)"
            )
        } else {
            val err = resetError.trim().ifBlank { "reset band gagal" }
            FailSafeDecision(
                disableConfig = false,
                state = "error",
                error = err,
                notifyKey = "band_revert_failed",
                notifyText = "⚠️ Fail-safe band lock gagal melepas band: $err — reset manual / reboot diperlukan"
            )
        }
}

/** RAT preferred-network-mode choices exposed in the Band Manager. */
object BandRat {
    val OPTIONS: List<Pair<Int, String>> = listOf(
        9 to "Otomatis (4G/3G/2G)",
        11 to "4G saja (LTE)",
        12 to "4G/3G",
        2 to "3G saja",
        1 to "2G saja",
        3 to "GSM/WCDMA"
    )

    fun label(mode: Int): String = OPTIONS.firstOrNull { it.first == mode }?.second ?: "Mode $mode"
}

data class BandOpResult(val ok: Boolean, val message: String = "", val error: String = "")
