package com.modemagent.ui

import android.os.Looper
import android.view.View
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.modemagent.R
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Smoke tests: launches MainActivity on API 34 (same as Pixel 7) and checks the new
 * 4-tab Hybrid shell (Home / Manager / Log / Setelan) inflates without crashing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class MainActivityLaunchTest {

    @Test
    fun launchesAndResumesWithoutCrash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.setup().get()
        assertNotNull(activity)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        controller.pause().stop().destroy()
    }

    @Test
    fun tabsHomeManagerLogSetelanDoNotCrash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.setup().get()
        val nav = activity.findViewById<BottomNavigationView>(R.id.bottomNav)

        for (id in intArrayOf(R.id.nav_manager, R.id.nav_log, R.id.nav_settings, R.id.nav_home)) {
            nav.selectedItemId = id
            shadowOf(Looper.getMainLooper()).idle()
        }
        val rvManagers = activity.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rvManagers)
        val adapter = rvManagers.adapter
        assertNotNull(adapter)
        assertTrue("manager directory should have entries", (adapter?.itemCount ?: 0) > 10)

        // Home quick action opens DoctorActivity (Robolectric records the intent)
        activity.findViewById<View>(R.id.btnDoctorShort).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        // Setelan rows open edit dialogs without crashing
        nav.selectedItemId = R.id.nav_settings
        shadowOf(Looper.getMainLooper()).idle()
        activity.findViewById<View>(R.id.rowLogMaxBytes).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        activity.findViewById<View>(R.id.rowBootDelay).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        controller.pause().stop().destroy()
    }
}
