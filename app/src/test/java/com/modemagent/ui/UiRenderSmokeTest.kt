package com.modemagent.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.View.MeasureSpec
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.modemagent.R
import com.modemagent.core.Config
import com.modemagent.core.ConfigStore
import com.modemagent.ui.manager.AdbRemoteActivity
import com.modemagent.ui.manager.ApiManagerActivity
import com.modemagent.ui.manager.BandLockActivity
import com.modemagent.ui.manager.ConnectionManagerActivity
import com.modemagent.ui.manager.DoctorActivity
import com.modemagent.ui.manager.NetworkSignalActivity
import com.modemagent.ui.manager.NotificationManagerActivity
import com.modemagent.ui.manager.PowerManagerActivity
import com.modemagent.ui.manager.SecurityManagerActivity
import com.modemagent.ui.manager.TetheringManagerActivity
import com.modemagent.ui.manager.UpdateManagerActivity
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config as RoboConfig
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.time.Duration

/**
 * Permanent render smoke test: inflates, lays out and draws every tab, manager, APN page and
 * shared dialog at a 360dp-wide viewport to catch crashes/zero-size layouts in CI.
 */
@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiRenderSmokeTest {

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        ConfigStore.init(ctx)
        ConfigStore.update(Config.DEFAULTS.copy(httpApiToken = "smoke-token", telegramBotToken = "123:abc", telegramChatId = "42"))
    }

    private fun idle(ms: Long = 100L) {
        Thread.sleep(ms)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms + 50L))
    }

    private fun render(activity: AppCompatActivity, label: String) {
        idle()
        val decor = activity.window.decorView
        val dm = activity.resources.displayMetrics
        if (decor.width <= 0 || decor.height <= 0) {
            decor.measure(
                MeasureSpec.makeMeasureSpec(dm.widthPixels, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(dm.heightPixels, MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, dm.widthPixels, dm.heightPixels)
        }
        assertTrue("$label should have non-zero size", decor.width > 0 && decor.height > 0)
        val bmp = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        bmp.recycle()
    }

    private fun findClickableByText(view: View, text: String): View? {
        if (view is android.widget.TextView && view.text?.toString() == text) {
            var p: View? = view
            while (p != null) {
                if (p.isClickable) return p
                p = p.parent as? View
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findClickableByText(view.getChildAt(i), text)
                if (found != null) return found
            }
        }
        return null
    }

    private fun renderDialog(activity: AppCompatActivity, label: String) {
        idle(80L)
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("$label dialog should open", dialog)
        val decor = dialog.window?.decorView
        assertNotNull("$label dialog decor", decor)
        val dm = activity.resources.displayMetrics
        decor!!.measure(
            MeasureSpec.makeMeasureSpec(dm.widthPixels, MeasureSpec.AT_MOST),
            MeasureSpec.makeMeasureSpec(dm.heightPixels, MeasureSpec.AT_MOST)
        )
        assertTrue("$label dialog should measure", decor.measuredWidth > 0 && decor.measuredHeight > 0)
        decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
        val bmp = Bitmap.createBitmap(decor.measuredWidth, decor.measuredHeight, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        bmp.recycle()
        dialog.dismiss()
        idle(50L)
    }

    @Test
    fun allTabsManagersApnAndDialogsRenderAt360dp() {
        val mainController = Robolectric.buildActivity(MainActivity::class.java)
        val main = mainController.setup().get()
        render(main, "Beranda")
        val nav = main.findViewById<BottomNavigationView>(R.id.bottomNav)
        for ((id, name) in listOf(R.id.nav_manager to "Menu", R.id.nav_log to "Aktivitas", R.id.nav_settings to "Pengaturan")) {
            nav.selectedItemId = id
            render(main, name)
        }

        // Edit, choose and confirm dialogs from Pengaturan
        main.findViewById<View>(R.id.rowTgToken).performClick()
        renderDialog(main, "Edit")
        main.findViewById<View>(R.id.rowApiToken).performClick()
        renderDialog(main, "Pilihan")
        main.findViewById<View>(R.id.rowResetConfig).performClick()
        renderDialog(main, "Konfirmasi")
        mainController.pause().stop().destroy()

        val managers: List<Pair<String, Class<out AppCompatActivity>>> = listOf(
            "Modem & Pemulihan" to ConnectionManagerActivity::class.java,
            "Jaringan & Sinyal" to NetworkSignalActivity::class.java,
            "Kunci Band LTE" to BandLockActivity::class.java,
            "Sharing USB" to TetheringManagerActivity::class.java,
            "ADB & Remote" to AdbRemoteActivity::class.java,
            "Baterai & Suhu" to PowerManagerActivity::class.java,
            "Akses API & Dashboard" to ApiManagerActivity::class.java,
            "Notifikasi" to NotificationManagerActivity::class.java,
            "Keamanan & Konflik" to SecurityManagerActivity::class.java,
            "Pembaruan Aplikasi" to UpdateManagerActivity::class.java,
            "Cek Kesehatan Perangkat" to DoctorActivity::class.java
        )
        for ((name, cls) in managers) {
            val c = Robolectric.buildActivity(cls)
            val a = c.setup().get()
            render(a, name)
            if (cls == ConnectionManagerActivity::class.java) {
                val row = findClickableByText(a.window.decorView, "Server Pemeriksaan")
                assertNotNull("Server Pemeriksaan row", row)
                row!!.performClick()
                renderDialog(a, "Edit manager")
            }
            c.pause().stop().destroy()
        }

        // APN page (background snapshot) and its layout
        val apnController = Robolectric.buildActivity(ApnActivity::class.java)
        val apn = apnController.setup().get()
        idle(400L)
        render(apn, "APN")
        assertNotNull(apn.findViewById<View>(R.id.rvApnList))
        apnController.pause().stop().destroy()
        Unit
    }

    @Test
    fun techModeScreensRenderAt360dp() {
        ConfigStore.update(
            Config.DEFAULTS.copy(
                httpApiToken = "smoke-token",
                techMode = true,
                bandLockEnabled = true,
                bandLockBands = "3,8,40",
                httpApiEnabled = true
            )
        )
        val mainController = Robolectric.buildActivity(MainActivity::class.java)
        val main = mainController.setup().get()
        main.findViewById<BottomNavigationView>(R.id.bottomNav).selectedItemId = R.id.nav_settings
        render(main, "Pengaturan Mode Teknis")
        assertTrue("JSON editor should show in tech mode", main.findViewById<View>(R.id.boxJsonEditor).visibility == View.VISIBLE)
        mainController.pause().stop().destroy()

        for ((name, cls) in listOf(
            "Kunci Band teknis" to BandLockActivity::class.java,
            "Akses API teknis" to ApiManagerActivity::class.java,
            "Pembaruan teknis" to UpdateManagerActivity::class.java,
            "Cek Kesehatan teknis" to DoctorActivity::class.java
        )) {
            val c = Robolectric.buildActivity(cls)
            val a = c.setup().get()
            render(a, name)
            if (cls == DoctorActivity::class.java) {
                a.findViewById<View>(R.id.btnDoctorRun).performClick()
                idle(800L)
                render(a, "Hasil Cek Kesehatan teknis")
                assertTrue(a.findViewById<ViewGroup>(R.id.doctorResultList).childCount > 0)
            }
            c.pause().stop().destroy()
        }
    }
}
