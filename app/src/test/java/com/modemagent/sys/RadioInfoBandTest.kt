package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioInfoBandTest {
    @Test
    fun lteNameFamily() {
        assertTrue(RadioInfo.isLteName("LTE"))
        assertTrue(RadioInfo.isLteName("LTE+"))
        assertFalse(RadioInfo.isLteName("3G"))
        assertFalse(RadioInfo.isLteName("H+"))
        assertFalse(RadioInfo.isLteName(""))
    }

    @Test
    fun earfcnToBand() {
        assertEquals(1, RadioInfo.lteBandFromEarfcn(100))
        assertEquals(2, RadioInfo.lteBandFromEarfcn(800))
        assertEquals(3, RadioInfo.lteBandFromEarfcn(1650))
        assertEquals(4, RadioInfo.lteBandFromEarfcn(2000))
        assertEquals(8, RadioInfo.lteBandFromEarfcn(3600))
        assertEquals(40, RadioInfo.lteBandFromEarfcn(39000))
        assertEquals(41, RadioInfo.lteBandFromEarfcn(40500))
        assertNull(RadioInfo.lteBandFromEarfcn(15000))
        assertEquals("B3", RadioInfo.lteBandLabel(1650))
        assertNull(RadioInfo.lteBandLabel(15000))
    }
}
