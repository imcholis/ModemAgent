package com.modemagent.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoctorRadioTest {
    @Test
    fun unknownNetworkTypeWithSignalDoesNotPassOrShowQuestionMark() {
        val c = Doctor.radioCheck(
            netType = 0,
            telephonyOperator = "",
            stateNet = "?",
            stateOp = "",
            signalLevel = 3,
            signalDbm = -89
        )
        assertFalse(c.pass)
        assertTrue(c.detail.contains("op=-"))
        assertTrue(c.detail.contains("net=-"))
        assertFalse(c.detail.contains("net=?"))
        assertTrue(c.detail.contains("signal=●●●○ (-89 dBm)"))
    }

    @Test
    fun cachedNetworkStatePassesWhenTelephonyUnavailable() {
        val c = Doctor.radioCheck(
            netType = 0,
            telephonyOperator = "",
            stateNet = "LTE",
            stateOp = "Telkomsel",
            signalLevel = 3,
            signalDbm = -89
        )
        assertTrue(c.pass)
        assertTrue(c.detail.contains("op=Telkomsel"))
        assertTrue(c.detail.contains("net=LTE"))
    }

    @Test
    fun telephonyNetworkOverridesUnknownCachedState() {
        val c = Doctor.radioCheck(
            netType = 13,
            telephonyOperator = "Indosat",
            stateNet = "?",
            stateOp = "",
            signalLevel = 2,
            signalDbm = -101
        )
        assertTrue(c.pass)
        assertTrue(c.detail.contains("op=Indosat"))
        assertTrue(c.detail.contains("net=LTE"))
        assertFalse(c.detail.contains("net=?"))
    }
}
