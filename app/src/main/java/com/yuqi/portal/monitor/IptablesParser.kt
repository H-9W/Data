package com.yuqi.portal.monitor

data class NeighborEntry(val ip: String, val mac: String, val state: String, val device: String = "")

data class TetherClient(val ip: String, val mac: String)

object IptablesParser {

    private val IPV4 = Regex("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b")
    private val IPV4_AT_START = Regex("^(\\d{1,3}(?:\\.\\d{1,3}){3})\\b")
    private val MAC_ADDRESS = Regex("\\b([0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5})\\b")
    private val NEIGH_STATE = Regex(
        "\\b(REACHABLE|STALE|DELAY|PROBE|PERMANENT|FAILED|INCOMPLETE|NONE)\\b",
        RegexOption.IGNORE_CASE
    )

    /** `client: /10.112.101.99 (22:b4:d8:4b:bb:af)`，兼容有无斜杠、有无空格。 */
    private val TETHER_CLIENT = Regex(
        "client:\\s*/?\\s*(\\d{1,3}(?:\\.\\d{1,3}){3})\\s*\\(?\\s*([0-9a-fA-F:]{17})",
        RegexOption.IGNORE_CASE
    )

    /** `/proc/net/arp` 行：IP 类型 标志 物理地址 掩码 接口。 */
    private val ARP_LINE = Regex(
        "^(\\d{1,3}(?:\\.\\d{1,3}){3})\\s+0x[0-9a-fA-F]+\\s+0x([0-9a-fA-F]+)\\s+" +
            "([0-9a-fA-F:]{17})\\s+(\\S+)\\s+(\\S+)\\s*$"
    )

    /**
     * 解析 `ip neigh` 输出。Android 各版本格式差异很大：
     * 带 `dev ap0 lladdr ...`、不带 dev、末尾附带 `used 0/0/0` 等。
     * 这里只认行首 IP、任意位置的 MAC 与状态词，容错性更好。
     */
    fun parseNeighbors(raw: String): List<NeighborEntry> {
        val result = mutableListOf<NeighborEntry>()
        for (line in raw.lineSequence()) {
            val text = line.trim()
            if (text.isEmpty()) continue
            val ip = IPV4_AT_START.find(text)?.groupValues?.get(1) ?: continue
            val mac = MAC_ADDRESS.find(text)?.groupValues?.get(1)?.lowercase() ?: continue
            if (mac == ZERO_MAC) continue
            val state = NEIGH_STATE.find(text)?.groupValues?.get(1)?.uppercase() ?: "STALE"
            if (state == "FAILED" || state == "INCOMPLETE") continue
            val device = Regex("\\bdev\\s+(\\S+)").find(text)?.groupValues?.get(1).orEmpty()
            result += NeighborEntry(ip, mac, state, device)
        }
        return result
    }

    /**
     * 解析 `/proc/net/arp`：不依赖 `ip` 命令，部分机型 / 旧内核上更可靠。
     * 只保留 Flags 含 0x2（COMPLETE）的条目。
     */
    fun parseArpTable(raw: String): List<NeighborEntry> {
        val result = mutableListOf<NeighborEntry>()
        for (line in raw.lineSequence()) {
            val text = line.trim()
            if (text.isEmpty() || text.startsWith("IP address")) continue
            val match = ARP_LINE.find(text) ?: continue
            val ip = match.groupValues[1]
            val flags = match.groupValues[2].toIntOrNull(16) ?: 0
            val mac = match.groupValues[3].lowercase()
            val device = match.groupValues[5]
            if (flags and 0x2 == 0) continue
            if (mac == ZERO_MAC) continue
            result += NeighborEntry(ip, mac, "ARP", device)
        }
        return result
    }

    /**
     * 解析 `dumpsys tethering` 的 Client Information 段：
     * `client: /10.112.101.99 (22:b4:d8:4b:bb:af)`
     * 该列表只包含当前仍关联热点的设备，比 ARP 邻居表稳定。
     */
    fun parseTetheringClients(raw: String): List<TetherClient> {
        val result = LinkedHashMap<String, TetherClient>()
        for (match in TETHER_CLIENT.findAll(raw)) {
            val ip = match.groupValues[1]
            val mac = match.groupValues[2].lowercase()
            if (mac == ZERO_MAC) continue
            result.putIfAbsent(ip, TetherClient(ip, mac))
        }
        return result.values.toList()
    }

    /** dnsmasq 租约：expiry mac ip hostname clientid */
    fun parseLeases(raw: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (line in raw.lineSequence()) {
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 4) continue
            val mac = parts[1].lowercase()
            if (mac.count { it == ':' } != 5) continue
            val hostname = parts[3]
            if (hostname.isBlank() || hostname == "*") continue
            result[mac] = hostname
        }
        return result
    }

    /** 每行格式：pkts bytes target ... source destination，取最后两个 IPv4 中的源地址。 */
    fun parseChainBytes(raw: String): Map<String, Long> {
        val result = LinkedHashMap<String, Long>()
        for (line in raw.lineSequence()) {
            val text = line.trim()
            if (text.isEmpty() || text.startsWith("Chain") || text.contains("pkts")) continue
            val parts = text.split(Regex("\\s+"))
            if (parts.size < 2) continue
            val bytes = parts[1].toLongOrNull() ?: continue
            val ips = IPV4.findAll(text).map { it.groupValues[1] }.toList()
            if (ips.size < 2) continue
            val ip = ips[ips.size - 2]
            if (ip == "0.0.0.0") continue
            result[ip] = (result[ip] ?: 0L) + bytes
        }
        return result
    }

    private const val ZERO_MAC = "00:00:00:00:00:00"
}
