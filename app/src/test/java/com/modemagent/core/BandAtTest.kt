package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BandAtTest {
    @Test
    fun buildsCommandsFromTemplates() {
        assertEquals("AT+EBAND=3,8,40,0x104", BandAt.buildCommand("AT+EBAND={bands},*", listOf(3, 8, 40))?.replace("*", "0x104"))
        assertEquals("AT+X=0x104", BandAt.buildCommand("AT+X={hexmask}", listOf(3, 9)))
        assertEquals("AT+M=260", BandAt.buildCommand("AT+M={mask}", listOf(3, 9)))
        assertEquals("AT+Q", BandAt.buildCommand(" AT+Q ", listOf(3)))
        assertNull(BandAt.buildCommand("", listOf(3)))
        assertNull(BandAt.buildCommand("AT\nQUERY", listOf(3)))
        assertTrue(BandAt.isValidTemplate("AT+EBAND={bands}"))
        assertFalse(BandAt.isValidTemplate(""))
    }

    @Test
    fun parsesEemginfoLikeResponses() {
        val raw = "AT+EEMGINFO?\r\n+EEMGINFO: LTE,BAND:3,EARFCN=1650,RSRP:-95\r\nOK\r\n"
        val info = BandAt.parseInfoResponse(raw)
        assertEquals("LTE", info.rat)
        assertEquals(3, info.band)
        assertEquals(1650, info.earfcn)
    }

    @Test
    fun parserToleratesGarbageAndOtherRats() {
        val info = BandAt.parseInfoResponse("noise\nRAT=WCDMA B8 ch: 3600\nOK")
        assertEquals("WCDMA", info.rat)
        assertEquals(8, info.band)
        assertEquals(3600, info.earfcn)
        val gsm = BandAt.parseInfoResponse("GSM band=900")
        assertEquals("GSM", gsm.rat)
        val empty = BandAt.parseInfoResponse("garbage")
        assertEquals("", empty.rat)
        assertNull(empty.band)
        assertNull(empty.earfcn)
    }

    @Test
    fun successResponseDetection() {
        assertTrue(BandAt.isSuccessResponse("OK"))
        assertTrue(BandAt.isSuccessResponse("+EEMGINFO: ..."))
        assertFalse(BandAt.isSuccessResponse("ERROR"))
        assertFalse(BandAt.isSuccessResponse("+CME ERROR: 100"))
        assertFalse(BandAt.isSuccessResponse("NO CARRIER"))
        assertFalse(BandAt.isSuccessResponse(""))
    }
}
