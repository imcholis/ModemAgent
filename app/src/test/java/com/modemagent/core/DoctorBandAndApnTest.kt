package com.modemagent.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoctorBandAndApnTest {
    @Test
    fun bandCheckDoesNotPassOnQuestionMark() {
        val c = Doctor.bandCheck(
            networkType = "?",
            servingBand = "",
            earfcn = Int.MIN_VALUE,
            signalLevel = 3,
            signalDbm = -89
        )
        assertFalse("rat=? tidak boleh PASS", c.pass)
        assertFalse("detail tidak boleh memuat rat=?", c.detail.contains("rat=?"))
        assertTrue(c.detail.contains("rat=-"))
        assertTrue(c.detail.contains("band=-"))
    }

    @Test
    fun bandCheckPassesWithKnownNetworkOrBand() {
        val c = Doctor.bandCheck("LTE", "", 1650, 3, -89)
        assertTrue(c.pass)
        assertTrue(c.detail.contains("rat=LTE"))
        assertTrue(c.detail.contains("earfcn=1650"))
        val byBand = Doctor.bandCheck("?", "B3", Int.MIN_VALUE, 2, -101)
        assertTrue(byBand.pass)
        assertTrue(byBand.detail.contains("band=B3"))
        assertFalse(byBand.detail.contains("rat=?"))
    }

    @Test
    fun apnGuardPassRequiresActiveMatchingTarget() {
        assertTrue(
            Doctor.apnGuardPass(
                GuardPlan(GuardAction.NONE, reason = "Preferred APN sudah sesuai target"),
                apnCount = 3,
                numeric = "51010"
            )
        )
        assertFalse(
            "SIM berbeda bukan berarti guard aktif",
            Doctor.apnGuardPass(
                GuardPlan(GuardAction.NONE, reason = "SIM/numeric berbeda (target 51010, sekarang 51011)"),
                apnCount = 3,
                numeric = "51011"
            )
        )
        assertFalse(
            Doctor.apnGuardPass(
                GuardPlan(GuardAction.NONE, reason = "Preferred APN sudah sesuai target"),
                apnCount = 0,
                numeric = "51010"
            )
        )
        assertFalse(
            Doctor.apnGuardPass(
                GuardPlan(GuardAction.SELECT_EXISTING, reason = "APN target ditemukan"),
                apnCount = 3,
                numeric = "51010"
            )
        )
    }
}
