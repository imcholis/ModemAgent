package com.modemagent.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.switchmaterial.SwitchMaterial
import com.modemagent.core.AgentState
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.ui.manager.TetheringManagerActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config as RoboConfig
import org.robolectric.shadows.ShadowDialog
import java.time.Duration

/** UI tests for the "Internet via STB (khusus app)" card in Sharing USB. */
@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class TetheringStbUiTest {
    private val switchDesc = "Aktifkan Routing STB"

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        ConfigStore.init(ctx)
        ConfigStore.update(Config.DEFAULTS.copy(stbRoutingEnabled = false))
        AgentState.tetheringOn = null
        AgentState.rootAvailable = null
        AgentState.stbRouteActive = null
        AgentState.stbRoutePeerIp = ""
        AgentState.stbRouteInterface = ""
        AgentState.stbRouteError = ""
    }

    private fun idle(ms: Long = 200L) {
        Thread.sleep(ms)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms + 100L))
    }

    private fun launch(): Pair<org.robolectric.android.controller.ActivityController<TetheringManagerActivity>, TetheringManagerActivity> {
        val controller = Robolectric.buildActivity(TetheringManagerActivity::class.java)
        val activity = controller.setup().get()
        idle(350L)
        return controller to activity
    }

    private fun findSwitch(view: View, desc: String): SwitchMaterial? {
        if (view is SwitchMaterial && view.contentDescription?.toString() == desc) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findSwitch(view.getChildAt(i), desc)?.let { return it }
            }
        }
        return null
    }

    private fun collectTexts(view: View, out: MutableList<String>) {
        if (view is TextView) {
            view.text?.toString()?.let { out.add(it) }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) collectTexts(view.getChildAt(i), out)
        }
    }

    private fun assertNoLongParagraphs(texts: List<String>, maxLine: Int = 100) {
        for (t in texts) {
            for (line in t.split('\n')) {
                assertTrue("paragraph too long (${line.length}): $line", line.length <= maxLine)
            }
        }
    }

    @Test
    fun stbCardShowsWarningAndEnablingRequiresConfirmation() {
        val (controller, activity) = launch()
        val texts = ArrayList<String>()
        collectTexts(activity.window.decorView, texts)
        assertTrue("card title should render", texts.any { it == "Internet via STB (khusus app)" })
        assertTrue("Tailscale warning should be visible before enabling", texts.any { it.contains("Wajib OFF") && it.contains("192.168.42.0/24") })
        assertTrue("requirements row missing", texts.any { it.contains("Root") && it.contains("Sharing USB") && it.contains("Inject STB") })
        assertNoLongParagraphs(texts)

        val sw = findSwitch(activity.window.decorView, switchDesc)
        assertNotNull("STB switch should exist", sw)
        assertFalse(sw!!.isChecked)
        sw.performClick()
        idle(150L)
        val dlg = ShadowDialog.getLatestDialog()
        assertNotNull("confirmation dialog should open", dlg)
        val msg = dlg!!.findViewById<TextView>(android.R.id.message)?.text?.toString() ?: ""
        assertTrue(msg.contains("Hanya app ini yang lewat STB"))
        assertTrue(msg.contains("Butuh root, Sharing USB, inject STB"))
        assertTrue(msg.contains("Matikan Tailscale STB (route 192.168.42.0/24)"))
        assertTrue(msg.contains("Tidak mengubah pengaturan STB"))
        assertNoLongParagraphs(listOf(msg), maxLine = 80)
        assertFalse("not saved before confirm", ConfigStore.get().stbRoutingEnabled)

        (dlg as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle(150L)
        assertTrue(ConfigStore.get().stbRoutingEnabled)
        assertTrue(sw.isChecked)

        // Toggle off langsung menyimpan dan membersihkan (tanpa dialog).
        sw.performClick()
        idle(150L)
        assertFalse(ConfigStore.get().stbRoutingEnabled)
        assertFalse(sw.isChecked)
        controller.pause().stop().destroy()
    }

    @Test
    fun stbDialogCancelRevertsSwitchAndLeavesConfigOff() {
        val (controller, activity) = launch()
        val sw = findSwitch(activity.window.decorView, switchDesc)
        assertNotNull(sw)
        sw!!.performClick()
        idle(150L)
        val dlg = ShadowDialog.getLatestDialog() as AlertDialog
        dlg.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        idle(150L)
        assertFalse(ConfigStore.get().stbRoutingEnabled)
        assertFalse(sw.isChecked)
        controller.pause().stop().destroy()
    }

    @Test
    fun stbStatusShowsRootErrorWhenEnablingWithoutRoot() {
        AgentState.tetheringOn = true
        AgentState.rootAvailable = false
        val (controller, activity) = launch()
        val sw = findSwitch(activity.window.decorView, switchDesc)
        assertNotNull(sw)
        sw!!.performClick()
        idle(150L)
        val dlg = ShadowDialog.getLatestDialog() as AlertDialog
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle(250L)
        assertTrue("config may be saved", ConfigStore.get().stbRoutingEnabled)
        assertFalse("rule must not be active", AgentState.stbRouteActive == true)
        val texts = ArrayList<String>()
        collectTexts(activity.window.decorView, texts)
        assertTrue("root error should be reported", texts.any { it.contains("Butuh root") })
        controller.pause().stop().destroy()
    }

    @Test
    fun stbStatusShowsWaitingWhenTetheringOffAndReportsError() {
        ConfigStore.update(Config.DEFAULTS.copy(stbRoutingEnabled = true))
        AgentState.tetheringOn = false
        val (c1, a1) = launch()
        val texts1 = ArrayList<String>()
        collectTexts(a1.window.decorView, texts1)
        assertTrue("tethering off should show waiting", texts1.any { it == "Menunggu Sharing USB" })
        c1.pause().stop().destroy()

        AgentState.tetheringOn = true
        AgentState.stbRouteActive = false
        AgentState.stbRouteError = "STB tidak ditemukan di subnet 192.168.42.0/24"
        val (c2, a2) = launch()
        val texts2 = ArrayList<String>()
        collectTexts(a2.window.decorView, texts2)
        assertTrue("error row should show message", texts2.any { it.contains("STB tidak ditemukan") })
        assertTrue("status row should show failure", texts2.any { it == "Gagal" })
        c2.pause().stop().destroy()
    }
}
