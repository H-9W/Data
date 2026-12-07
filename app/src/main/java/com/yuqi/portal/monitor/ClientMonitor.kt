package com.yuqi.portal.monitor

import com.yuqi.portal.core.HotspotInfo
import com.yuqi.portal.core.Shell
import com.yuqi.portal.core.ShellParallel
import com.yuqi.portal.firewall.FirewallGate
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors

data class DeviceSample(
    val ip: String,
    val mac: String,
    val name: String,
    val model: String,
    val online: Boolean,
    val upBps: Long,
    val downBps: Long,
    val totalUp: Long,
    val totalDown: Long,
    val upHistory: List<Long>,
    val downHistory: List<Long>,
    val firstSeen: Long = 0L,
    val onlineSince: Long = 0L,
    val lastSeen: Long = 0L
)

data class MonitorSnapshot(
    val devices: List<DeviceSample>,
    val onlineCount: Int,
    val totalUpBytes: Long,
    val totalDownBytes: Long,
    val totalUpBps: Long,
    val totalDownBps: Long
)

/**
 * 热点客户端发现与流量统计。
 *
 * 数据来源按可靠性排序：
 * 1. `dumpsys tethering` 的 Client Information（系统共享状态，最可靠）；
 * 2. 门户 HTTP 请求的源 IP（设备一定能打开页面，因此项保证设备可见）；
 * 3. `ip neigh` / `/proc/net/arp`（ARP 邻居，可能因休眠过期）；
 * 4. dnsmasq DHCP 租约（补充主机名）。
 *
 * 每次采样把 4 条 shell 命令合并成 1 次 `su -c`，减少 root 调用开销与超时抖动。
 */
class ClientMonitor(
    private val nameProvider: (ip: String) -> String? = { null },
    private val aliasProvider: (mac: String) -> String? = { null },
    private val realNameProvider: (ip: String) -> String? = { null }
) {

    private data class Entry(
        var mac: String,
        var firstSeen: Long,
        var onlineSince: Long,
        var lastSeen: Long,
        var upBytes: Long,
        var downBytes: Long,
        var lastSampleAt: Long,
        var wasOnline: Boolean,
        var httpSeenAt: Long,
        val upHistory: MutableList<Long> = ArrayList(),
        val downHistory: MutableList<Long> = ArrayList()
    )

    private data class NetworkState(
        val neigh: String,
        val arp: String,
        val tether: String,
        val leases: String
    )

    /**
     * 采样串行锁：保证同一时刻只有一轮采样在跑（避免两轮同时累加速率历史）。
     * 只有它包住 shell 读取，**不参与** [entries] 的互斥——
     * 否则门户线程的 [noteIp] 会被一轮 dumpsys 卡住，访客点登录要等一两秒才响应。
     */
    private val sampleLock = Any()

    /** 设备状态互斥锁：只保护内存结构，临界区里没有任何 IO。 */
    private val dataLock = Any()

    private val entries = LinkedHashMap<String, Entry>()
    private val hiddenIps = HashSet<String>()
    private val hiddenMacs = HashSet<String>()

    /**
     * iptables 计数是内核累计值，清空 [entries] 并不会让它归零（1.3.4 修复）。
     * 这里记住「清零时刻」的每个 IP 计数，之后上报增量，统计才真的从 0 开始。
     */
    private val baselineUp = HashMap<String, Long>()
    private val baselineDown = HashMap<String, Long>()
    private var baselinePending = false
    /** 清零过一轮之后为 true：此后新接入的设备也从它出现那一刻开始计数。 */
    private var baselineActive = false

    /** 最近一次网络状态原始输出与读取时间：dumpsys 开销大，按 [STATE_CACHE_MS] 复用。 */
    private data class CachedState(val at: Long, val state: NetworkState)

    /**
     * 1.4：原来用「缓存内容 + 缓存时间」两个 @Volatile 字段，读的一方可能拿到
     * 旧时间戳配新内容（或反过来），把 4 秒缓存判成过期。合成一个不可变对象后读写一致。
     */
    @Volatile
    private var cachedState: CachedState? = null

    /** 多核时把 iptables 计数放到独立线程，与热点状态读取重叠进行。 */
    private val auxExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "yq-monitor-aux").apply { isDaemon = true }
    }

    fun sample(hotspot: HotspotInfo, firewall: FirewallGate?): MonitorSnapshot =
        synchronized(sampleLock) { sampleLocked(hotspot, firewall) }

    private fun sampleLocked(hotspot: HotspotInfo, firewall: FirewallGate?): MonitorSnapshot {
        val now = System.currentTimeMillis()
        // 多核：iptables 计数与热点状态并行读，两者互不依赖；单核仍按原来的顺序执行
        val countersTask = if (firewall != null && Shell.parallelEnabled() && Shell.workerCount() > 1) {
            runCatching { auxExecutor.submit(Callable { firewall.readCounters() }) }.getOrNull()
        } else {
            null
        }
        val state = readNetworkState()
        val counters = when {
            countersTask != null -> runCatching { countersTask.get() }.getOrNull()
            firewall != null -> firewall.readCounters()
            else -> null
        }

        val neighbors = LinkedHashMap<String, NeighborEntry>()
        for (entry in IptablesParser.parseNeighbors(state.neigh)) {
            if (accept(entry, hotspot)) neighbors[entry.ip] = entry
        }
        for (entry in IptablesParser.parseArpTable(state.arp)) {
            if (accept(entry, hotspot)) neighbors.putIfAbsent(entry.ip, entry)
        }

        // 系统共享状态中的客户端列表：设备仍关联热点时一直存在，不会因 ARP 过期而消失
        val tetherClients = IptablesParser.parseTetheringClients(state.tether).associateBy { it.ip }
        val leases = IptablesParser.parseLeases(state.leases)
        val upMap = counters?.first ?: emptyMap()
        val downMap = counters?.second ?: emptyMap()

        // 以下只操作内存结构，临界区短，门户请求不会被采样拖住
        synchronized(dataLock) {
            // 已请求清零：把当前累计计数记为基线，本轮上报的数值才会从 0 开始
            if (baselinePending) {
                baselineUp.clear()
                baselineDown.clear()
                baselineUp.putAll(upMap)
                baselineDown.putAll(downMap)
                baselinePending = false
            }
            val allIps = LinkedHashSet<String>()
            allIps += entries.keys
            allIps += neighbors.keys
            allIps += tetherClients.keys
            allIps += upMap.keys
            allIps += downMap.keys

            val samples = mutableListOf<DeviceSample>()
            val dropList = mutableListOf<String>()

            for (ip in allIps) {
                val neighbor = neighbors[ip]
                val tether = tetherClients[ip]
                var entry = entries[ip]
                val rawUp = upMap[ip] ?: 0L
                val rawDown = downMap[ip] ?: 0L

                if (entry == null) {
                    // 只有出现在邻居表 / 系统共享列表中的设备才自动建档，避免读到无关 IP
                    if (neighbor == null && tether == null) continue
                    // 清零之后才接入的设备：以它第一次出现时的计数为基线，避免继承清零前的累计值
                    if (baselineActive) {
                        baselineUp[ip] = rawUp
                        baselineDown[ip] = rawDown
                    }
                    entry = Entry(
                        mac = neighbor?.mac ?: tether?.mac ?: "ip:$ip",
                        firstSeen = now,
                        onlineSince = now,
                        lastSeen = now,
                        upBytes = 0L,
                        downBytes = 0L,
                        lastSampleAt = 0L,
                        wasOnline = true,
                        httpSeenAt = 0L
                    )
                    entries[ip] = entry
                }

                // 系统共享状态优先，其次 ARP 邻居
                if (neighbor != null) entry.mac = neighbor.mac
                if (tether != null) entry.mac = tether.mac

                val httpRecent = entry.httpSeenAt > 0 && now - entry.httpSeenAt <= HTTP_ONLINE_MS
                val online = tether != null || neighbor != null || httpRecent

                // 管理员移除过的设备：保持隐藏，直到它真正离线后才解除屏蔽
                if (isHidden(ip, entry.mac)) {
                    if (online) {
                        entry.lastSeen = now
                    } else {
                        hiddenIps.remove(ip)
                        hiddenMacs.remove(normalizeMac(entry.mac))
                        dropList += ip
                    }
                    continue
                }

                // 换热点后旧网段的遗留记录，1 分钟后清理，避免列表长期残留
                if (!acceptIp(ip, hotspot) && tether == null && !online && now - entry.lastSeen > STALE_FOREIGN_MS) {
                    dropList += ip
                    continue
                }

                if (!online && now - entry.lastSeen > OFFLINE_TTL_MS) {
                    dropList += ip
                    continue
                }

                if (online) {
                    if (!entry.wasOnline) entry.onlineSince = now
                    entry.lastSeen = now
                }
                entry.wasOnline = online

                // 规则被重建时内核计数会掉回 0，比基线还小：这时把基线跟着下移，避免长期显示 0
                val baseUp = baselineUp[ip] ?: 0L
                if (rawUp < baseUp) baselineUp[ip] = rawUp
                val baseDown = baselineDown[ip] ?: 0L
                if (rawDown < baseDown) baselineDown[ip] = rawDown
                val up = (rawUp - (baselineUp[ip] ?: 0L)).coerceAtLeast(0L)
                val down = (rawDown - (baselineDown[ip] ?: 0L)).coerceAtLeast(0L)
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
                    downHistory = entry.downHistory.toList(),
                    firstSeen = entry.firstSeen,
                    onlineSince = entry.onlineSince,
                    lastSeen = entry.lastSeen
                )
            }

            for (ip in dropList) {
                entries.remove(ip)
                // 1.4：设备记录清掉后基线也跟着回收，长时间运行不会越攒越多
                baselineUp.remove(ip)
                baselineDown.remove(ip)
            }

            return MonitorSnapshot(
                devices = samples.sortedWith(compareByDescending<DeviceSample> { it.online }.thenBy { it.ip }),
                onlineCount = samples.count { it.online },
                totalUpBytes = samples.sumOf { it.totalUp },
                totalDownBytes = samples.sumOf { it.totalDown },
                totalUpBps = samples.sumOf { it.upBps },
                totalDownBps = samples.sumOf { it.downBps }
            )
        }
    }

    /** 门户收到 HTTP 请求时调用：即使 ARP / dumpsys 暂时读不到，设备也会立即出现在列表中。 */
    fun noteIp(ip: String) {
        if (!isValidIpv4(ip)) return
        val now = System.currentTimeMillis()
        synchronized(dataLock) {
            val entry = entries[ip] ?: Entry(
                mac = "ip:$ip",
                firstSeen = now,
                onlineSince = now,
                lastSeen = now,
                upBytes = 0L,
                downBytes = 0L,
                lastSampleAt = 0L,
                wasOnline = true,
                httpSeenAt = 0L
            ).also { entries[ip] = it }
            entry.httpSeenAt = now
            entry.lastSeen = now
            if (!entry.wasOnline) {
                entry.onlineSince = now
                entry.wasOnline = true
            }
        }
    }

    /** 管理员移除设备：从列表隐藏，直到该设备断线重连。 */
    fun hide(mac: String, ip: String) {
        synchronized(dataLock) {
            if (isValidIpv4(ip)) hiddenIps += ip
            val normalized = normalizeMac(mac)
            if (normalized.isNotEmpty()) hiddenMacs += normalized
        }
    }

    /** 设备重新发起认证时解除隐藏（用户主动操作，说明它仍是活跃访客）。 */
    fun reveal(ip: String) {
        synchronized(dataLock) {
            hiddenIps.remove(ip)
            val mac = entries[ip]?.mac ?: "ip:$ip"
            hiddenMacs.remove(normalizeMac(mac))
        }
    }

    /** 只读最近一次采样得到的 MAC，不触发 root 调用。 */
    fun cachedMac(ip: String): String? = synchronized(dataLock) {
        val mac = entries[ip]?.mac
        return if (mac.isNullOrBlank() || mac.startsWith("ip:")) null else mac
    }

    fun resolveMac(ip: String): String? {
        // 先用最近一次采样得到的 MAC，避免每次门户登录都额外拉起一次 su
        cachedMac(ip)?.let { return it }
        // shell 读取放在锁外：这一步可能几百毫秒，不能让门户请求跟着排队
        val raw = Shell.run("ip neigh show $ip 2>/dev/null; cat /proc/net/arp 2>/dev/null", 4000).stdout
        val parsed = IptablesParser.parseNeighbors(raw) + IptablesParser.parseArpTable(raw)
        return parsed.firstOrNull { it.ip == ip }?.mac
    }

    fun reset() {
        synchronized(dataLock) {
            entries.clear()
            hiddenIps.clear()
            hiddenMacs.clear()
            cachedState = null
            baselineUp.clear()
            baselineDown.clear()
            // 下一轮采样先把当前内核计数记为基线，本轮及之后的累计值才从 0 开始
            baselinePending = true
            baselineActive = true
        }
    }

    /** 返回「显示名称 to 设备型号」：显示名称优先昵称，型号单独带回供界面并列展示。 */
    private fun resolveIdentity(ip: String, mac: String, leases: Map<String, String>): Pair<String, String> {
        val alias = if (mac.startsWith("ip:")) null else aliasProvider(mac)
        val nickname = nameProvider(ip)
        val uaModel = realNameProvider(ip)?.takeIf { it.isNotBlank() }
        // UA 型号走代号映射；DHCP 主机名再宽松一点，允许保留人可读的主机名
        val fromUa = uaModel?.let { com.yuqi.portal.util.DeviceModelCatalog.display(it) }
            ?.takeIf { it.isNotBlank() }
        val fromLease = if (uaModel == null) {
            leases[mac.lowercase(Locale.US)]
                ?.let { com.yuqi.portal.util.DeviceModelCatalog.displayHost(it) }
                ?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val autoName = fromUa ?: fromLease
        val preferred = alias?.takeIf { it.isNotBlank() }
            ?: nickname?.takeIf { it.isNotBlank() }
            ?: autoName
        val display = preferred ?: fallbackName(ip, mac)
        val model = autoName?.takeIf { it != display }.orEmpty()
        return display to model
    }

    private fun readNetworkState(): NetworkState {
        val now = System.currentTimeMillis()
        // 多条命令合并成一次 su，但 dumpsys tethering 本身很重：4 秒内直接复用上次结果，
        // 设备出现最多晚 4 秒，量化的流量与速率仍按每轮计数刷新。
        cachedState?.let { if (now - it.at < STATE_CACHE_MS) return it.state }
        // shell 未就绪（未授权 / Shizuku 未连接）时直接跳过，避免每次采样都等一个 8 秒超时
        if (!Shell.isReady()) return NetworkState("", "", "", "")

        // 多核：三条命令分到不同常驻会话同时跑；单核仍合成一次 su，减少往返
        val state = if (Shell.parallelEnabled()) readStateParallel() else readStateCombined()
        if (state.tether.isEmpty() && state.neigh.isEmpty() && state.arp.isEmpty()) return state
        cachedState = CachedState(now, state)
        return state
    }

    private fun readStateCombined(): NetworkState {
        val raw = Shell.run(buildStateCommand(), 8000).stdout
        if (raw.isBlank()) return NetworkState("", "", "", "")
        return NetworkState(
            neigh = raw.substringBefore(MARK_ARP),
            arp = section(raw, MARK_ARP, MARK_TETHER),
            tether = section(raw, MARK_TETHER, MARK_LEASE),
            leases = raw.substringAfter(MARK_LEASE, "")
        )
    }

    private fun readStateParallel(): NetworkState {
        val parts = ShellParallel.groupRun(
            listOf(
                neighCommand() to 8000L,
                tetherCommand() to 8000L,
                leaseCommand() to 8000L
            )
        )
        val neighRaw = parts.getOrNull(0)?.stdout.orEmpty()
        return NetworkState(
            neigh = neighRaw.substringBefore(MARK_ARP),
            arp = neighRaw.substringAfter(MARK_ARP, ""),
            tether = parts.getOrNull(1)?.stdout.orEmpty(),
            leases = parts.getOrNull(2)?.stdout.orEmpty()
        )
    }

    private fun neighCommand(): String =
        "ip neigh show 2>/dev/null | head -n 400; echo '$MARK_ARP'; " +
            "cat /proc/net/arp 2>/dev/null | head -n 400"

    private fun tetherCommand(): String = "dumpsys tethering 2>/dev/null"

    private fun leaseCommand(): String {
        val files = LEASE_FILES.joinToString(" ") { "\"$it\"" }
        return "for f in $files; do [ -r \"\$f\" ] && cat \"\$f\" 2>/dev/null; done; true"
    }

    private fun buildStateCommand(): String {
        val files = LEASE_FILES.joinToString(" ") { "\"$it\"" }
        return buildString {
            append("ip neigh show 2>/dev/null | head -n 400; echo '")
            append(MARK_ARP)
            append("'; cat /proc/net/arp 2>/dev/null | head -n 400; echo '")
            append(MARK_TETHER)
            append("'; dumpsys tethering 2>/dev/null; echo '")
            append(MARK_LEASE)
            append("'; for f in ")
            append(files)
            append("; do [ -r \"\$f\" ] && cat \"\$f\" 2>/dev/null; done; true")
        }
    }

    private fun section(raw: String, start: String, end: String): String {
        val from = raw.indexOf(start)
        if (from < 0) return ""
        val after = from + start.length
        val to = raw.indexOf(end, after)
        return if (to < 0) raw.substring(after) else raw.substring(after, to)
    }

    private fun accept(entry: NeighborEntry, hotspot: HotspotInfo): Boolean {
        if (entry.device.isNotEmpty() && entry.device == hotspot.interfaceName) return true
        return acceptIp(entry.ip, hotspot)
    }

    private fun acceptIp(ip: String, hotspot: HotspotInfo): Boolean =
        sameSubnet(ip, hotspot.gatewayIp, hotspot.prefixLength)

    private fun isHidden(ip: String, mac: String): Boolean =
        ip in hiddenIps || normalizeMac(mac) in hiddenMacs

    private fun normalizeMac(mac: String): String =
        if (mac.startsWith("ip:")) "" else mac.trim().lowercase(Locale.US)

    private fun fallbackName(ip: String, mac: String): String {
        val tail = if (mac.count { it == ':' } == 5) {
            mac.replace(":", "").takeLast(4).uppercase(Locale.US)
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
        private const val OFFLINE_TTL_MS = 15 * 60 * 1000L
        private const val STALE_FOREIGN_MS = 60 * 1000L
        private const val HTTP_ONLINE_MS = 45 * 1000L
        private const val STATE_CACHE_MS = 4_000L

        private const val MARK_ARP = "##YQ_ARP##"
        private const val MARK_TETHER = "##YQ_TETHER##"
        private const val MARK_LEASE = "##YQ_LEASE##"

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

        private val IPV4 = Regex("^(\\d{1,3}(?:\\.\\d{1,3}){3})$")

        private fun isValidIpv4(ip: String): Boolean {
            val match = IPV4.matchEntire(ip.trim()) ?: return false
            return match.groupValues[1].split('.').all { it.toIntOrNull()?.let { v -> v in 0..255 } == true }
        }

        private fun sameSubnet(ip: String, gateway: String, prefix: Int): Boolean {
            val a = octets(ip) ?: return false
            val g = octets(gateway) ?: return false
            val bits = prefix.coerceIn(8, 32)
            val mask = if (bits == 32) 0xFFFFFFFFL else (0xFFFFFFFFL shl (32 - bits)) and 0xFFFFFFFFL
            return (toLong(a) and mask) == (toLong(g) and mask)
        }

        private fun octets(ip: String): IntArray? {
            val parts = ip.split('.')
            if (parts.size != 4) return null
            val values = parts.map { it.toIntOrNull() ?: return null }
            if (values.any { it !in 0..255 }) return null
            return values.toIntArray()
        }

        private fun toLong(octets: IntArray): Long =
            (octets[0].toLong() shl 24) or (octets[1].toLong() shl 16) or
                (octets[2].toLong() shl 8) or octets[3].toLong()
    }
}
