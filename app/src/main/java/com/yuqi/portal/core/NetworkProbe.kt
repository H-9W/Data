package com.yuqi.portal.core

import androidx.compose.runtime.Immutable
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

@Immutable
data class HotspotInfo(
    val interfaceName: String,
    val gatewayIp: String,
    val prefixLength: Int = 24
)

/**
 * 热点检测结果，附带诊断信息用于界面与日志排查。
 */
data class HotspotDetection(
    val hotspot: HotspotInfo?,
    val source: String,
    val candidates: List<String>,
    val tetheredInterfaces: List<String>
)

/**
 * 热点检测：优先走 Java 网卡枚举（无需 root、无 su 延迟），
 * 再用 root 的 `ip -4 addr show` 补齐，并用 `dumpsys tethering` 确认「已共享」的接口。
 * root 命令结果做短缓存，避免每次轮询都拉起 su。
 */
object NetworkProbe {

    private val IPV4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val IFACE_LINE = Regex("^\\d+:\\s+([^:@\\s]+)")
    private val INET_LINE = Regex("inet\\s+(\\d{1,3}(?:\\.\\d{1,3}){3})/(\\d{1,2})")

    /** 明确的软热点命名规则（不同厂商/系统版本命名差异较大）。 */
    private val USB_OR_BT = Regex("^(rndis\\d*|usb\\d*|bt-pan\\d*|bt\\d+|eth\\d+)$")
    private val BRIDGE = Regex("^(br\\d*|bridge\\d*|bridge)$")
    /** 接口名会进入 root shell 命令，手动输入必须严格白名单校验。 */
    private val IFACE_NAME = Regex("^[A-Za-z][A-Za-z0-9_.-]{0,31}$")

    private val EXCLUDED_PREFIX = listOf(
        "lo", "rmnet", "ccmni", "dummy", "p2p", "sit", "ip6tnl", "tun", "tap",
        "clat", "v4-", "ipsec", "erspan", "veth", "ifb", "wlan0.", "macsec", "hwsim"
    )

    private const val TETHER_CACHE_MS = 10_000L
    private const val IP_ADDR_CACHE_MS = 6_000L

    fun detectHotspot(overrideIface: String?, overrideGateway: String?): HotspotInfo? =
        detect(overrideIface, overrideGateway).hotspot

    fun detect(overrideIface: String?, overrideGateway: String?): HotspotDetection {
        val iface = overrideIface?.trim().orEmpty()
            .takeIf { it.isEmpty() || IFACE_NAME.matches(it) }.orEmpty()
        val gateway = overrideGateway?.trim().orEmpty()

        val tethered = detectTetheredInterfaces()
        val candidates = scanCandidates(tethered)
        val described = candidates.map { "${it.iface}=${it.ip}${if (it.tethered) "(已共享)" else ""}" }

        // 1) 手动指定网关：优先精确匹配
        if (gateway.isNotEmpty() && isIPv4(gateway)) {
            val byGateway = candidates.firstOrNull { it.ip == gateway }
            if (byGateway != null) {
                return HotspotDetection(
                    HotspotInfo(byGateway.iface, byGateway.ip, byGateway.prefix),
                    "手动网关", described, tethered
                )
            }
            if (iface.isNotEmpty()) {
                return HotspotDetection(HotspotInfo(iface, gateway), "手动指定", described, tethered)
            }
        }

        // 2) 手动指定接口
        if (iface.isNotEmpty()) {
            candidates.firstOrNull { it.iface == iface }?.let {
                return HotspotDetection(HotspotInfo(it.iface, it.ip, it.prefix), "手动接口", described, tethered)
            }
        }

        // 3) 自动评分
        val best = candidates.maxByOrNull { it.score() }
            ?: return HotspotDetection(null, "未发现可用网络接口", described, tethered)
        return HotspotDetection(
            HotspotInfo(best.iface, best.ip, best.prefix),
            if (best.tethered) "系统共享状态" else "网卡识别",
            described,
            tethered
        )
    }

    @Volatile
    private var cachedBinary: String? = null

    fun detectIptablesBinary(): String? {
        cachedBinary?.let { return it }
        for (candidate in listOf("iptables", "iptables-nft")) {
            val res = Shell.run("command -v $candidate 2>/dev/null", 4000)
            if (res.stdout.trim().isNotEmpty()) return candidate.also { cachedBinary = it }
        }
        val fallback = Shell.run("ls /system/bin/iptables /system/bin/iptables-nft 2>/dev/null", 4000)
        val names = fallback.stdout.lineSequence()
            .map { it.trim().substringAfterLast('/') }
            .filter { it == "iptables" || it == "iptables-nft" }
            .toList()
        val found = when {
            names.contains("iptables") -> "iptables"
            names.contains("iptables-nft") -> "iptables-nft"
            else -> null
        }
        cachedBinary = found
        return found
    }

    fun isIPv4(value: String): Boolean {
        val match = IPV4.matchEntire(value.trim()) ?: return false
        return match.groupValues.drop(1).all { it.toIntOrNull()?.let { v -> v in 0..255 } == true }
    }

    private data class Candidate(
        val iface: String,
        val ip: String,
        val prefix: Int,
        val tethered: Boolean
    ) {
        fun score(): Int {
            if (tethered) return 1000
            var base = when {
                iface.startsWith("ap") || iface.startsWith("swlan") ||
                    iface.startsWith("softap") || iface.startsWith("wifi_ap") -> 700
                Regex("^wlan[1-9]\\d*$").matches(iface) -> 650
                BRIDGE.matches(iface) -> 500
                USB_OR_BT.matches(iface) -> 300
                iface == "wlan0" -> 200
                else -> 100
            }
            // Android 软热点默认网段（192.168.43.x）优先级更高
            if (ip.startsWith("192.168.43.")) base += 30
            else if (ip.startsWith("192.168.42.")) base += 20
            else if (ip.startsWith("172.20.10.")) base += 10
            if (ip.endsWith(".1")) base += 15
            return base + privateRank(ip)
        }
    }

    /**
     * 读取系统共享状态：`dumpsys tethering` 中出现 ap0 / wifi 等接口时视为已开启热点。
     * 无 root 或命令失败时返回空集合，不影响其它检测路径。
     */
    @Volatile
    private var tetherCacheAt = 0L

    @Volatile
    private var tetherCache: List<String> = emptyList()

    private fun detectTetheredInterfaces(): List<String> {
        val now = System.currentTimeMillis()
        if (now - tetherCacheAt < TETHER_CACHE_MS) return tetherCache
        tetherCacheAt = now
        if (!Shell.isReady()) {
            tetherCache = emptyList()
            return tetherCache
        }
        val raw = runCatching { Shell.run("dumpsys tethering 2>/dev/null", 5000) }
            .getOrNull()?.stdout.orEmpty()
        // 只有明确处于共享状态时才信任 dumpsys，避免把未激活的接口当成热点
        if (raw.isBlank() || !raw.contains("TETHERED", ignoreCase = true)) {
            tetherCache = emptyList()
            return tetherCache
        }

        val names = LinkedHashSet<String>()
        val patterns = listOf(
            Regex("iface=([A-Za-z][A-Za-z0-9_.-]*)"),
            Regex("([A-Za-z][A-Za-z0-9_]*)\\s*-\\s*-?TetheredState"),
            Regex("adding IpServer for:\\s*([A-Za-z][A-Za-z0-9_.-]*)"),
            Regex("IPv4 forwarding \\[([A-Za-z][A-Za-z0-9_.-]*)\\]"),
            Regex("SoftAp.*?interface[:\\s]+([A-Za-z][A-Za-z0-9_.-]*)", RegexOption.IGNORE_CASE)
        )
        for (line in raw.lineSequence()) {
            for (p in patterns) {
                p.find(line)?.groupValues?.getOrNull(1)?.let { if (!isExcluded(it)) names += it }
            }
        }
        return names.toList().also { tetherCache = it }
    }

    @Volatile
    private var ipAddrCacheAt = 0L

    @Volatile
    private var ipAddrCache = ""

    private fun readIpAddr(): String {
        val now = System.currentTimeMillis()
        if (now - ipAddrCacheAt < IP_ADDR_CACHE_MS) return ipAddrCache
        ipAddrCacheAt = now
        ipAddrCache = if (Shell.isReady()) {
            Shell.run("ip -4 addr show 2>/dev/null", 4000).stdout
        } else {
            ""
        }
        return ipAddrCache
    }

    private fun scanCandidates(tethered: List<String>): List<Candidate> {
        val merged = LinkedHashMap<String, Candidate>()

        // Java 网卡枚举：无需 root，速度快
        runCatching {
            val nics = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            for (nic in Collections.list(nics)) {
                if (!runCatching { nic.isUp }.getOrDefault(false)) continue
                if (runCatching { nic.isLoopback }.getOrDefault(false)) continue
                val name = nic.name ?: continue
                if (isExcluded(name)) continue
                val interfaces = runCatching { nic.interfaceAddresses }.getOrDefault(emptyList())
                for (ia in interfaces) {
                    val addr = ia.address as? Inet4Address ?: continue
                    val ip = addr.hostAddress ?: continue
                    if (!isIPv4(ip) || isLinkLocal(ip) || privateRank(ip) == 0) continue
                    if (!acceptInterface(name, ip, name in tethered)) continue
                    merged["$name|$ip"] = Candidate(
                        name, ip, ia.networkPrefixLength.toInt().coerceIn(1, 32), name in tethered
                    )
                }
            }
        }

        // root `ip -4 addr show` 补齐 Java 枚举遗漏的接口（带 6 秒缓存）
        val raw = readIpAddr()
        if (raw.isNotBlank()) {
            var current: String? = null
            for (line in raw.lineSequence()) {
                val ifaceMatch = IFACE_LINE.find(line)
                if (ifaceMatch != null) {
                    current = ifaceMatch.groupValues[1]
                    continue
                }
                val inetMatch = INET_LINE.find(line) ?: continue
                val name = current ?: continue
                if (isExcluded(name)) continue
                val ip = inetMatch.groupValues[1]
                val prefix = inetMatch.groupValues[2].toIntOrNull() ?: 24
                if (!isIPv4(ip) || isLinkLocal(ip) || privateRank(ip) == 0) continue
                if (!acceptInterface(name, ip, name in tethered)) continue
                merged.getOrPut("$name|$ip") { Candidate(name, ip, prefix, name in tethered) }
            }
        }
        return merged.values.toList()
    }

    /**
     * wlan0 通常是手机连接路由器的 STA 地址，只有以 .1 结尾或系统确认共享时才当作热点。
     */
    private fun acceptInterface(name: String, ip: String, tethered: Boolean): Boolean {
        if (isExcluded(name)) return false
        if (name == "wlan0") return tethered || ip.endsWith(".1")
        return true
    }

    private fun isExcluded(name: String): Boolean {
        val lower = name.lowercase()
        return EXCLUDED_PREFIX.any { lower.startsWith(it) }
    }

    private fun isLinkLocal(ip: String): Boolean = ip.startsWith("169.254.")

    private fun privateRank(ip: String): Int {
        val parts = ip.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size != 4) return 0
        return when {
            parts[0] == 192 && parts[1] == 168 -> 3
            parts[0] == 10 -> 2
            parts[0] == 172 && parts[1] in 16..31 -> 1
            else -> 0
        }
    }
}
