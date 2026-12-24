package com.modemagent.sys

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.modemagent.core.Apn
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class ApnManagerApiTest {
    @Test
    fun apiJsonRedactsApnPassword() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val secret = "s3cr3t-apn-pass"
        val apn = Apn(id = 7, name = "Internet", apn = "internet", numeric = "51010", password = secret)
        val snap = ApnManager.Snapshot(
            rootAvailable = true,
            numeric = "51010",
            operatorName = "Telkomsel",
            apns = listOf(apn),
            preferredId = 7,
            preferred = apn,
            currentId = 7,
            source = "provider"
        )
        val json = ApnManager.apiJson(ctx, snap)
        assertFalse("password APN bocor di HTTP API: $json", json.toString().contains(secret))
        val first = json.getJSONArray("apns").getJSONObject(0)
        assertFalse(first.has("password"))
        assertFalse(json.getJSONObject("preferred").has("password"))
        assertTrue(json.toString().contains("internet"))
    }
}
