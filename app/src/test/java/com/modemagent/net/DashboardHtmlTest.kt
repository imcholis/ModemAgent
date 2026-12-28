package com.modemagent.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardHtmlTest {
    private val html = DashboardHtml.content()
    private val ids = Regex("id=\"([^\"]+)\"").findAll(html).map { it.groupValues[1] }.toSet()

    @Test
    fun selfContainedWithoutExternalAssetsOrLegacyAuth() {
        assertFalse("tidak boleh memuat font eksternal", html.contains("fonts.googleapis"))
        assertFalse("tidak boleh memuat font eksternal", html.contains("fonts.gstatic"))
        assertFalse("tidak boleh ada <link> eksternal", html.contains("<link"))
        assertFalse("tidak boleh ada @import", html.contains("@import"))
        assertFalse("tidak boleh memuat CDN", html.contains("cdnjs"))
        assertFalse("tidak boleh memuat CDN", html.contains("unpkg"))
        assertFalse("tidak boleh ada CDN jsdelivr", html.contains("jsdelivr"))
        assertTrue("wajib header X-Password", html.contains("X-Password"))
        assertTrue("wajib fungsi changePwd()", html.contains("changePwd()"))
        assertTrue("wajib judul Ubah Password API", html.contains("Ubah Password API"))
        assertTrue("wajib label Password API", html.contains("Password API"))
        assertFalse("tidak boleh ada endpoint reset password", html.contains("/password/reset"))
        assertFalse("tidak boleh memakai X-Token", html.contains("X-Token"))
        assertTrue("wajib dialog konfirmasi", html.contains("confirmAction("))
        assertTrue("wajib simpan password di localStorage", html.contains("localStorage"))
        assertTrue("wajib tema gelap", html.contains("--bg:#0d0f12"))
        assertTrue("wajib prefers-reduced-motion", html.contains("prefers-reduced-motion"))
    }

    @Test
    fun referencedElementIdsExistInMarkup() {
        val generatedPrefixes = listOf("rc_", "net_", "ag_", "bd_", "tt_", "adb_", "pw_", "nt_", "ai_", "gn_", "apn_")
        val dynamicIds = setOf("apn_name", "aiApiKey")
        val refs = Regex("\\bel\\('([^']+)'\\)").findAll(html).map { it.groupValues[1] }.toSet()
        val missing = refs.filter { ref ->
            if (ref in ids) return@filter false
            if (ref in dynamicIds) return@filter false
            if (generatedPrefixes.any { ref.startsWith(it) }) return@filter false
            true
        }
        assertTrue("ID direferensikan JS tapi tidak ada di HTML: $missing", missing.isEmpty())
    }

    @Test
    fun allTabsAndCriticalControlsPresent() {
        val tabs = listOf(
            "beranda", "jaringan", "apn", "band", "tethering", "adb",
            "baterai", "notifikasi", "keamanan", "pembaruan", "sistem", "log", "pengaturan"
        )
        for (t in tabs) {
            assertTrue("panel tab-$t ada", ids.contains("tab-$t"))
            assertTrue("tombol nav $t ada", html.contains("data-tab=\"$t\""))
        }
        val controls = listOf(
            "btnRefresh", "btnProbe", "btnAirplaneTest", "btnReboot", "btnStartService", "btnStopService",
            "btnApnAdd", "btnApnBackup", "btnApnRestore", "btnApnImport", "btnApnExport", "btnApnGuardSave",
            "btnBandApply", "btnBandReset", "btnBandEngineer",
            "btnTethEnsure", "btnTethRestart", "btnStbReapply", "btnStbCleanup",
            "btnAdbRepair", "btnAdbTcpEnable", "btnAdbTcpDisable", "btnAdbKeyInstall",
            "btnPowerSave", "btnTgSave", "btnNotifTest", "btnNotifSave",
            "btnSecScan", "btnSecTakeoverAll", "btnSecTakeoverSelected", "btnAiSave", "btnSecAiScan",
            "btnUpdateCheck", "btnUpdateDownload", "btnUpdateInstall",
            "btnDoctorRun", "btnDoctorGrant", "btnDoctorLauncher",
            "btnLogRefresh", "btnLogExport", "btnGeneralSave", "btnCfgExport", "btnCfgImport",
            "btnCfgReset", "btnCfgReload", "btnJsonSave", "btnJsonDefault",
            "confirmDlg", "cfOk", "cfCancel", "apnDlg", "apnSave"
        )
        val missing = controls.filter { !ids.contains(it) }
        assertTrue("Kontrol hilang dari dashboard: $missing", missing.isEmpty())
        assertTrue("tombol nav harus punya listener click", html.contains("nb[i].addEventListener('click'"))
    }
}
