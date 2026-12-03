package com.yuqi.portal.firewall

import com.yuqi.portal.core.RootShell
import com.yuqi.portal.monitor.IptablesParser

/**
 * 所有规则命令均带 -w，失败返回 false 而不抛异常。
 */
class FirewallGate(private val binary: String = "iptables") {

    @Volatile
    private var installed = false

    private var iface: String? = null
    private var gatewayIp: String? = null
    private var portalPort: Int = 8080

    private val counterIps = HashSet<String>()

    @Synchronized
    fun install(iface: String, gatewayIp: String, portalPort: Int): Boolean {
        // 纵深防御：所有参数都会拼进 root shell 命令，必须先校验再执行
        if (!isValidIface(iface) || !isValidIp(gatewayIp) || portalPort !in 1..65535) return false
        uninstall()
        this.iface = iface
        this.gatewayIp = gatewayIp
        this.portalPort = portalPort

        val results = mutableListOf<Boolean>()

        // NAT：80 端口劫持到内嵌门户；先清空，避免残留规则累积
        run("-t", "nat", "-N", CHAIN_NAT)
        run("-t", "nat", "-F", CHAIN_NAT)
        results += run(
            "-t", "nat", "-A", CHAIN_NAT,
            "-i", iface, "-p", "tcp", "--dport", "80",
            "-j", "DNAT", "--to-destination", "$gatewayIp:$portalPort"
        ).ok
        if (!run("-t", "nat", "-C", "PREROUTING", "-i", iface, "-j", CHAIN_NAT).ok) {
            results += run("-t", "nat", "-I", "PREROUTING", "1", "-i", iface, "-j", CHAIN_NAT).ok
        }

        // 计数链：必须放在准入链之前，因为 YQ_GATE 内的 ACCEPT 会终止 FORWARD 遍历
        run("-N", CHAIN_UP)
        run("-F", CHAIN_UP)
        run("-N", CHAIN_DOWN)
        run("-F", CHAIN_DOWN)
        run("-A", CHAIN_UP, "-j", "RETURN")
        run("-A", CHAIN_DOWN, "-j", "RETURN")
        if (!run("-C", "FORWARD", "-i", iface, "-j", CHAIN_UP).ok) {
            results += run("-I", "FORWARD", "1", "-i", iface, "-j", CHAIN_UP).ok
        }
        if (!run("-C", "FORWARD", "-o", iface, "-j", CHAIN_DOWN).ok) {
            results += run("-I", "FORWARD", "2", "-o", iface, "-j", CHAIN_DOWN).ok
        }

        // 准入：未放行设备一律 DROP；先清空，保证每次只有一条默认 DROP
        run("-N", CHAIN_GATE)
        run("-F", CHAIN_GATE)
        results += run("-A", CHAIN_GATE, "-j", "DROP").ok
        if (!run("-C", "FORWARD", "-i", iface, "-j", CHAIN_GATE).ok) {
            results += run("-I", "FORWARD", "3", "-i", iface, "-j", CHAIN_GATE).ok
        }

        counterIps.clear()
        installed = results.all { it }
        return installed
    }

    @Synchronized
    fun uninstall() {
        deleteJumps(listOf("-t", "nat"), "PREROUTING", CHAIN_NAT)
        deleteJumps(emptyList(), "FORWARD", CHAIN_GATE, CHAIN_UP, CHAIN_DOWN)

        iface?.let { name ->
            while (run("-t", "nat", "-D", "PREROUTING", "-i", name, "-j", CHAIN_NAT).ok) Unit
            while (run("-D", "FORWARD", "-i", name, "-j", CHAIN_GATE).ok) Unit
            while (run("-D", "FORWARD", "-i", name, "-j", CHAIN_UP).ok) Unit
            while (run("-D", "FORWARD", "-o", name, "-j", CHAIN_DOWN).ok) Unit
        }

        run("-t", "nat", "-F", CHAIN_NAT)
        run("-t", "nat", "-X", CHAIN_NAT)
        run("-F", CHAIN_GATE)
        run("-X", CHAIN_GATE)
        run("-F", CHAIN_UP)
        run("-X", CHAIN_UP)
        run("-F", CHAIN_DOWN)
        run("-X", CHAIN_DOWN)

        synchronized(counterIps) { counterIps.clear() }
        installed = false
        iface = null
    }

    @Synchronized
    fun allow(ip: String): Boolean {
        if (!isValidIp(ip)) return false
        var ok = true
        if (!run("-t", "nat", "-C", CHAIN_NAT, "-s", ip, "-j", "RETURN").ok) {
            ok = run("-t", "nat", "-I", CHAIN_NAT, "1", "-s", ip, "-j", "RETURN").ok && ok
        }
        if (!run("-C", CHAIN_GATE, "-s", ip, "-j", "ACCEPT").ok) {
            ok = run("-I", CHAIN_GATE, "1", "-s", ip, "-j", "ACCEPT").ok && ok
        }
        ensureCounterRules(listOf(ip))
        return ok
    }

    @Synchronized
    fun revoke(ip: String) {
        if (!isValidIp(ip)) return
        while (run("-t", "nat", "-D", CHAIN_NAT, "-s", ip, "-j", "RETURN").ok) Unit
        while (run("-D", CHAIN_GATE, "-s", ip, "-j", "ACCEPT").ok) Unit
    }

    @Synchronized
    fun ensureCounterRules(ips: Collection<String>) {
        for (ip in ips) {
            if (!isValidIp(ip)) continue
            if (counterIps.contains(ip)) continue
            val upOk = run("-I", CHAIN_UP, "1", "-s", ip, "-j", "RETURN").ok
            val downOk = run("-I", CHAIN_DOWN, "1", "-d", ip, "-j", "RETURN").ok
            if (upOk || downOk) counterIps.add(ip)
        }
    }

    fun readUpBytes(): Map<String, Long> =
        IptablesParser.parseChainBytes(run("-nvxL", CHAIN_UP).stdout)

    fun readDownBytes(): Map<String, Long> =
        parseChainBytesByDestination(run("-nvxL", CHAIN_DOWN).stdout)

    @Synchronized
    fun isInstalled(): Boolean {
        if (installed) return true
        val nat = run("-t", "nat", "-S", "PREROUTING")
        val forward = run("-S", "FORWARD")
        return nat.stdout.contains(CHAIN_NAT) && forward.stdout.contains(CHAIN_GATE)
    }

    private fun run(vararg args: String): com.yuqi.portal.core.ShellResult {
        val command = buildString {
            append(binary)
            append(" -w")
            for (arg in args) append(' ').append(arg)
        }
        return RootShell.run(command)
    }

    /** -S 输出中精确删除包含目标链的跳转规则，兼容接口名已变化的情况。 */
    private fun deleteJumps(table: List<String>, chain: String, vararg targets: String) {
        val res = run(*(table + listOf("-S", chain)).toTypedArray())
        if (!res.ok) return
        for (line in res.stdout.lineSequence()) {
            val rule = line.trim()
            if (!rule.startsWith("-A ")) continue
            if (targets.none { rule.contains(it) }) continue
            val deleteArgs = rule.replaceFirst("-A ", "-D ").split(Regex("\\s+"))
            run(*(table + deleteArgs).toTypedArray())
        }
    }

    private fun parseChainBytesByDestination(raw: String): Map<String, Long> {
        val result = LinkedHashMap<String, Long>()
        for (line in raw.lineSequence()) {
            val text = line.trim()
            if (text.isEmpty() || text.startsWith("Chain") || text.contains("pkts")) continue
            val parts = text.split(Regex("\\s+"))
            if (parts.size < 2) continue
            val bytes = parts[1].toLongOrNull() ?: continue
            val ips = IPV4.findAll(text).map { it.groupValues[1] }.toList()
            if (ips.size < 2) continue
            val ip = ips.last()
            if (ip == "0.0.0.0") continue
            result[ip] = (result[ip] ?: 0L) + bytes
        }
        return result
    }

    companion object {
        private const val CHAIN_NAT = "YQ_NAT"
        private const val CHAIN_GATE = "YQ_GATE"
        private const val CHAIN_UP = "YQ_UP"
        private const val CHAIN_DOWN = "YQ_DOWN"
        private val IPV4 = Regex("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b")
        private val IFACE_NAME = Regex("^[A-Za-z][A-Za-z0-9_.-]{0,31}$")

        private fun isValidIface(value: String): Boolean = IFACE_NAME.matches(value.trim())

        private fun isValidIp(ip: String): Boolean {
            if (!IPV4.matches(ip.trim())) return false
            return ip.trim().split('.').all { it.toIntOrNull()?.let { v -> v in 0..255 } == true }
        }
    }
}
