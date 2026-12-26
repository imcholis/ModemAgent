package com.modemagent.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.modemagent.core.AgentState
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.sys.RadioInfo
import com.modemagent.ui.manager.AdbRemoteActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config as RoboConfig
import java.time.Duration

/** UI tests for the remote scrcpy instructions and warnings in ADB & Remote. */
@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class AdbRemoteUiTest {

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        ConfigStore.init(ctx)
        ConfigStore.update(Config.DEFAULTS.copy(adbTcpPort = 5555, techMode = false))
        AgentState.rootAvailable = null
        AgentState.adbEnabled = true
        AgentState.adbdRunning = true
        AgentState.adbTcpPort = 5555
        AgentState.adbTcpListening = true
    }

    private fun idle(ms: Long = 300L) {
        Thread.sleep(ms)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms + 100L))
    }

    private fun texts(activity: AdbRemoteActivity): List<String> {
        val out = ArrayList<String>()
        fun walk(v: View) {
            if (v is TextView) v.text?.toString()?.let { out.add(it) }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    private fun assertNoLongParagraphs(all: List<String>, maxLine: Int = 130) {
        for (t in all) {
            for (line in t.split('\n')) {
                assertTrue("paragraph too long (${line.length}): $line", line.length <= maxLine)
            }
        }
    }

    @Test
    fun scrcpyCommandsUseLanHostPortAndForceAdbForwardWithWarnings() {
        val controller = Robolectric.buildActivity(AdbRemoteActivity::class.java)
        val activity = controller.setup().get()
        idle(350L)
        val all = texts(activity)
        val host = RadioInfo.lanIp()
        val joined = all.joinToString("\n")
        assertTrue("adb connect command missing: $joined", all.any { it.contains("adb connect $host:5555") })
        assertTrue("scrcpy command missing: $joined", all.any { it.contains("scrcpy -s $host:5555 --force-adb-forward") })
        assertTrue("Tailscale warning missing", joined.contains("Tailscale STB") && joined.contains("Wajib OFF"))
        assertTrue("192.168.42.0/24 warning missing", joined.contains("192.168.42.0/24"))
        assertTrue("ADB USB warning missing", joined.contains("Putus sementara saat TCP"))
        assertTrue("unauthorized note missing", joined.contains("Unauthorized") && joined.contains("Izin di HP / pasang kunci"))
        assertNoLongParagraphs(all)
        assertFalse("stale script reference must be gone", joined.contains("scrcpy-manager.ps1"))
        controller.pause().stop().destroy()
    }

    @Test
    fun portZeroShowsDisabledInsteadOfStaleCommands() {
        ConfigStore.update(ConfigStore.get().copy(adbTcpPort = 0))
        // State lama masih mengklaim port 5555 listening; status harus mengikuti config.
        AgentState.adbTcpPort = 5555
        AgentState.adbTcpListening = true
        val controller = Robolectric.buildActivity(AdbRemoteActivity::class.java)
        val activity = controller.setup().get()
        idle(350L)
        val all = texts(activity)
        val joined = all.joinToString("\n")
        assertTrue("disabled note missing", all.any { it.contains("ADB TCP nonaktif") })
        assertFalse("stale commands must not be shown when port 0", joined.contains("adb connect "))
        assertFalse("stale listening status must not be shown", joined.contains("siap diakses"))
        assertTrue("port row should show Nonaktif", all.any { it == "Nonaktif" })
        controller.pause().stop().destroy()
    }

    @Test
    fun techModeReplacesRemovedScriptReference() {
        ConfigStore.update(ConfigStore.get().copy(techMode = true))
        val controller = Robolectric.buildActivity(AdbRemoteActivity::class.java)
        val activity = controller.setup().get()
        idle(350L)
        val joined = texts(activity).joinToString("\n")
        assertFalse("stale script reference must be gone", joined.contains("scrcpy-manager.ps1"))
        assertTrue("force-adb-forward note missing", joined.contains("--force-adb-forward"))
        assertTrue("short route note missing", joined.contains("Laptop -> STB -> HP:"))
        controller.pause().stop().destroy()
    }
}
