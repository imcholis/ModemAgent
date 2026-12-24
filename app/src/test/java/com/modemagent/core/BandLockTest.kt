package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BandLockTest {
    @Test
    fun parseCsvNormalizesFiltersAndSorts() {
        assertEquals(listOf(3, 8, 40), BandLock.parseCsv(" 40, 8 ,3,3,abc,0,99 "))
        assertEquals(listOf(1), BandLock.parseCsv("1"))
        assertTrue(BandLock.parseCsv("").isEmpty())
        assertEquals("3,8,40", BandLock.csv(listOf(40, 3, 8, 3)))
        assertEquals("3,8", BandLock.normalizeCsv("8;3;8"))
    }

    @Test
    fun validateBands() {
        assertTrue(BandLock.validateBands(listOf(3, 8)).isEmpty())
        assertTrue(BandLock.validateBands(emptyList()).isNotEmpty())
        assertTrue(BandLock.validateBands(listOf(0)).isNotEmpty())
        assertTrue(BandLock.validateBands(listOf(72)).isNotEmpty())
        assertTrue(BandLock.validateBands(listOf(3, 3)).isNotEmpty())
    }

    @Test
    fun maskAndHex() {
        assertNull(BandLock.toMask(listOf(65)))
        assertEquals(0L, BandLock.toMask(emptyList()))
        assertEquals(1L, BandLock.toMask(listOf(1)))
        assertEquals(0x104L, BandLock.toMask(listOf(3, 9)))
        assertEquals("0x104", BandLock.maskHex(listOf(3, 9)))
        assertNull(BandLock.maskHex(listOf(70)))
    }

    @Test
    fun bandNumberAndServingAllowed() {
        assertEquals(3, BandLock.bandNumberOf("B3"))
        assertEquals(40, BandLock.bandNumberOf("LTE B40"))
        assertEquals(8, BandLock.bandNumberOf("8"))
        assertNull(BandLock.bandNumberOf("?"))
        assertNull(BandLock.bandNumberOf(""))
        assertTrue(BandLock.servingAllowed("B3", listOf(3, 8)))
        assertFalse(BandLock.servingAllowed("B40", listOf(3, 8)))
        assertTrue(BandLock.servingAllowed("", listOf(3, 8)))
        assertTrue(BandLock.servingAllowed("B40", emptyList()))
    }

    @Test
    fun labelAndPresets() {
        assertEquals("Semua band", BandLock.label(emptyList()))
        assertEquals("B3, B8", BandLock.label(listOf(8, 3)))
        assertTrue(BandPresets.ALL.first().bands.isEmpty())
        for (p in BandPresets.ALL) {
            val errs = BandLock.validateBands(p.bands)
            if (p.bands.isEmpty()) assertTrue(errs.isNotEmpty()) else assertTrue("${p.label}: $errs", errs.isEmpty())
        }
        assertTrue(BandPresets.ALL.any { it.bands == listOf(3, 8) })
    }

    @Test
    fun guardDecision() {
        assertEquals(BandGuardAction.NONE, BandGuard.decideGuard(false, listOf(3, 8), "B40"))
        assertEquals(BandGuardAction.NONE, BandGuard.decideGuard(true, emptyList(), "B40"))
        assertEquals(BandGuardAction.NONE, BandGuard.decideGuard(true, listOf(3, 8), "B3"))
        assertEquals(BandGuardAction.APPLY, BandGuard.decideGuard(true, listOf(3, 8), "B40"))
        assertEquals(BandGuardAction.NONE, BandGuard.decideGuard(true, listOf(3, 8), ""))
    }

    @Test
    fun failSafeDecision() {
        assertFalse(BandGuard.shouldFailSafeRevert(false, listOf(3), 1000, 99999, 30000, false))
        assertFalse(BandGuard.shouldFailSafeRevert(true, emptyList(), 1000, 99999, 30000, false))
        assertFalse(BandGuard.shouldFailSafeRevert(true, listOf(3), 0, 99999, 30000, false))
        assertFalse(BandGuard.shouldFailSafeRevert(true, listOf(3), 1000, 30999, 30000, false))
        assertFalse(BandGuard.shouldFailSafeRevert(true, listOf(3), 1000, 99999, 30000, true))
        assertFalse(BandGuard.shouldFailSafeRevert(true, listOf(3), 1000, 99999, 30000, null))
        assertTrue(BandGuard.shouldFailSafeRevert(true, listOf(3), 1000, 31000, 30000, false))
    }

    @Test
    fun ratLabels() {
        assertEquals("4G saja (LTE)", BandRat.label(11))
        assertEquals("Otomatis (4G/3G/2G)", BandRat.label(9))
        assertTrue(BandRat.label(21).contains("21"))
        assertTrue(BandRat.OPTIONS.any { it.first == 2 })
    }
}
