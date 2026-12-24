package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApnPresetsTest {
    @Test
    fun everyPresetIsValidAndMapsNumeric() {
        assertTrue(ApnPresets.ALL.isNotEmpty())
        for (p in ApnPresets.ALL) {
            assertTrue(p.numeric.matches(Regex("^\\d{5,6}$")))
            val apn = p.toApn().normalized()
            assertEquals(p.numeric, apn.numeric)
            assertEquals(p.numeric.take(3), apn.mcc)
            assertEquals(p.numeric.drop(3), apn.mnc)
            assertTrue("preset ${p.operator} invalid: ${apn.validate()}", apn.validate().isEmpty())
        }
    }

    @Test
    fun lookupByNumeric() {
        assertEquals(listOf("Telkomsel"), ApnPresets.forNumeric("51010").map { it.operator })
        assertEquals(listOf("XL Axiata"), ApnPresets.forNumeric(" 51011 ").map { it.operator })
        assertTrue(ApnPresets.forNumeric("99999").isEmpty())
        assertTrue(ApnPresets.forNumeric("").isEmpty())
        assertEquals("", ApnPresets.operatorOf("99999"))
        assertEquals("Telkomsel", ApnPresets.operatorOf("51010"))
        assertTrue(ApnPresets.operators().contains("Smartfren"))
    }

    @Test
    fun presetsHaveExpectedApnValues() {
        assertEquals("internet", ApnPresets.forNumeric("51010").first().apn)
        assertEquals("indosatgprs", ApnPresets.forNumeric("51001").first().apn)
        assertEquals("3gprs", ApnPresets.forNumeric("51089").first().apn)
        assertFalse(ApnPresets.forNumeric("51009").isEmpty())
    }
}
