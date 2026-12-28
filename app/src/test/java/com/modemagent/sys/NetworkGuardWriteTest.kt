package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkGuardWriteTest {
    @Test
    fun setModeFailsWhenWriteFails() {
        val r = NetworkGuard.setMode(
            mode = 11,
            read = { mapOf("preferred_network_mode" to 9) },
            run = { Shell.Result(1, "settings: denied") }
        )
        assertFalse(r.ok)
        assertTrue("error=${r.error}", r.error.contains("Gagal menulis"))
        assertTrue(r.changes.isEmpty())
    }

    @Test
    fun setModeFailsWhenReadbackDoesNotMatch() {
        val r = NetworkGuard.setMode(
            mode = 11,
            read = { mapOf("preferred_network_mode" to 9) },
            run = { Shell.Result(0, "") }
        )
        assertFalse(r.ok)
        assertTrue("error=${r.error}", r.error.contains("Verifikasi"))
    }

    @Test
    fun setModeVerifiesChanges() {
        var mode = 9
        val commands = ArrayList<String>()
        val r = NetworkGuard.setMode(
            mode = 11,
            read = { mapOf("preferred_network_mode" to mode, "preferred_network_mode1" to 11) },
            run = { cmd ->
                commands.add(cmd)
                if (cmd.endsWith("preferred_network_mode 11")) mode = 11
                Shell.Result(0, "")
            }
        )
        assertTrue(r.ok)
        assertEquals(1, r.changes.size)
        assertEquals(listOf("settings put global preferred_network_mode 11"), commands)
    }

    @Test
    fun setModeWritesDefaultKeyWhenNoKeysPresent() {
        val state = HashMap<String, Int?>()
        val r = NetworkGuard.setMode(
            mode = 11,
            read = { state.toMap() },
            run = { cmd ->
                if (cmd == "settings put global preferred_network_mode 11") state["preferred_network_mode"] = 11
                Shell.Result(0, "")
            }
        )
        assertTrue(r.ok)
        assertEquals(11, state["preferred_network_mode"])
        assertFalse(r.changes.isEmpty())
    }

    @Test
    fun setModeNoopWhenAlreadyTarget() {
        val commands = ArrayList<String>()
        val r = NetworkGuard.setMode(
            mode = 9,
            read = { mapOf("preferred_network_mode" to 9, "preferred_network_mode1" to 9) },
            run = { cmd ->
                commands.add(cmd)
                Shell.Result(0, "")
            }
        )
        assertTrue(r.ok)
        assertTrue(r.changes.isEmpty())
        assertTrue("tidak perlu menulis bila sudah sesuai: $commands", commands.isEmpty())
    }

    @Test
    fun rejectsOutOfRangeMode() {
        val r = NetworkGuard.setMode(99, read = { emptyMap() }, run = { Shell.Result(0, "") })
        assertFalse(r.ok)
        assertTrue(r.changes.isEmpty())
    }

    @Test
    fun enforceFailsWhenWriteFails() {
        val r = NetworkGuard.enforce(
            lteGuardEnabled = true,
            preferredMode = 11,
            dataSimIndex = -1,
            readModes = { mapOf("preferred_network_mode" to 9) },
            readSim = { null },
            run = { Shell.Result(1, "settings: denied") }
        )
        assertFalse(r.ok)
        assertTrue("error=${r.error}", r.error.contains("Gagal menulis"))
        assertTrue(r.changes.isEmpty())
    }

    @Test
    fun enforceFailsWhenReadbackMismatches() {
        val r = NetworkGuard.enforce(
            lteGuardEnabled = true,
            preferredMode = 11,
            dataSimIndex = -1,
            readModes = { mapOf("preferred_network_mode" to 9) },
            readSim = { null },
            run = { Shell.Result(0, "") }
        )
        assertFalse(r.ok)
        assertTrue("error=${r.error}", r.error.contains("Verifikasi"))
    }

    @Test
    fun enforceVerifiesModeAndSim() {
        var mode = 9
        var sim: Int? = null
        val r = NetworkGuard.enforce(
            lteGuardEnabled = true,
            preferredMode = 11,
            dataSimIndex = 0,
            readModes = { mapOf("preferred_network_mode" to mode) },
            readSim = { sim },
            run = { cmd ->
                if (cmd.endsWith("preferred_network_mode 11")) mode = 11
                if (cmd.endsWith("multi_sim_data_call 0")) sim = 0
                Shell.Result(0, "")
            }
        )
        assertTrue("error=${r.error}", r.ok)
        assertEquals(2, r.changes.size)
        assertEquals(11, mode)
        assertEquals(0, sim)
    }
}
