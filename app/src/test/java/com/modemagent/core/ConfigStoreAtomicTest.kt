package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ConfigStoreAtomicTest {
    @Test
    fun writeTextAtomicReplacesContentAndLeavesNoTempFile() {
        val dir = Files.createTempDirectory("modemagent-cfg").toFile()
        try {
            val f = File(dir, "config.json")
            ConfigStore.writeTextAtomic(f, "{\"v\":1}")
            assertEquals("{\"v\":1}", f.readText(Charsets.UTF_8))
            ConfigStore.writeTextAtomic(f, "{\"v\":2}")
            assertEquals("{\"v\":2}", f.readText(Charsets.UTF_8))
            assertFalse("file sementara tidak boleh tertinggal", File(dir, "config.json.tmp").exists())
            assertTrue(dir.listFiles()!!.none { it.name.contains(".tmp") })
        } finally {
            dir.deleteRecursively()
        }
    }
}
