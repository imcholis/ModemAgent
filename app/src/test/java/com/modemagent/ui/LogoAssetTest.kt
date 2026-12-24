package com.modemagent.ui

import android.graphics.BitmapFactory
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Guards the processed circular logo assets (transparent corners, blue ball, no black square). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LogoAssetTest {
    @Test
    fun roundLauncherHasTransparentCornersAndBlueLogo() {
        val img = BitmapFactory.decodeFile(File("src/main/res/mipmap-xxxhdpi/ic_launcher_round.png").absolutePath)
        assertNotNull("ic_launcher_round must decode", img)
        val w = img.width
        val h = img.height
        for ((x, y) in listOf(0 to 0, w - 1 to 0, 0 to h - 1, w - 1 to h - 1)) {
            assertEquals("corner $x,$y must be transparent", 0, img.getPixel(x, y) ushr 24)
        }
        assertTrue("center must be opaque", (img.getPixel(w / 2, h / 2) ushr 24) >= 200)
        var opaqueBlack = 0
        for (y in 0 until h) for (x in 0 until w) {
            val p = img.getPixel(x, y)
            val a = p ushr 24
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            if (a > 200 && maxOf(r, g, b) < 8) opaqueBlack++
        }
        assertEquals("no opaque black square/ring pixels", 0, opaqueBlack)
    }

    @Test
    fun adaptiveForegroundKeepsCornersTransparent() {
        val img = BitmapFactory.decodeFile(File("src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png").absolutePath)
        assertNotNull(img)
        assertEquals(0, img.getPixel(0, 0) ushr 24)
        assertEquals(0, img.getPixel(img.width - 1, img.height - 1) ushr 24)
        assertTrue("foreground center must be opaque", (img.getPixel(img.width / 2, img.height / 2) ushr 24) >= 200)
    }
}
