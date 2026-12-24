package com.modemagent.sys

/** Pure capability facts detected on the device for band-lock backend selection. */
data class BandFacts(
    val isRoot: Boolean = false,
    val isMtk: Boolean = false,
    val engineerPackage: Boolean = false,
    val atNode: String = "",
    val atWriteConfigured: Boolean = false,
    val settingsAvailable: Boolean = true
)

enum class BandBackendKind { SETTINGS, ENGINEER, AT_WRITE, NONE }

object BandBackendSelector {
    /**
     * Best backend for automatic band lock:
     * - AT_WRITE only on MTK with root + AT device node + configured command templates.
     * - ENGINEER when MTK EngineerMode is present (manual BandMode UI fallback; no auto-write).
     * - NONE otherwise (RAT lock via settings still works separately).
     */
    fun autoBackend(facts: BandFacts): BandBackendKind {
        if (!facts.isRoot || !facts.isMtk) return BandBackendKind.NONE
        if (facts.atNode.isNotBlank() && facts.atWriteConfigured) return BandBackendKind.AT_WRITE
        if (facts.engineerPackage) return BandBackendKind.ENGINEER
        return BandBackendKind.NONE
    }

    fun preferred(facts: BandFacts, configured: String): BandBackendKind {
        val auto = autoBackend(facts)
        return when (configured.trim().lowercase()) {
            "at" -> if (facts.isRoot && facts.isMtk && facts.atNode.isNotBlank() && facts.atWriteConfigured) {
                BandBackendKind.AT_WRITE
            } else {
                BandBackendKind.NONE
            }
            "engineer" -> if (facts.isRoot && facts.engineerPackage) BandBackendKind.ENGINEER else BandBackendKind.NONE
            "settings" -> BandBackendKind.NONE
            else -> auto
        }
    }

    /** RAT (LTE-only/3G/2G) via Settings.Global is available with root on any device. */
    fun ratSupported(facts: BandFacts): Boolean = facts.isRoot && facts.settingsAvailable

    /** Error untuk reset band otomatis; null hanya bila backend AT write tersedia. */
    fun resetSupportError(kind: BandBackendKind): String? = when (kind) {
        BandBackendKind.AT_WRITE -> null
        BandBackendKind.ENGINEER -> "Reset band otomatis tidak tersedia (EngineerMode manual); atur manual di Menu MTK"
        else -> "Reset band otomatis tidak tersedia (${describe(kind)})"
    }

    fun describe(kind: BandBackendKind): String = when (kind) {
        BandBackendKind.AT_WRITE -> "AT write (MTK)"
        BandBackendKind.ENGINEER -> "EngineerMode manual"
        BandBackendKind.SETTINGS -> "Settings (RAT saja)"
        BandBackendKind.NONE -> "Tidak tersedia"
    }

    fun summary(facts: BandFacts, configured: String = "auto"): String {
        val kind = preferred(facts, configured)
        return buildString {
            append(describe(kind))
            append(" · root=").append(facts.isRoot)
            append(" · mtk=").append(facts.isMtk)
            append(" · engineer=").append(facts.engineerPackage)
            append(" · atNode=").append(facts.atNode.ifBlank { "-" })
            append(" · atWrite=").append(facts.atWriteConfigured)
        }
    }
}
