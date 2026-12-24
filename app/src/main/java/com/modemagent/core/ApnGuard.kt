package com.modemagent.core

/** Configurable APN target for auto-guard (stored in Config as `apnGuard*` fields). */
data class ApnTarget(
    val name: String = "",
    val apn: String = "",
    val type: String = Apn.DEFAULT_TYPE,
    val numeric: String = ""
) {
    fun configured(): Boolean = name.isNotBlank() && apn.isNotBlank()

    companion object {
        fun fromConfig(cfg: Config): ApnTarget =
            ApnTarget(cfg.apnGuardName, cfg.apnGuardApn, cfg.apnGuardType, cfg.apnGuardNumeric)
    }
}

enum class GuardAction { NONE, SELECT_EXISTING, INSERT_TARGET, RESTORE_BACKUP, FAILED }

data class GuardPlan(
    val action: GuardAction,
    val apnId: Long = -1L,
    val apn: Apn? = null,
    val restoreApns: List<Apn> = emptyList(),
    val reason: String = ""
)

/**
 * Pure decision logic for APN auto-guard. Manager executes the plan (root provider
 * calls); this object has no Android dependencies so every branch is unit-tested.
 */
object ApnGuard {
    fun decide(
        list: List<Apn>,
        preferredId: Long,
        target: ApnTarget,
        backup: List<Apn> = emptyList(),
        currentNumeric: String = ""
    ): GuardPlan {
        val t = target.copy(
            name = target.name.trim(),
            apn = target.apn.trim(),
            type = target.type.trim(),
            numeric = target.numeric.trim()
        )
        if (!t.configured()) return GuardPlan(GuardAction.FAILED, reason = "Target guard APN belum diatur")
        val cur = currentNumeric.trim()
        if (t.numeric.isNotEmpty() && cur.isNotEmpty() && t.numeric != cur) {
            return GuardPlan(GuardAction.NONE, reason = "SIM/numeric berbeda (target ${t.numeric}, sekarang $cur)")
        }
        val effectiveNumeric = t.numeric.ifEmpty { cur }
        if (effectiveNumeric.isEmpty()) {
            return GuardPlan(GuardAction.NONE, reason = "Numeric SIM belum tersedia")
        }

        val targetApn = Apn(
            name = t.name,
            apn = t.apn,
            numeric = effectiveNumeric,
            mcc = effectiveNumeric.take(3),
            mnc = effectiveNumeric.drop(3),
            type = t.type.ifBlank { Apn.DEFAULT_TYPE }
        ).normalized(effectiveNumeric)
        val errors = targetApn.validate()
        if (errors.isNotEmpty()) {
            return GuardPlan(GuardAction.FAILED, reason = "Target tidak valid: ${errors.joinToString("; ")}")
        }

        val preferred = list.firstOrNull { it.id == preferredId }
        if (preferred != null && preferred.matchesTarget(t) &&
            (preferred.numeric.isBlank() || preferred.numeric == effectiveNumeric)
        ) {
            return GuardPlan(GuardAction.NONE, reason = "Preferred APN sudah sesuai target")
        }

        val candidates = list.filter { it.numeric.isBlank() || it.numeric == effectiveNumeric }
        val existing = candidates.firstOrNull { it.matchesTarget(t) }
        if (existing != null) {
            return GuardPlan(
                GuardAction.SELECT_EXISTING,
                existing.id,
                existing,
                reason = "APN target ditemukan (id=${existing.id})"
            )
        }

        val backupMatch = backup.firstOrNull {
            it.matchesTarget(t) && (it.numeric.isBlank() || it.numeric == effectiveNumeric)
        }
        if (backupMatch != null) {
            val siblings = backup
                .filter { it.numeric.isBlank() || it.numeric == effectiveNumeric }
                .map { it.copy(numeric = if (it.numeric.isBlank()) effectiveNumeric else it.numeric) }
            return GuardPlan(
                GuardAction.RESTORE_BACKUP,
                -1L,
                backupMatch.copy(numeric = effectiveNumeric),
                siblings,
                "APN target ada di backup"
            )
        }

        return GuardPlan(
            GuardAction.INSERT_TARGET,
            -1L,
            targetApn,
            emptyList(),
            "APN target dibuat baru"
        )
    }
}
