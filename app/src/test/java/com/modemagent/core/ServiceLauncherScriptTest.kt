package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class ServiceLauncherScriptTest {
    @Test fun assetMatchesScriptSource() {
        val asset = File("src/main/assets/01-modem-agent.sh")
        val script = File("../scripts/01-modem-agent.sh")
        assertFalse("asset missing: ${asset.absolutePath}", !asset.exists())
        assertFalse("script missing: ${script.absolutePath}", !script.exists())
        val a = asset.readText(Charsets.UTF_8).replace("\r\n", "\n").trimEnd()
        val b = script.readText(Charsets.UTF_8).replace("\r\n", "\n").trimEnd()
        assertEquals("asset service.d harus sinkron dengan scripts/01-modem-agent.sh", b, a)
    }
}
