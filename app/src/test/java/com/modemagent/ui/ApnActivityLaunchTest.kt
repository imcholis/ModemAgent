package com.modemagent.ui

import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.modemagent.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Smoke test: APN manager page inflates and loads without crashing (no root in Robolectric). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ApnActivityLaunchTest {
    @Test
    fun launchesAndRendersWithoutRoot() {
        val controller = Robolectric.buildActivity(ApnActivity::class.java)
        val activity = controller.setup().get()
        assertNotNull(activity)
        // background snapshot runs on an executor; give it a moment then idle UI
        Thread.sleep(600)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertNotNull(activity.findViewById<android.view.View>(R.id.rvApnList))
        assertNotNull(activity.findViewById<android.view.View>(R.id.btnApnAdd))
        controller.pause().stop().destroy()
    }

    @Test
    fun disabledMutationButtonsLookDisabledWithoutRoot() {
        val controller = Robolectric.buildActivity(ApnActivity::class.java)
        val activity = controller.setup().get()
        Thread.sleep(600)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        val add = activity.findViewById<MaterialButton>(R.id.btnApnAdd)
        assertFalse(add.isEnabled)
        assertEquals(ContextCompat.getColor(activity, R.color.muted), add.currentTextColor)
        val disabledState = intArrayOf(-android.R.attr.state_enabled)
        assertEquals(
            ContextCompat.getColor(activity, R.color.surface_variant),
            add.backgroundTintList?.getColorForState(disabledState, 0)
        )
        controller.pause().stop().destroy()
    }

    @Test
    fun opensEditDialogWithoutCrashWhenForcedFromUi() {
        val controller = Robolectric.buildActivity(ApnActivity::class.java)
        val activity = controller.setup().get()
        Thread.sleep(300)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        // non-root: clicking Tambah APN should simply toast and not crash
        activity.findViewById<android.view.View>(R.id.btnApnAdd).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        controller.pause().stop().destroy()
    }
}
