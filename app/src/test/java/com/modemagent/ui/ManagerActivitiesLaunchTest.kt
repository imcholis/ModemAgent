package com.modemagent.ui

import android.os.Looper
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import com.modemagent.R
import com.modemagent.ui.manager.AdbRemoteActivity
import com.modemagent.ui.manager.ApiManagerActivity
import com.modemagent.ui.manager.ConnectionManagerActivity
import com.modemagent.ui.manager.DoctorActivity
import com.modemagent.ui.manager.BandLockActivity
import com.modemagent.ui.manager.NetworkSignalActivity
import com.modemagent.ui.manager.NotificationManagerActivity
import com.modemagent.ui.manager.PowerManagerActivity
import com.modemagent.ui.manager.SecurityManagerActivity
import com.modemagent.ui.manager.TetheringManagerActivity
import com.modemagent.ui.manager.UpdateManagerActivity
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Robolectric smoke tests for every manager screen (no root in Robolectric). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ManagerActivitiesLaunchTest {

    private fun launchSmoke(cls: Class<out AppCompatActivity>) {
        val controller = Robolectric.buildActivity(cls)
        val activity = controller.setup().get()
        assertNotNull(activity)
        Thread.sleep(250)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        controller.pause().stop().destroy()
        Thread.sleep(50)
    }

    @Test
    fun allManagerScreensLaunchWithoutCrash() {
        val classes = listOf(
            ConnectionManagerActivity::class.java,
            NetworkSignalActivity::class.java,
            BandLockActivity::class.java,
            TetheringManagerActivity::class.java,
            AdbRemoteActivity::class.java,
            PowerManagerActivity::class.java,
            NotificationManagerActivity::class.java,
            ApiManagerActivity::class.java,
            SecurityManagerActivity::class.java,
            UpdateManagerActivity::class.java,
            DoctorActivity::class.java
        )
        for (cls in classes) launchSmoke(cls)
    }

    @Test
    fun doctorRunsAndRendersChecks() {
        val controller = Robolectric.buildActivity(DoctorActivity::class.java)
        val activity = controller.setup().get()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        activity.findViewById<android.view.View>(R.id.btnDoctorRun).performClick()
        Thread.sleep(2_000)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        val list = activity.findViewById<ViewGroup>(R.id.doctorResultList)
        assertTrue("doctor checks should render", list.childCount > 0)
        controller.pause().stop().destroy()
    }
}
