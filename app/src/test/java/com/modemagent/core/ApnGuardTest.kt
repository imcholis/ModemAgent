package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApnGuardTest {
    private val target = ApnTarget("Telkomsel Internet", "internet", "default,supl", "51010")
    private val matching = Apn(id = 5, name = "Telkomsel Internet", apn = "internet", numeric = "51010", mcc = "510", mnc = "10")
    private val other = Apn(id = 2, name = "Telkomsel MMS", apn = "mms", numeric = "51010", mcc = "510", mnc = "10", type = "mms")

    @Test
    fun preferredAlreadyMatchesIsNone() {
        val p = ApnGuard.decide(listOf(matching, other), 5L, target, emptyList(), "51010")
        assertEquals(GuardAction.NONE, p.action)
        assertTrue(p.reason.contains("sudah sesuai"))
    }

    @Test
    fun existingTargetIsSelected() {
        val p = ApnGuard.decide(listOf(matching, other), 2L, target, emptyList(), "51010")
        assertEquals(GuardAction.SELECT_EXISTING, p.action)
        assertEquals(5L, p.apnId)
        assertEquals("internet", p.apn?.apn)
    }

    @Test
    fun missingTargetRestoredFromBackup() {
        val backupTarget = matching.copy(id = 9, preferred = true)
        val backupOther = other.copy(id = 10)
        val p = ApnGuard.decide(listOf(other), 2L, target, listOf(backupTarget, backupOther), "51010")
        assertEquals(GuardAction.RESTORE_BACKUP, p.action)
        assertEquals("internet", p.apn?.apn)
        assertEquals(2, p.restoreApns.size)
    }

    @Test
    fun missingEverywhereInsertsTarget() {
        val p = ApnGuard.decide(emptyList(), -1L, target, emptyList(), "51010")
        assertEquals(GuardAction.INSERT_TARGET, p.action)
        assertEquals("51010", p.apn?.numeric)
        assertEquals("510", p.apn?.mcc)
        assertEquals("10", p.apn?.mnc)
        assertTrue(p.apn!!.validate().isEmpty())
    }

    @Test
    fun differentSimDoesNotTouchApn() {
        val p = ApnGuard.decide(listOf(matching), 2L, target, emptyList(), "51011")
        assertEquals(GuardAction.NONE, p.action)
        assertTrue(p.reason.contains("berbeda"))
    }

    @Test
    fun unconfiguredTargetFails() {
        val p = ApnGuard.decide(emptyList(), -1L, ApnTarget(), emptyList(), "51010")
        assertEquals(GuardAction.FAILED, p.action)
        assertTrue(p.reason.contains("belum diatur"))
    }

    @Test
    fun blankNumericWaitsInsteadOfFailing() {
        val p = ApnGuard.decide(emptyList(), -1L, target.copy(numeric = ""), emptyList(), "")
        assertEquals(GuardAction.NONE, p.action)
        assertTrue(p.reason.contains("Numeric SIM"))
    }

    @Test
    fun invalidTargetFailsValidation() {
        val p = ApnGuard.decide(emptyList(), -1L, target.copy(apn = "bad apn!"), emptyList(), "51010")
        assertEquals(GuardAction.FAILED, p.action)
        assertTrue(p.reason.contains("tidak valid"))
    }

    @Test
    fun emptyTargetNumericUsesCurrentSim() {
        val p = ApnGuard.decide(emptyList(), -1L, ApnTarget("New APN", "newapn", "", ""), emptyList(), "51011")
        assertEquals(GuardAction.INSERT_TARGET, p.action)
        assertEquals("51011", p.apn?.numeric)
        assertEquals("default,supl", p.apn?.type)
        assertFalse(p.apn!!.validate().isNotEmpty())
    }
}
