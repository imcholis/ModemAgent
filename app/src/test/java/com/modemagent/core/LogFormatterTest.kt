package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogFormatterTest {
    @Test
    fun hidesConfigDumpAndLoggerInitNoise() {
        assertNull(LogFormatter.friendly("CFG", "config updated (hosts=[104.18.1.198, 1.1.1.1], interval=10000ms, fails=2)"))
        assertNull(LogFormatter.friendly("LOG", "logger initialised file=/data/agent.log"))
        assertNull(LogFormatter.friendly("CFG", "hosts=[1.1.1.1] interval=10000ms fails=2"))
    }

    @Test
    fun rewritesProbeConnectLineWithoutRawHost() {
        assertEquals("Internet terhubung · 38 ms", LogFormatter.friendly("PROBE", "Terhubung ke 104.18.1.198 · 38 ms"))
    }

    @Test
    fun stripsTechnicalTokensFromFriendlyMessages() {
        assertEquals("Sharing USB aktif · USB siap", LogFormatter.friendly("TETHER", "Sharing USB aktif · rndis0 siap"))
        assertEquals("Percobaan pemulihan gagal: waktu habis", LogFormatter.friendly("REFRESH", "Percobaan pemulihan gagal: timeout"))
    }

    @Test
    fun keepsReadableIndonesianMessages() {
        assertEquals("Agent dimulai · mode pemantauan", LogFormatter.friendly("AGENT", "Agent dimulai · mode pemantauan"))
        assertEquals("APN utama: Telkomsel Internet", LogFormatter.friendly("APN", "APN utama: Telkomsel Internet (internet)"))
    }

    @Test
    fun mapsTagLabels() {
        assertEquals("Auto Mode Pesawat", LogFormatter.tagLabel("AIRPLANE"))
        assertEquals("Sharing USB", LogFormatter.tagLabel("TETHER"))
        assertEquals("Pemulihan", LogFormatter.tagLabel("REFRESH"))
    }
}
