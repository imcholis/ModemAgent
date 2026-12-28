package com.modemagent.core

import com.modemagent.sys.Shell
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TakeoverScanTest {
    @Test
    fun renamedModifiedScriptIsDetectedByContent() {
        assertTrue(Takeover.isConflictScript("auto", "#!/system/bin/sh\nsvc data disable\n"))
        assertTrue(Takeover.isConflictScript("fix4g.sh", "iptables -t mangle -A POSTROUTING -j TTL --ttl-set 65"))
        assertTrue(Takeover.isConflictScript("modem.sh", "settings put global mobile_data 0"))
        assertTrue(Takeover.isConflictScript("x.sh", "setprop sys.usb.config rndis,adb"))
        assertTrue(Takeover.isConflictScript("x.sh", "ip rule add from all lookup main"))
    }

    @Test
    fun unrelatedScriptIsNotConflict() {
        assertFalse(Takeover.isConflictScript("hello.sh", "#!/system/bin/sh\necho halo\n"))
        assertFalse(Takeover.isConflictScript("90userinit", "log -p i -t userinit \"Executing /data/local/userinit.sh\""))
    }

    @Test
    fun scanCoversStorageAndInitDirs() {
        val files = mapOf(
            "/data/adb/service.d/01-modem-agent.sh" to "am startservice -n com.modemagent/.core.AgentService",
            "/system/etc/init.d/00banner" to "log -p i -t cm Welcome",
            "/system/etc/init.d/90userinit" to "/system/bin/sh /data/local/userinit.sh\nsetprop cm.userinit.active 1",
            "/data/local/tmp/auto" to "#!/system/bin/sh\nsvc data disable\n",
            "/sdcard/fix.sh" to "#!/system/bin/sh\niptables -t mangle -A POSTROUTING -j TTL --ttl-set 65\n",
            "/sdcard/notes.txt" to "tether catatan biasa",
            "/sdcard/Download/modem_new.sh" to "settings put global mobile_data 0\n",
            "/data/local/userinit.sh" to "#!/system/bin/sh\nsvc wifi disable\n"
        )
        val listings = mapOf(
            "/data/adb/service.d" to "01-modem-agent.sh",
            "/system/etc/init.d" to "00banner\n90userinit",
            "/data/local/tmp" to "auto",
            "/sdcard" to "fix.sh\nnotes.txt",
            "/sdcard/Download" to "modem_new.sh"
        )
        val dirRegex = Regex("ls -1 '([^']+)'")

        val result = Takeover.scan(
            runShell = { cmd, _ ->
                val dir = dirRegex.find(cmd)?.groupValues?.getOrNull(1)
                when {
                    cmd == "id -u" -> Shell.Result(0, "0")
                    dir != null && listings.containsKey(dir) -> Shell.Result(0, listings.getValue(dir))
                    dir != null -> Shell.Result(1, "")
                    cmd.startsWith("ls -d /data/adb/modules/acc") -> Shell.Result(1, "")
                    cmd.startsWith("pm list packages") -> Shell.Result(0, "package:com.arlosoft.macrodroid\npackage:it.barbaro.aut")
                    cmd.startsWith("settings get global airplane_mode_radios") -> Shell.Result(0, Takeover.DEFAULT_RADIOS)
                    else -> Shell.Result(1, "")
                }
            },
            readFile = { files[it] },
            exists = { false }
        )
        val ids = result.map { it.id }.toSet()
        assertTrue(ids.contains("file:/data/local/tmp/auto"))
        assertTrue(ids.contains("file:/sdcard/fix.sh"))
        assertTrue(ids.contains("file:/sdcard/Download/modem_new.sh"))
        assertTrue(ids.contains("file:/data/local/userinit.sh"))
        assertTrue(ids.contains("package:com.arlosoft.macrodroid"))
        assertTrue(ids.contains("package:it.barbaro.aut"))
        assertFalse(ids.contains("file:/data/adb/service.d/01-modem-agent.sh"))
        assertFalse(ids.contains("file:/system/etc/init.d/00banner"))
        assertFalse(ids.contains("file:/system/etc/init.d/90userinit"))
        assertFalse(ids.contains("file:/sdcard/notes.txt"))
    }

    @Test
    fun scanOutcomeReportsMissingRootInsteadOfClean() {
        val outcome = Takeover.scanOutcome(
            runShell = { _, _ -> Shell.Result(-1, "su: not found") },
            readFile = { null },
            exists = { false }
        )
        assertFalse(outcome.ok)
        assertTrue(outcome.error.isNotBlank())
        assertTrue(outcome.conflicts.isEmpty())
    }

    @Test
    fun scanOutcomeReportsShellFailureDuringScan() {
        val outcome = Takeover.scanOutcome(
            runShell = { cmd, _ ->
                if (cmd == "id -u") Shell.Result(0, "0") else Shell.Result(-2, "timeout")
            },
            readFile = { null },
            exists = { false }
        )
        assertFalse(outcome.ok)
        assertTrue(outcome.error.contains("shell"))
    }
}
