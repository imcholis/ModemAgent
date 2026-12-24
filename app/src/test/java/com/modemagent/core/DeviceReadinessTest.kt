package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class DeviceReadinessTest {
    @Test fun grantCommandsCoverRuntimeAndWriteSecureWithQuoting() {
        val cmds = DeviceReadiness.rootGrantCommands("com.modemagent")
        assertEquals(6, cmds.size)
        assertTrue(cmds.contains("pm grant 'com.modemagent' 'android.permission.RECEIVE_SMS'"))
        assertTrue(cmds.contains("pm grant 'com.modemagent' 'android.permission.WRITE_SECURE_SETTINGS'"))
        assertEquals("appops set 'com.modemagent' android:write_settings allow", cmds.last())
    }

    @Test fun appopsOutputParser() {
        assertTrue(DeviceReadiness.appopsOutputAllowed("WRITE_SETTINGS: allow; time=+1s"))
        assertFalse(DeviceReadiness.appopsOutputAllowed("WRITE_SETTINGS: deny"))
        assertFalse(DeviceReadiness.appopsOutputAllowed("WRITE_SETTINGS: ignore"))
    }

    @Test fun serviceInstallCommandContainsPathChmodAndQuotedBody() {
        val cmd = DeviceReadiness.serviceInstallCommand("#!/system/bin/sh\nam startservice -n pkg/.Svc\n")
        assertTrue(cmd.contains("mkdir -p '/data/adb/service.d'"))
        assertTrue(cmd.contains("> '/data/adb/service.d/01-modem-agent.sh'"))
        assertTrue(cmd.contains("chmod 755"))
        assertTrue(cmd.contains("am startservice -n pkg/.Svc"))
        assertTrue(DeviceReadiness.serviceVerifyCommand().contains("test -x"))
    }

    @Test fun unknownSourcesIntentPerApi() {
        val s25 = DeviceReadiness.unknownSourcesIntentSpec("com.modemagent", 25)
        assertEquals(android.provider.Settings.ACTION_SECURITY_SETTINGS, s25.action)
        assertEquals(null, s25.data)
        val s26 = DeviceReadiness.unknownSourcesIntentSpec("com.modemagent", 26)
        assertEquals(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, s26.action)
        assertEquals("package:com.modemagent", s26.data)
        val i25 = DeviceReadiness.unknownSourcesIntent("com.modemagent", 25)
        assertEquals(android.provider.Settings.ACTION_SECURITY_SETTINGS, i25.action)
        val i26 = DeviceReadiness.unknownSourcesIntent("com.modemagent", 26)
        assertEquals("package:com.modemagent", i26.data.toString())
    }

    @Test fun batteryWhitelistIntentUsesPackageUri() {
        val i = DeviceReadiness.batteryWhitelistIntent("com.modemagent")
        assertEquals(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, i.action)
        assertEquals("package:com.modemagent", i.data.toString())
        assertEquals(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
            DeviceReadiness.batteryWhitelistFallbackIntent().action)
    }

    @Test fun summariesAndDataSaverLabels() {
        val all = DeviceReadiness.RUNTIME_PERMISSIONS.associate { it.name to true }
        assertEquals("Lengkap (4/4)", DeviceReadiness.runtimeSummary(all))
        val partial = all + (DeviceReadiness.PERM_SMS to false)
        assertTrue(DeviceReadiness.runtimeSummary(partial).contains("SMS"))
        assertEquals("Aktif — batasi latar belakang", DeviceReadiness.dataSaverLabel(3))
        assertTrue(DeviceReadiness.dataSaverRestricted(3))
        assertFalse(DeviceReadiness.dataSaverRestricted(1))
        val r = DeviceReadiness.buildReadiness(DeviceReadiness.ReadinessInput(
            batteryWhitelisted = true, runtimeOk = true, writeSecureOk = true, appopsOk = true,
            serviceLauncherOk = false, unknownSourcesOk = true, dataSaverRestricted = false))
        assertEquals(5, r.readyCount)
        assertEquals(listOf("Launcher boot"), r.blockers)
        assertTrue(r.summary.contains("perlu: Launcher boot"))
    }
}
