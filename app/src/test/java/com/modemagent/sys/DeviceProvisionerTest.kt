package com.modemagent.sys

import android.app.AppOpsManager
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class DeviceProvisionerTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun batteryWhitelistStatusReflectsPowerManager() {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(pm).setIgnoringBatteryOptimizations(ctx.packageName, true)
        assertEquals(true, DeviceProvisioner.isIgnoringBatteryOptimizations(ctx))
        shadowOf(pm).setIgnoringBatteryOptimizations(ctx.packageName, false)
        assertEquals(false, DeviceProvisioner.isIgnoringBatteryOptimizations(ctx))
    }

    @Test fun unknownSourcesReadsInstallNonMarketAppsOnApi25() {
        Settings.Secure.putInt(ctx.contentResolver, Settings.Secure.INSTALL_NON_MARKET_APPS, 1)
        assertEquals(true, DeviceProvisioner.unknownSourcesAllowed(ctx))
        Settings.Secure.putInt(ctx.contentResolver, Settings.Secure.INSTALL_NON_MARKET_APPS, 0)
        assertEquals(false, DeviceProvisioner.unknownSourcesAllowed(ctx))
    }

    @Test fun unknownSourcesIntentUsesSecuritySettingsOnApi25() {
        assertEquals(Settings.ACTION_SECURITY_SETTINGS, DeviceProvisioner.unknownSourcesIntent(ctx).action)
    }

    @Test fun runtimeSummaryListsMissingPermission() {
        val map = mapOf(
            "android.permission.RECEIVE_SMS" to true,
            "android.permission.READ_PHONE_STATE" to false,
            "android.permission.CALL_PHONE" to true,
            "android.permission.WRITE_EXTERNAL_STORAGE" to true
        )
        assertEquals("Belum lengkap (3/4): Status telepon", com.modemagent.core.DeviceReadiness.runtimeSummary(map))
    }

    @Test fun appopsAndDataSaverFallbacksDoNotCrash() {
        // Robolectric default AppOps/Data Saver values must resolve to a boolean/label without throwing.
        DeviceProvisioner.writeSettingsAppOpAllowed(ctx)
        DeviceProvisioner.dataSaverLabel(ctx)
        assertFalse(DeviceProvisioner.serviceLauncherInstalled())
        assertFalse(DeviceProvisioner.grantPrivilegedViaRoot(ctx))
    }
}
