package com.modemagent.sys

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbHealthTest {
    @Test
    fun disableResetsPropertyAndRestartsAdbd() {
        var prop = "5555"
        var listening = true
        val cmds = ArrayList<String>()
        val ok = AdbHealth.disableTcp(
            prop = { prop },
            runShell = { cmd, _ ->
                cmds.add(cmd)
                if (cmd == "setprop service.adb.tcp.port -1") prop = "-1"
                if (cmd == "stop adbd; start adbd") listening = false
                Shell.Result(0, "")
            },
            listening = { listening },
            sleepMs = {}
        )
        assertTrue(ok)
        assertTrue(cmds.contains("setprop service.adb.tcp.port -1"))
        assertTrue(cmds.contains("stop adbd; start adbd"))
        assertFalse(listening)
    }

    @Test
    fun disableIsNoopWhenAlreadyOff() {
        val cmds = ArrayList<String>()
        val ok = AdbHealth.disableTcp(
            prop = { "-1" },
            runShell = { cmd, _ -> cmds.add(cmd); Shell.Result(0, "") },
            listening = { false },
            sleepMs = {}
        )
        assertTrue(ok)
        assertTrue(cmds.isEmpty())
    }

    @Test
    fun disableReportsFailureWhenListenerStillOpen() {
        val cmds = ArrayList<String>()
        val ok = AdbHealth.disableTcp(
            prop = { "5555" },
            runShell = { cmd, _ -> cmds.add(cmd); Shell.Result(0, "") },
            listening = { true },
            sleepMs = {}
        )
        assertFalse(ok)
        assertTrue(cmds.contains("stop adbd; start adbd"))
    }
}
