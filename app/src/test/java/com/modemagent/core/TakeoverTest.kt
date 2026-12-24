package com.modemagent.core

import com.modemagent.sys.Shell
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TakeoverTest {
    private val source = "/data/adb/service.d/old.sh"
    private val backup = "/data/local/tmp/modemagent-backup/20260101-000000/old.sh"

    @Test
    fun moveConflictFileDoesNotDeleteWhenBackupFails() {
        val commands = ArrayList<String>()
        val existing = mutableSetOf(source)
        val msg = Takeover.moveConflictFile(
            path = source,
            backupPath = backup,
            title = "Script lama",
            runShell = { cmd, _ ->
                commands.add(cmd)
                if (cmd.startsWith("cp ")) Shell.Result(1, "cp: read-only") else Shell.Result(0, "")
            },
            exists = { it in existing }
        )
        assertTrue("tidak boleh ada rm saat backup gagal: $commands", commands.none { it.startsWith("rm ") })
        assertTrue("harus melaporkan GAGAL backup: $msg", msg.contains("GAGAL backup"))
        assertTrue("harus menyatakan file tidak dihapus: $msg", msg.contains("tidak dihapus"))
    }

    @Test
    fun moveConflictFileRequiresVerifiedBackupBeforeDelete() {
        val commands = ArrayList<String>()
        val existing = mutableSetOf(source)
        val msg = Takeover.moveConflictFile(
            path = source,
            backupPath = backup,
            title = "Script lama",
            runShell = { cmd, _ ->
                commands.add(cmd)
                Shell.Result(0, "")
            },
            exists = { it in existing }
        )
        assertTrue("backup yang tidak terverifikasi tidak boleh diikuti rm: $commands", commands.none { it.startsWith("rm ") })
        assertTrue(msg.contains("GAGAL backup"))
    }

    @Test
    fun moveConflictFileSucceedsAfterCopyAndDelete() {
        val commands = ArrayList<String>()
        val existing = mutableSetOf(source)
        val msg = Takeover.moveConflictFile(
            path = source,
            backupPath = backup,
            title = "Script lama",
            runShell = { cmd, _ ->
                commands.add(cmd)
                if (cmd.startsWith("cp ")) existing.add(backup)
                if (cmd.startsWith("rm ")) existing.remove(source)
                Shell.Result(0, "")
            },
            exists = { it in existing }
        )
        assertTrue(commands.any { it.startsWith("cp ") })
        assertTrue(commands.any { it.startsWith("rm ") })
        assertFalse(existing.contains(source))
        assertTrue(msg.contains("DIPINDAH"))
    }

    @Test
    fun moveConflictFileReportsDeleteFailureKeepingBackup() {
        val existing = mutableSetOf(source)
        val msg = Takeover.moveConflictFile(
            path = source,
            backupPath = backup,
            title = "Script lama",
            runShell = { cmd, _ ->
                if (cmd.startsWith("cp ")) existing.add(backup)
                Shell.Result(0, "")
            },
            exists = { it in existing }
        )
        assertTrue(msg.contains("GAGAL hapus"))
        assertTrue(msg.contains("backup"))
    }

    @Test
    fun disableModuleVerifiesFlagCreation() {
        val existing = mutableSetOf("/data/adb/modules/acc")
        val failed = Takeover.disableModule(
            path = "/data/adb/modules/acc",
            runShell = { _, _ -> Shell.Result(0, "") },
            exists = { it in existing }
        )
        assertTrue(failed.contains("GAGAL disable modul"))
        val ok = Takeover.disableModule(
            path = "/data/adb/modules/acc",
            runShell = { cmd, _ ->
                if (cmd.startsWith("touch ")) existing.add("/data/adb/modules/acc/disable")
                Shell.Result(0, "")
            },
            exists = { it in existing }
        )
        assertTrue(ok.contains("DISABLE modul"))
    }

    @Test
    fun targetAllowlistRejectsTrailingSlashAndDotSegments() {
        assertFalse(Takeover.isAllowedTarget("file", "/data/adb/service.d/"))
        assertFalse(Takeover.isAllowedTarget("module", "/data/adb/modules/acc/"))
        assertFalse(Takeover.isAllowedTarget("file", "/sdcard/."))
        assertFalse(Takeover.isAllowedTarget("file", "/sdcard/./old.sh"))
        assertFalse(Takeover.isAllowedTarget("file", "/data/adb/service.d/./old.sh"))
        assertTrue(Takeover.isAllowedTarget("file", "/data/adb/service.d/old.sh"))
        assertTrue(Takeover.isAllowedTarget("file", "/data/local/userinit.sh"))
        assertFalse(Takeover.isAllowedTarget("file", "/data/local/other.sh"))
    }
}
