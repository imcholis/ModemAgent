package com.modemagent.sys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StbRoutingTest {
    private val addrOutput = """
        1: lo    inet 127.0.0.1/8 scope host lo\       valid_lft forever preferred_lft forever
        10: rmnet4    inet 10.160.33.152/30 brd 10.160.33.155 scope global rmnet4\       valid_lft forever preferred_lft forever
        11: rndis0    inet 192.168.42.129/24 brd 192.168.42.255 scope global rndis0\       valid_lft forever preferred_lft forever
    """.trimIndent()

    private val neighOutput = """
        192.168.42.10 lladdr aa:bb:cc:dd:ee:01 INCOMPLETE
        192.168.42.253 lladdr 06:8d:e3:83:36:7a FAILED
        192.168.42.203 lladdr 6e:a3:9c:34:09:0c REACHABLE
    """.trimIndent()

    private val arpOutput = """
        IP address       HW type     Flags       HW address            Mask     Device
        192.168.42.77    0x1         0x0         aa:bb:cc:dd:ee:ff     *        rndis0
        192.168.42.99    0x1         0x2         6e:a3:9c:34:09:0d     *        wlan0
        10.0.0.5         0x1         0x2         6e:a3:9c:34:09:0e     *        rndis0
        192.168.42.203   0x1         0x2         6e:a3:9c:34:09:0c     *        rndis0
    """.trimIndent()

    private val activeRuleOutput =
        "12000:\tfrom all uidrange 10072-10072 lookup 100"

    private val rulesOutput = """
        0:	from all lookup local
        10000:	from all fwmark 0xc0000/0xd0000 lookup legacy_system
        10500:	from all oif rmnet4 uidrange 0-0 lookup rmnet4
        12000:	from all uidrange 10072-10072 lookup 100
        13000:	from all fwmark 0x10064/0x1ffff lookup rmnet4
        19000:	from all fwmark 0x64/0x1ffff lookup rmnet4
        21000:	from all uidrange 10072-10072 lookup 100
        22000:	from all fwmark 0x0/0xffff lookup rmnet4
    """.trimIndent()

    private val routesOutput = """
        default via 192.168.42.203 dev rndis0
        192.168.42.0/24 dev rndis0  scope link  src 192.168.42.129
    """.trimIndent()

    @Test
    fun subnetAndAddressMath() {
        assertEquals("192.168.42.0/24", StbRouting.subnetOf("192.168.42.129", 24))
        assertEquals("192.168.42.129/32", StbRouting.subnetOf("192.168.42.129", 32))
        assertEquals("10.160.32.0/19", StbRouting.subnetOf("10.160.33.152", 19))
        assertEquals("0.0.0.0/0", StbRouting.subnetOf("1.2.3.4", 0))
        assertNull(StbRouting.subnetOf("999.1.1.1", 24))
        assertNull(StbRouting.subnetOf("192.168.42.129", 33))
        assertTrue(StbRouting.inSubnet("192.168.42.203", "192.168.42.0/24"))
        assertFalse(StbRouting.inSubnet("192.168.43.203", "192.168.42.0/24"))
        assertFalse(StbRouting.inSubnet("nope", "192.168.42.0/24"))
        assertTrue(StbRouting.isValidCidr("192.168.42.0/24"))
        assertFalse(StbRouting.isValidCidr("192.168.42.0/33"))
        assertFalse(StbRouting.isValidCidr("unreachable"))
    }

    @Test
    fun parseAddrsChoosesRndisFirstThenTetheringSubnet() {
        val parsed = StbRouting.parseAddrs(addrOutput)
        assertEquals(3, parsed.size)
        val chosen = StbRouting.chooseTetheringAddr(parsed)
        assertNotNull(chosen)
        assertEquals("rndis0", chosen!!.iface)
        assertEquals("192.168.42.129", chosen.ip)
        assertEquals(24, chosen.prefixLen)

        // Fallback: tanpa rndis, interface dengan IPv4 di 192.168.42.0/24 tetap terdeteksi.
        val fallback = StbRouting.parseAddrs(
            """
            1: lo    inet 127.0.0.1/8 scope host lo
            5: usb0    inet 192.168.42.150/24 brd 192.168.42.255 scope global usb0
            7: wlan0    inet 192.168.1.5/24 brd 192.168.1.255 scope global wlan0
            """.trimIndent()
        )
        assertEquals("usb0", StbRouting.chooseTetheringAddr(fallback)?.iface)

        // Interface non-tethering saja -> tidak ada kandidat.
        val none = StbRouting.parseAddrs(
            "7: wlan0    inet 192.168.1.5/24 brd 192.168.1.255 scope global wlan0"
        )
        assertNull(StbRouting.chooseTetheringAddr(none))

        // Wi-Fi yang kebetulan memakai subnet 192.168.42.x tidak dianggap tethering.
        val wifiSameSubnet = StbRouting.parseAddrs(
            "7: wlan0    inet 192.168.42.5/24 brd 192.168.42.255 scope global wlan0"
        )
        assertNull(StbRouting.chooseTetheringAddr(wifiSameSubnet))
    }

    @Test
    fun neighborStatesAndDynamicPeerSelection() {
        val neighbors = StbRouting.parseNeighbors(neighOutput)
        assertEquals(3, neighbors.size)
        // INCOMPLETE/FAILED diabaikan; REACHABLE (.203) menang walau urutannya terakhir.
        assertEquals(
            "192.168.42.203",
            StbRouting.pickPeer(neighbors, "192.168.42.0/24", "192.168.42.129")
        )

        // Peer DHCP berubah (mis. .50 atau .81) tetap diterima dari STALE/DELAY.
        val stale = StbRouting.parseNeighbors("192.168.42.50 lladdr aa:bb:cc:dd:ee:02 STALE")
        assertEquals("192.168.42.50", StbRouting.pickPeer(stale, "192.168.42.0/24", "192.168.42.129"))
        val delay = StbRouting.parseNeighbors("192.168.42.81 lladdr aa:bb:cc:dd:ee:03 DELAY")
        assertEquals("192.168.42.81", StbRouting.pickPeer(delay, "192.168.42.0/24", "192.168.42.129"))

        // Urutan prioritas: REACHABLE > DELAY > PROBE > STALE.
        val mixed = StbRouting.parseNeighbors(
            """
            192.168.42.50 lladdr aa:bb:cc:dd:ee:02 STALE
            192.168.42.81 lladdr aa:bb:cc:dd:ee:03 DELAY
            """.trimIndent()
        )
        assertEquals("192.168.42.81", StbRouting.pickPeer(mixed, "192.168.42.0/24", "192.168.42.129"))

        // Subnet lain, diri sendiri, dan INCOMPLETE tidak dipilih.
        val invalid = StbRouting.parseNeighbors(
            """
            10.0.0.5 lladdr aa:bb:cc:dd:ee:04 REACHABLE
            192.168.42.129 lladdr aa:bb:cc:dd:ee:05 REACHABLE
            192.168.42.77 lladdr aa:bb:cc:dd:ee:06 INCOMPLETE
            """.trimIndent()
        )
        assertNull(StbRouting.pickPeer(invalid, "192.168.42.0/24", "192.168.42.129"))
    }

    @Test
    fun arpFallbackOnlyAcceptsCompleteEntryOnInterfaceAndSubnet() {
        assertEquals(
            "192.168.42.203",
            StbRouting.parseArp(arpOutput, "rndis0", "192.168.42.0/24", "192.168.42.129")
        )
        assertNull(StbRouting.parseArp(arpOutput, "eth0", "192.168.42.0/24", "192.168.42.129"))
        val noComplete = "IP address HW type Flags HW address Mask Device\n" +
            "192.168.42.69 0x1 0x0 aa:bb:cc:dd:ee:ff * rndis0"
        assertNull(StbRouting.parseArp(noComplete, "rndis0", "192.168.42.0/24", "192.168.42.129"))
    }

    @Test
    fun detectFromUsesNeighborThenArpFallback() {
        val det = StbRouting.detectFrom(addrOutput, neighOutput, arpOutput)
        assertNotNull(det)
        assertEquals("rndis0", det!!.iface)
        assertEquals("192.168.42.129", det.localIp)
        assertEquals("192.168.42.0/24", det.subnet)
        assertEquals("192.168.42.203", det.peerIp)

        // Neighbor hanya FAILED -> fallback ARP.
        val arpOnly = StbRouting.detectFrom(
            addrOutput,
            "192.168.42.203 lladdr 6e:a3:9c:34:09:0c FAILED",
            arpOutput
        )
        assertEquals("192.168.42.203", arpOnly?.peerIp)

        // Tidak ada peer valid -> null (fitur tidak memasang rule).
        assertNull(StbRouting.detectFrom(addrOutput, "192.168.42.203 FAILED", ""))
        // Tidak ada interface tethering -> null.
        assertNull(StbRouting.detectFrom("1: lo inet 127.0.0.1/8 scope host lo", neighOutput, arpOutput))
    }

    @Test
    fun parseRoutesRejectsNoiseAndIncompleteLines() {
        val parsed = StbRouting.parseRoutes(
            """
            WARNING: something from stderr
            unreachable 10.0.0.0/8
            default via 192.168.42.203 dev rndis0
            192.168.42.0/24 dev rndis0 scope link src 192.168.42.129
            via 192.168.42.1 dev rndis0
            default via not-an-ip dev rndis0
            """.trimIndent()
        )
        assertEquals(2, parsed.size)
        assertEquals(StbRouting.Route("default", "192.168.42.203", "rndis0"), parsed[0])
        assertEquals(StbRouting.Route("192.168.42.0/24", "", "rndis0"), parsed[1])
    }

    @Test
    fun matchingRulesSelectsOnlyOwnUidAndTableAndDetectsForeignUsers() {
        val rules = StbRouting.parseRules(rulesOutput)
        val matches = StbRouting.matchingRules(rules, 10072, StbRouting.TABLE)
        assertEquals(listOf(12000, 21000), matches.map { it.pref })
        assertTrue(matches.all { it.uidRange == "10072-10072" && it.table == 100 })

        // UID lain tidak pernah tersentuh.
        assertTrue(StbRouting.matchingRules(rules, 10000, StbRouting.TABLE).isEmpty())
        // Table lain tidak dianggap rule kita.
        val otherTable = StbRouting.parseRules("12000: from all uidrange 10072-10072 lookup 200")
        assertTrue(StbRouting.matchingRules(otherTable, 10072, StbRouting.TABLE).isEmpty())

        // Rule lain (UID lain atau tanpa uidrange) yang menunjuk table 100 terdeteksi.
        assertTrue(StbRouting.foreignTableRules(rules, 10072).isEmpty())
        val withForeign = StbRouting.parseRules(
            rulesOutput + "\n" +
                "12500: from all uidrange 10099-10099 lookup 100\n" +
                "12600: from all fwmark 0x1/0x1 lookup 100"
        )
        assertEquals(listOf(12500, 12600), StbRouting.foreignTableRules(withForeign, 10072).map { it.pref })
    }

    @Test
    fun cleanupCommandsDeleteEachStaleRuleThenFlushOnlyTable100() {
        val rules = StbRouting.parseRules(rulesOutput)
        val cmds = StbRouting.cleanupCommands(rules, 10072, flushTable = true)
        assertEquals(3, cmds.size)
        assertTrue(cmds[0].startsWith("ip rule del uidrange '10072-10072' lookup '100' pref '12000'"))
        assertTrue(cmds[1].startsWith("ip rule del uidrange '10072-10072' lookup '100' pref '21000'"))
        assertEquals("ip route flush table '100'", cmds[2])
        assertFalse(cmds.any { it.contains("main") || it.contains("rmnet4") || it.contains("10099") })

        // Flush bisa dilewati bila table 100 dipakai rule lain.
        val noFlush = StbRouting.cleanupCommands(rules, 10072, flushTable = false)
        assertEquals(2, noFlush.size)
        assertFalse(noFlush.any { it.startsWith("ip route flush") })

        // Idempoten: tanpa rule tersisa, hanya flush table 100 (no-op aman).
        assertEquals(
            listOf("ip route flush table '100'"),
            StbRouting.cleanupCommands(emptyList(), 10072, flushTable = true)
        )
    }

    @Test
    fun enableCommandsAreQuotedAndUseVerifiedPriority() {
        val det = StbRouting.Detection("rndis0", "192.168.42.129", 24, "192.168.42.0/24", "192.168.42.203")
        val cmds = StbRouting.enableCommands(det, 10072)
        assertEquals(3, cmds.size)
        assertEquals(
            "ip route replace '192.168.42.0/24' dev 'rndis0' src '192.168.42.129' table '100'",
            cmds[0]
        )
        assertEquals(
            "ip route replace default via '192.168.42.203' dev 'rndis0' table '100'",
            cmds[1]
        )
        assertEquals(
            "ip rule add uidrange '10072-10072' lookup '100' pref '12000'",
            cmds[2]
        )
        // Harus dievaluasi sebelum rule fwmark netd (13000), bukan 21000.
        assertEquals(12000, StbRouting.PREF)
        assertTrue(StbRouting.PREF < 13000)
        assertTrue(StbRouting.LEGACY_PREF != StbRouting.PREF)
    }

    @Test
    fun statusFromReportsActivePeerAndIncompleteRoutes() {
        val rulesOk = Shell.Result(0, activeRuleOutput)
        val routesOk = Shell.Result(0, routesOutput)
        val active = StbRouting.statusFrom(10072, rulesOk, routesOk)
        assertTrue(active.active)
        assertEquals("192.168.42.203", active.peerIp)
        assertEquals("rndis0", active.iface)
        assertEquals(10072, active.uid)
        assertEquals(100, active.table)
        assertEquals(12000, active.pref)
        assertEquals("", active.error)

        // Rule ada tapi route table 100 hilang (mis. setelah interface recreate) -> inactive + error.
        val missingRoutes = StbRouting.statusFrom(
            10072,
            rulesOk,
            Shell.Result(2, "Error: ipv4: FIB table does not exist.\nDump terminated")
        )
        assertFalse(missingRoutes.active)
        assertTrue(missingRoutes.error.contains("belum lengkap"))

        // Default route ada tapi route subnet link hilang -> dianggap belum lengkap.
        val onlyDefault = StbRouting.statusFrom(
            10072,
            rulesOk,
            Shell.Result(0, "default via 192.168.42.203 dev rndis0")
        )
        assertFalse(onlyDefault.active)
        assertTrue(onlyDefault.error.contains("belum lengkap"))

        // Gagal membaca table 100 (bukan FIB missing) -> error baca, bukan dianggap off.
        val routesFail = StbRouting.statusFrom(10072, rulesOk, Shell.Result(1, "permission denied"))
        assertFalse(routesFail.active)
        assertTrue(routesFail.error.contains("Gagal membaca table"))

        // Tidak ada rule & route (FIB table belum ada) -> off normal tanpa error.
        val off = StbRouting.statusFrom(
            10072,
            Shell.Result(0, ""),
            Shell.Result(2, "Error: ipv4: FIB table does not exist.")
        )
        assertFalse(off.active)
        assertEquals("", off.error)
        assertEquals(StbRouting.PREF, off.pref)

        // ip rule gagal dibaca.
        val ruleFail = StbRouting.statusFrom(10072, Shell.Result(-1, "start failed"), routesOk)
        assertFalse(ruleFail.active)
        assertTrue(ruleFail.error.contains("Gagal membaca ip rule"))
    }

    @Test
    fun statusRejectsLegacyAndDuplicateRulesSoTheyGetRepaired() {
        val routesOk = Shell.Result(0, routesOutput)

        // Rule legacy 21000 tidak efektif (didahului fwmark netd) -> tidak boleh dianggap aktif.
        val legacy = StbRouting.statusFrom(
            10072,
            Shell.Result(0, "21000: from all uidrange 10072-10072 lookup 100"),
            routesOk
        )
        assertFalse(legacy.active)
        assertTrue(legacy.error.contains("priority lama"))

        // Rule 12000 + 21000 bersamaan -> stale, ensure akan membersihkan dan menerapkan ulang.
        val both = StbRouting.statusFrom(10072, Shell.Result(0, rulesOutput), routesOk)
        assertFalse(both.active)
        assertTrue(both.error.contains("priority lama"))

        // Dua rule di pref yang sama -> ganda, juga harus diperbaiki.
        val dup = StbRouting.statusFrom(
            10072,
            Shell.Result(0, "$activeRuleOutput\n$activeRuleOutput"),
            routesOk
        )
        assertFalse(dup.active)
        assertTrue(dup.error.contains("ganda"))
    }
}
