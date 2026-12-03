package com.yuqi.portal.monitor

import com.yuqi.portal.core.HotspotInfo
import com.yuqi.portal.core.RootShell
import com.yuqi.portal.firewall.FirewallGate

data class DeviceSample(
    val ip: String, val mac: String, val name: String, val model: String, val online: Boolean,
    val upBps: Long, val downBps: Long, val totalUp: Long, val totalDown: Long,
    val upHistory: List<Long>, val downHistory: List<Long>
)

data class MonitorSnapshot(
    val devices: List<DeviceSample>,
    val onlineCount: Int,
    val totalUpBytes: Long,
    val totalDownBytes: Long,
    val totalUpBps: Long,
    val totalDownBps: Long
)

class ClientMonitor(
    private val nameProvider: (ip: String) -> String? = { null },
    private val aliasProvider: (mac: String) -> String? = { null },
    private val realNameProvider: (ip: String) -> String? = { null }
) {

    private data class Entry(
        var mac: String,
        var lastSeen: Long,
        var upBytes: Long,
        var downBytes: Long,
        var lastSampleAt: Long,
        val upHistory: MutableList<Long> = ArrayList(),
        val downHistory: MutableList<Long> = ArrayList()
    )

    private val entries = LinkedHashMap<String, Entry>()

    @Synchronized
    fun sample(hotspot: HotspotInfo, firewall: FirewallGate?): MonitorSnapshot {
        val now = System.currentTimeMillis()
        val rawNeighbors = RootShell.run("ip neigh show dev ${hotspot.interfaceName}").stdout
        val neighbors = IptablesParser.parseNeighbors(rawNeighbors)
        // 系统共享状态中的客户端列表：设备仍关联热点时一直存在，不会因 ARP 过期而消失
        val tetherRaw = RootShell.run("dumpsys tethering 2>/dev/null", 5000).stdout
        val tetherClients = IptablesParser.parseTetheringClients(tetherRaw).associateBy { it.ip }
        val leases = IptablesParser.parseLeases(readLeaseFiles())
        val upMap = firewall?.readUpBytes() ?: emptyMap()
        val downMap = firewall?.readDownBytes() ?: emptyMap()

        val neighborByIp = neighbors.associateBy { it.ip }
        val allIps = LinkedHashSet<String>()
        allIps += entries.keys
        allIps += neighborByIp.keys
        allIps += tetherClients.keys
        allIps += upMap.keys
        allIps += downMap.keys

        val samples = mutableListOf<DeviceSample>()
        for (ip in allIps) {
            val neighbor = neighborByIp[ip]
            val tether = tetherClients[ip]
            var entry = entries[ip]
            if (entry == null) {
                entry = Entry(
                    mac = tether?.mac ?: neighbor?.mac ?: "ip:$ip",
                    lastSeen = now,
                    upBytes = 0L,
                    downBytes = 0L,
                    lastSampleAt = 0L
                )
                entries[ip] = entry
            }
            if (tether != null) {
                entry.mac = tether.mac
                entry.lastSeen = now
            }
            if (neighbor != null) {
                entry.mac = neighbor.mac
                entry.lastSeen = now
            }
            if (now - entry.lastSeen > OFFLINE_TTL_MS) {
                entries.remove(ip)
                continue
            }

            val online = tether != null || neighbor != null
            val up = upMap[ip] ?: 0L
            val down = downMap[ip] ?: 0L
            val elapsed = now - entry.lastSampleAt
            val upBps = if (online && entry.lastSampleAt > 0) {
                SpeedCalculator.rate(entry.upBytes, up, elapsed)
            } else 0L
            val downBps = if (online && entry.lastSampleAt > 0) {
                SpeedCalculator.rate(entry.downBytes, down, elapsed)
            } else 0L
            entry.upBytes = up
            entry.downBytes = down
            entry.lastSampleAt = now

            appendHistory(entry.upHistory, upBps)
            appendHistory(entry.downHistory, downBps)

            val identity = resolveIdentity(ip, entry.mac, leases)
            samples += DeviceSample(
                ip = ip,
                mac = entry.mac,
                name = identity.first,
                model = identity.second,
                online = online,
                upBps = upBps,
                downBps = downBps,
                totalUp = up,
                totalDown = down,
                upHistory = entry.upHistory.toList(),
                downHistory = entry.downHistory.toList()
            )
        }

        val onlineCount = samples.count { it.online }
        return MonitorSnapshot(
            devices = samples.sortedWith(compareByDescending<DeviceSample> { it.online }.thenBy { it.ip }),
            onlineCount = onlineCount,
            totalUpBytes = samples.sumOf { it.totalUp },
            totalDownBytes = samples.sumOf { it.totalDown },
            totalUpBps = samples.sumOf { it.upBps },
            totalDownBps = samples.sumOf { it.downBps }
        )
    }

    @Synchronized
    fun resolveMac(ip: String): String? {
        val raw = RootShell.run("ip neigh show $ip").stdout
        IptablesParser.parseNeighbors(raw).firstOrNull { it.ip == ip }?.let { return it.mac }
        val mac = entries[ip]?.mac
        return if (mac.isNullOrBlank() || mac.startsWith("ip:")) null else mac
    }

    @Synchronized
    fun reset() {
        entries.clear()
    }

    /** 返回「显示名称 to 设备型号」：显示名称优先昵称，型号单独带回供界面并列展示。 */
    private fun resolveIdentity(ip: String, mac: String, leases: Map<String, String>): Pair<String, String> {
        val alias = if (mac.startsWith("ip:")) null else aliasProvider(mac)
        val nickname = nameProvider(ip)
        val autoName = realNameProvider(ip)?.takeIf { it.isNotBlank() } ?: leases[mac.lowercase()]
        val preferred = alias?.takeIf { it.isNotBlank() }
            ?: nickname?.takeIf { it.isNotBlank() }
            ?: autoName
        val display = preferred ?: fallbackName(ip, mac)
        val model = autoName?.takeIf { it != display }.orEmpty()
        return display to model
    }

    /** 不同 Android 版本/厂商的 dnsmasq 租约路径并不统一，逐个尝试读取。 */
    private fun readLeaseFiles(): String {
        val files = LEASE_FILES.joinToString(" ")
        val command = "for f in $files; do [ -r \"\$f\" ] && cat \"\$f\" 2>/dev/null; done; true"
        return RootShell.run(command, 4000).stdout
    }

    private fun fallbackName(ip: String, mac: String): String {
        val tail = if (mac.count { it == ':' } == 5) {
            mac.replace(":", "").takeLast(4).uppercase()
        } else {
            val digits = ip.filter { it.isDigit() }
            if (digits.length >= 4) digits.takeLast(4) else "0000"
        }
        return "设备-$tail"
    }

    private fun appendHistory(history: MutableList<Long>, value: Long) {
        if (history.isEmpty()) repeat(HISTORY_SIZE - 1) { history.add(0L) }
        history.add(value)
        while (history.size > HISTORY_SIZE) history.removeAt(0)
    }

    companion object {
        private const val HISTORY_SIZE = 60
        private const val OFFLINE_TTL_MS = 30 * 60 * 1000L

        private val LEASE_FILES = listOf(
            "/data/misc/dhcp/dnsmasq.leases",
            "/data/misc/dhcp/dnsmasq.lease",
            "/data/misc/apexdata/com.android.tethering/dnsmasq/dnsmasq.leases",
            "/data/misc/apexdata/com.android.tethering/files/dnsmasq/dnsmasq.leases",
            "/data/misc/softap/dnsmasq.leases",
            "/data/misc/wifi/dnsmasq.leases",
            "/data/vendor/dhcp/dnsmasq.leases",
            "/data/vendor/softap/dnsmasq.leases"
        )
    }
}
