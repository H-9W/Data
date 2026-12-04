package com.yuqi.portal.monitor

import com.yuqi.portal.core.PortalController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IptablesParserTest {

    @Test
    fun parseNeighbors_keepsReachableAndStale() {
        val raw = """
            192.168.43.5 dev wlan0 lladdr AA:BB:CC:DD:EE:FF REACHABLE
            192.168.43.6 dev wlan0 lladdr aa:bb:cc:dd:ee:01 STALE
        """.trimIndent()

        val result = IptablesParser.parseNeighbors(raw)

        assertEquals(2, result.size)
        assertEquals("192.168.43.5", result[0].ip)
        assertEquals("aa:bb:cc:dd:ee:ff", result[0].mac)
        assertEquals("REACHABLE", result[0].state)
        assertEquals("192.168.43.6", result[1].ip)
        assertEquals("aa:bb:cc:dd:ee:01", result[1].mac)
        assertEquals("STALE", result[1].state)
    }

    @Test
    fun parseTetheringClients_readsClientInformationSection() {
        // Android 16 的 dumpsys tethering 只给出 IP + MAC，没有主机名
        val raw = """
            Client Information:
            {android.net.ip.IpServer@737c3af={/10.112.101.99=downstream: 43 (c6:bb:e3:53:a8:4d), client: /10.112.101.99 (22:B4:D8:4B:BB:AF), /10.112.101.133=downstream: 43 (c6:bb:e3:53:a8:4d), client: /10.112.101.133 (be:13:2d:7a:4a:c3)}}
        """.trimIndent()

        val clients = IptablesParser.parseTetheringClients(raw)

        assertEquals(2, clients.size)
        assertEquals("10.112.101.99", clients[0].ip)
        assertEquals("22:b4:d8:4b:bb:af", clients[0].mac)
        assertEquals("10.112.101.133", clients[1].ip)
    }

    @Test
    fun parseTetheringClients_deduplicatesSameIp() {
        val raw = "client: /10.0.0.5 (aa:bb:cc:dd:ee:01)\nclient: /10.0.0.5 (aa:bb:cc:dd:ee:01)"
        assertEquals(1, IptablesParser.parseTetheringClients(raw).size)
    }

    @Test
    fun parseNeighbors_supportsOutputWithoutDevField() {
        // `ip neigh show dev ap0` 的输出不带 dev 字段，Android 16 上即为此格式
        val raw = """
            10.112.101.99 lladdr 22:b4:d8:4b:bb:af STALE
            10.112.101.133 lladdr be:13:2d:7a:4a:c3 REACHABLE
        """.trimIndent()

        val result = IptablesParser.parseNeighbors(raw)

        assertEquals(2, result.size)
        assertEquals("10.112.101.99", result[0].ip)
        assertEquals("22:b4:d8:4b:bb:af", result[0].mac)
        assertEquals("STALE", result[0].state)
        assertEquals("10.112.101.133", result[1].ip)
        assertEquals("REACHABLE", result[1].state)
    }

    @Test
    fun parseNeighbors_filtersFailedIncompleteAndMissingLladdr() {
        val raw = """
            192.168.43.5 dev wlan0 lladdr aa:bb:cc:dd:ee:ff REACHABLE
            192.168.43.9 dev wlan0 FAILED
            192.168.43.10 dev wlan0 INCOMPLETE
            192.168.43.11 dev wlan0 REACHABLE
        """.trimIndent()

        val result = IptablesParser.parseNeighbors(raw)

        assertEquals(1, result.size)
        assertEquals("192.168.43.5", result.single().ip)
    }

    @Test
    fun parseLeases_mapsMacToHostname() {
        val raw = "1750000000 aa:bb:cc:dd:ee:ff 192.168.43.5 my-phone *"

        val result = IptablesParser.parseLeases(raw)

        assertEquals(1, result.size)
        assertEquals("my-phone", result["aa:bb:cc:dd:ee:ff"])
    }

    @Test
    fun parseLeases_ignoresWildcardHostname() {
        val raw = """
            1750000000 aa:bb:cc:dd:ee:ff 192.168.43.5 my-phone *
            1750000001 11:22:33:44:55:66 192.168.43.6 * *
        """.trimIndent()

        val result = IptablesParser.parseLeases(raw)

        assertEquals(1, result.size)
        assertTrue(result.containsKey("aa:bb:cc:dd:ee:ff"))
        assertEquals(null, result["11:22:33:44:55:66"])
    }

    @Test
    fun parseArpTable_keepsOnlyCompleteEntries() {
        val raw = """
            IP address       HW type     Flags       HW address            Mask     Device
            192.168.43.5     0x1         0x2         aa:bb:cc:dd:ee:ff     *        ap0
            192.168.43.6     0x1         0x0         00:00:00:00:00:00     *        ap0
            192.168.43.7     0x1         0x2         11:22:33:44:55:66     *        ap0
        """.trimIndent()

        val result = IptablesParser.parseArpTable(raw)

        assertEquals(2, result.size)
        assertEquals("192.168.43.5", result[0].ip)
        assertEquals("ap0", result[0].device)
        assertEquals("192.168.43.7", result[1].ip)
    }

    @Test
    fun parseNeighbors_toleratesTrailingUsedField() {
        val raw = "192.168.43.7 dev ap0 lladdr aa:bb:cc:dd:ee:07 STALE used 12/34/56"

        val result = IptablesParser.parseNeighbors(raw)

        assertEquals(1, result.size)
        assertEquals("192.168.43.7", result.single().ip)
        assertEquals("aa:bb:cc:dd:ee:07", result.single().mac)
    }

    @Test
    fun parseDeviceModel_detectsIosAndDesktop() {
        val iphone = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) " +
            "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"
        val windows = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "Chrome/120.0.0.0 Safari/537.36"

        assertEquals("iPhone", PortalController.parseDeviceModel(iphone))
        assertEquals("Windows PC", PortalController.parseDeviceModel(windows))
    }

    @Test
    fun parseChainBytes_sumsBySourceAndSkipsZeroAddress() {
        val raw = """
            Chain FORWARD (policy ACCEPT 0 packets, 0 bytes)
                pkts      bytes target     prot opt in     out     source               destination
                 100       5000 ACCEPT     all  --  wlan0  ap0     192.168.43.5         0.0.0.0/0
                  50       2500 ACCEPT     all  --  wlan0  ap0     192.168.43.5         0.0.0.0/0
                  10       1000 ACCEPT     all  --  wlan0  ap0     192.168.43.6         0.0.0.0/0
                  20       2000 ACCEPT     all  --  wlan0  ap0     0.0.0.0/0            0.0.0.0/0
        """.trimIndent()

        val result = IptablesParser.parseChainBytes(raw)

        assertEquals(2, result.size)
        assertEquals(7500L, result["192.168.43.5"])
        assertEquals(1000L, result["192.168.43.6"])
        assertTrue(!result.containsKey("0.0.0.0"))
    }

    @Test
    fun parseDeviceModel_extractsRealModelFromUserAgent() {
        val ua = "Mozilla/5.0 (Linux; U; Android 14; zh-CN; 23127PN0CC Build/UKQ1.231003.002; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/116.0.0.0 Mobile Safari/537.36"

        assertEquals("23127PN0CC", PortalController.parseDeviceModel(ua))
    }

    @Test
    fun parseDeviceModel_skipsLanguageTagBeforeModel() {
        val ua = "Mozilla/5.0 (Linux; U; Android 9; zh-CN; MI 8 Build/PKQ1.180729.001) " +
            "AppleWebKit/537.36 Mobile Safari/537.36"

        assertEquals("MI 8", PortalController.parseDeviceModel(ua))
    }

    @Test
    fun parseDeviceModel_ignoresReducedGenericUserAgent() {
        val ua = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/116.0.0.0 Mobile Safari/537.36"

        assertEquals(null, PortalController.parseDeviceModel(ua))
    }
}
