package com.yuqi.portal.monitor

data class NeighborEntry(val ip: String, val mac: String, val state: String)

data class TetherClient(val ip: String, val mac: String)

object IptablesParser {

    private val IPV4 = Regex("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b")
    private val NEIGH = Regex(
        "^(\\d{1,3}(?:\\.\\d{1,3}){3})\\s+(?:dev\\s+\\S+\\s+)?(?:lladdr\\s+([0-9a-fA-F:]{17})\\s+)?(\\S+)\\s*$"
    )
    private val TETHER_CLIENT = Regex(
        "client:\\s*/(\\d{1,3}(?:\\.\\d{1,3}){3})\\s*\\(([0-9a-fA-F:]{17})\\)"
    )

    fun parseNeighbors(raw: String): List<NeighborEntry> {
        val result = mutableListOf<NeighborEntry>()
        for (line in raw.lineSequence()) {
            val text = line.trim()
            if (text.isEmpty()) continue
            val match = NEIGH.find(text) ?: continue
            val ip = match.groupValues[1]
            val mac = match.groupValues[2]
            val state = match.groupValues[3].uppercase()
            if (state.contains("FAILED") || state.contains("INCOMPLETE")) continue
            if (mac.isEmpty()) continue
            result += NeighborEntry(ip, mac.lowercase(), state)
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
}
