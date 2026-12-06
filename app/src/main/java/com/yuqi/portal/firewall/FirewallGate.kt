package com.yuqi.portal.firewall

import com.yuqi.portal.core.Shell
import com.yuqi.portal.monitor.IptablesParser

/**
 * 所有规则命令均带 -w，失败返回 false 而不抛异常。
 *
 * 80 端口劫持优先使用 REDIRECT（把目的地址改写为本机接收地址，不依赖网关 IP，
 * 兼容性优于 DNAT），失败时回退 DNAT；可选把 53/UDP 重定向到内置 DNS，
 * 保证客户端在上游无网络时也能解析探测域名，从而正常弹出认证页。
 */
class FirewallGate(private val binary: String = "iptables") {

    @Volatile
    private var installed = false

    private var iface: String? = null
    private var gatewayIp: String? = null
    private var portalPort: Int = 8080
    private var dnsPort: Int = 0

    @Volatile
    private var redirectMode: String = "none"

    @Volatile
    private var dnsRedirected = false

    private val counterIps = HashSet<String>()

    /** 直接插在 PREROUTING / FORWARD 首位的放行 IP，确保不受自定义链顺序影响。 */
    private val directIps = HashSet<String>()

    @Synchronized
    fun install(iface: String, gatewayIp: String, portalPort: Int, dnsPort: Int = 0): Boolean {
        // 纵深防御：所有参数都会拼进 root shell 命令，必须先校验再执行
        if (!isValidIface(iface) || !isValidIp(gatewayIp) || portalPort !in 1..65535) return false
        if (dnsPort != 0 && dnsPort !in 1..65535) return false

        // 首次启动只清理遗留的直连放行规则；重复启动才走完整卸载，减少 su 调用
        if (this.iface != null || installed) {
            uninstall()
        } else {
            purgeDirectRules()
            synchronized(directIps) { directIps.clear() }
        }
        this.iface = iface
        this.gatewayIp = gatewayIp
        this.portalPort = portalPort
        this.dnsPort = dnsPort

        // 所有规则合并成一次 su 调用：20 多条 iptables 命令串行执行，
        // 避免每条规则都拉起一个 su 进程导致「启动门户」要等好几秒。
        val sb = StringBuilder()
        fun sh(command: String) {
            sb.append("iptables -w ").append(command).append("; ")
        }

        sh("-t nat -N $CHAIN_NAT 2>/dev/null")
        sh("-t nat -F $CHAIN_NAT")
        sh(
            "-t nat -A $CHAIN_NAT -i $iface -p tcp --dport 80 -j REDIRECT --to-ports $portalPort 2>/dev/null" +
                " || iptables -w -t nat -A $CHAIN_NAT -i $iface -p tcp --dport 80 -j DNAT --to-destination $gatewayIp:$portalPort"
        )
        if (dnsPort > 0) {
            sh(
                "-t nat -A $CHAIN_NAT -i $iface -p udp --dport 53 -j REDIRECT --to-ports $dnsPort 2>/dev/null" +
                    " || iptables -w -t nat -A $CHAIN_NAT -i $iface -p udp --dport 53 -j DNAT --to-destination $gatewayIp:$dnsPort"
            )
        }
        sh(
            "-t nat -C PREROUTING -i $iface -j $CHAIN_NAT" +
                " || iptables -w -t nat -I PREROUTING 1 -i $iface -j $CHAIN_NAT"
        )

        sh("-N $CHAIN_UP 2>/dev/null")
        sh("-F $CHAIN_UP")
        sh("-N $CHAIN_DOWN 2>/dev/null")
        sh("-F $CHAIN_DOWN")
        sh("-A $CHAIN_UP -j RETURN")
        sh("-A $CHAIN_DOWN -j RETURN")
        sh("-C FORWARD -i $iface -j $CHAIN_UP || iptables -w -I FORWARD 1 -i $iface -j $CHAIN_UP")
        sh("-C FORWARD -o $iface -j $CHAIN_DOWN || iptables -w -I FORWARD 1 -o $iface -j $CHAIN_DOWN")

        sh("-N $CHAIN_GATE 2>/dev/null")
        sh("-F $CHAIN_GATE")
        sh("-A $CHAIN_GATE -p tcp --dport 443 -j REJECT --reject-with tcp-reset")
        sh("-A $CHAIN_GATE -p udp --dport 443 -j REJECT --reject-with icmp-port-unreachable")
        sh("-A $CHAIN_GATE -p tcp --dport 853 -j REJECT --reject-with tcp-reset")
        sh("-A $CHAIN_GATE -p udp --dport 853 -j REJECT --reject-with icmp-port-unreachable")
        sh("-A $CHAIN_GATE -p tcp --dport 53 -j REJECT --reject-with tcp-reset")
        sh("-A $CHAIN_GATE -j DROP")
        sh(
            "-C FORWARD -i $iface -j $CHAIN_GATE" +
                " || iptables -w -I FORWARD 3 -i $iface -j $CHAIN_GATE" +
                " || iptables -w -I FORWARD 1 -i $iface -j $CHAIN_GATE"
        )

        sb.append("echo '##YQ_NAT##'; iptables -w -t nat -S $CHAIN_NAT; ")
        sb.append("echo '##YQ_PRE##'; iptables -w -t nat -S PREROUTING; ")
        sb.append("echo '##YQ_FWD##'; iptables -w -S FORWARD; ")
        sb.append("echo '##YQ_END##'")

        val res = Shell.run(sb.toString(), 15000)
        val nat = between(res.stdout, "##YQ_NAT##", "##YQ_PRE##")
        val prerouting = between(res.stdout, "##YQ_PRE##", "##YQ_FWD##")
        val forward = between(res.stdout, "##YQ_FWD##", "##YQ_END##")

        val portalLine = nat.lineSequence().firstOrNull { it.contains("--dport 80") }
        redirectMode = when {
            portalLine?.contains("--to-ports") == true -> "REDIRECT"
            portalLine?.contains("--to-destination") == true -> "DNAT"
            else -> "none"
        }
        dnsRedirected = nat.contains("--dport 53")

        counterIps.clear()
        synchronized(directIps) { directIps.clear() }
        installed = res.ok &&
            redirectMode != "none" &&
            prerouting.contains(CHAIN_NAT) &&
            forward.contains(CHAIN_GATE) &&
            forward.contains(CHAIN_UP) &&
            forward.contains(CHAIN_DOWN)
        return installed
    }

    private fun between(raw: String, start: String, end: String): String {
        val from = raw.indexOf(start)
        if (from < 0) return ""
        val after = from + start.length
        val to = raw.indexOf(end, after)
        return if (to < 0) raw.substring(after) else raw.substring(after, to)
    }

    @Synchronized
    fun uninstall() {
        val bypassed = synchronized(directIps) { directIps.toList() }
        for (ip in bypassed) removeDirectRules(ip)
        synchronized(directIps) { directIps.clear() }
        purgeDirectRules()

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
        redirectMode = "none"
        dnsRedirected = false
        iface = null
    }

    @Synchronized
    fun allow(ip: String): Boolean {
        if (!isValidIp(ip)) return false
        // DNS 引导开启时，放行设备只跳过 80 端口劫持，53 端口继续走内置 DNS：
        // 应答器会把已放行设备的查询转发到上游（真实解析）并顺手记录域名，
        // 这样「放行之后访问了什么」也看得见，同时不影响上网。
        val keepDns = dnsPort > 0
        // 直接放行（首选）：插在 PREROUTING 与 FORWARD 第一位，
        // 即使自定义链被 ROM 的其他规则打乱也能保证已认证设备正常上网。
        val directNat = if (keepDns) {
            ensureRule("-t", "nat", "PREROUTING", "-s", ip, "-p", "tcp", "--dport", "80", "-j", "ACCEPT")
        } else {
            ensureRule("-t", "nat", "PREROUTING", "-s", ip, "-j", "ACCEPT")
        }
        // 放在计数链之后（第 3 位），避免绕过 YQ_UP / YQ_DOWN 导致流量统计归零
        val directForward = ensureRule("FORWARD", "-s", ip, "-j", "ACCEPT", position = 3)
        synchronized(directIps) { directIps.add(ip) }

        // 兜底：自定义 NAT 链提前 RETURN，跳过 80 劫持（DNS 是否跳过取决于上面的 keepDns）
        val natReturn = if (keepDns) {
            ensureRule("-t", "nat", CHAIN_NAT, "-s", ip, "-p", "tcp", "--dport", "80", "-j", "RETURN")
        } else {
            ensureRule("-t", "nat", CHAIN_NAT, "-s", ip, "-j", "RETURN")
        }
        val gateAccept = ensureRule(CHAIN_GATE, "-s", ip, "-j", "ACCEPT")
        val ok = (directNat || natReturn) && (directForward || gateAccept)

        ensureCounterRules(listOf(ip))
        return ok
    }

    @Synchronized
    fun revoke(ip: String) {
        if (!isValidIp(ip)) return
        removeDirectRules(ip)
        synchronized(directIps) { directIps.remove(ip) }
        while (run("-t", "nat", "-D", CHAIN_NAT, "-s", ip, "-j", "RETURN").ok) Unit
        while (run("-t", "nat", "-D", CHAIN_NAT, "-s", ip, "-p", "tcp", "--dport", "80", "-j", "RETURN").ok) Unit
        while (run("-D", CHAIN_GATE, "-s", ip, "-j", "ACCEPT").ok) Unit
    }

    private fun removeDirectRules(ip: String) {
        // 两种形态都要清：DNS 记录开启时是「只放行 80」，关闭时是整段 ACCEPT
        while (run("-t", "nat", "-D", "PREROUTING", "-s", ip, "-j", "ACCEPT").ok) Unit
        while (run("-t", "nat", "-D", "PREROUTING", "-s", ip, "-p", "tcp", "--dport", "80", "-j", "ACCEPT").ok) Unit
        while (run("-D", "FORWARD", "-s", ip, "-j", "ACCEPT").ok) Unit
    }

    /**
     * 清理上次运行遗留的直连放行规则（进程重启后 directIps 已丢失）。
     * 只删「-A <链> -s <单个IP> -j ACCEPT」这种最简形式，不会碰系统按接口放行的规则。
     */
    private fun purgeDirectRules() {
        purgeDirectRulesIn(listOf("-t", "nat"), "PREROUTING")
        purgeDirectRulesIn(emptyList(), "FORWARD")
    }

    private fun purgeDirectRulesIn(table: List<String>, chain: String) {
        val res = run(*(table + listOf("-S", chain)).toTypedArray())
        if (!res.ok) return
        for (line in res.stdout.lineSequence()) {
            val rule = line.trim()
            val match = DIRECT_RULE.matchEntire(rule) ?: continue
            if (match.groupValues[1] != chain) continue
            val deleteArgs = rule.replaceFirst("-A ", "-D ").split(Regex("\\s+"))
            run(*(table + deleteArgs).toTypedArray())
        }
    }

    /** 若规则不存在则插到链首（或指定位置），存在则视为成功。 */
    private fun ensureRule(vararg args: String, position: Int = 1): Boolean {
        val (table, chain, rest) = when {
            args.size > 3 && args[0] == "-t" ->
                Triple(listOf("-t", args[1]), args[2], args.drop(3))
            else -> Triple(emptyList(), args[0], args.drop(1))
        }
        if (run(*(table + listOf("-C", chain) + rest).toTypedArray()).ok) return true
        return run(*(table + listOf("-I", chain, "$position") + rest).toTypedArray()).ok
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

    @Synchronized
    fun readUpBytes(): Map<String, Long> =
        IptablesParser.parseChainBytes(run("-nvxL", CHAIN_UP).stdout)

    @Synchronized
    fun readDownBytes(): Map<String, Long> =
        parseChainBytesByDestination(run("-nvxL", CHAIN_DOWN).stdout)

    /**
     * 一次 shell 调用读取上下行计数，避免每 2 秒执行两次 su。
     *
     * 这里**不加类级锁**：读计数是只读操作，而 [allow] / [install] 都要拿这把锁。
     * 之前读计数持锁执行两条 iptables，访客点「连接上网」时就必须排队等它跑完，
     * 表现为「密码对了也要等一两秒才通」。iptables 自身有 xtables 锁（`-w`）保证原子性。
     */
    fun readCounters(): Pair<Map<String, Long>, Map<String, Long>> {
        val command = buildString {
            append(binary).append(" -w -nvxL ").append(CHAIN_UP)
            append("; echo '").append(SPLIT_MARK).append("'; ")
            append(binary).append(" -w -nvxL ").append(CHAIN_DOWN)
        }
        val raw = Shell.run(command).stdout
        if (raw.isBlank()) return emptyMap<String, Long>() to emptyMap()
        val up = IptablesParser.parseChainBytes(raw.substringBefore(SPLIT_MARK))
        val down = parseChainBytesByDestination(raw.substringAfter(SPLIT_MARK, ""))
        return up to down
    }

    @Synchronized
    fun isInstalled(): Boolean {
        if (installed) return true
        val nat = run("-t", "nat", "-S", "PREROUTING")
        val forward = run("-S", "FORWARD")
        return nat.stdout.contains(CHAIN_NAT) && forward.stdout.contains(CHAIN_GATE)
    }

    /** 当前 80 端口劫持方式：REDIRECT / DNAT / none。 */
    fun redirectMode(): String = redirectMode

    fun isDnsRedirected(): Boolean = dnsRedirected

    /** 重建规则后调用，用于清除缓存的安装状态。 */
    @Synchronized
    fun invalidate() {
        installed = false
    }

    private fun installPortalRedirect(iface: String, gatewayIp: String, portalPort: Int): Boolean {
        if (run(
                "-t", "nat", "-A", CHAIN_NAT,
                "-i", iface, "-p", "tcp", "--dport", "80",
                "-j", "REDIRECT", "--to-ports", "$portalPort"
            ).ok
        ) {
            redirectMode = "REDIRECT"
            return true
        }
        if (run(
                "-t", "nat", "-A", CHAIN_NAT,
                "-i", iface, "-p", "tcp", "--dport", "80",
                "-j", "DNAT", "--to-destination", "$gatewayIp:$portalPort"
            ).ok
        ) {
            redirectMode = "DNAT"
            return true
        }
        redirectMode = "none"
        return false
    }

    private fun ensureJump(
        table: List<String>,
        chain: String,
        target: String,
        iface: String,
        inDirection: Boolean = true
    ): Boolean {
        val direction = if (inDirection) "-i" else "-o"
        if (run(*(table + listOf("-C", chain, direction, iface, "-j", target)).toTypedArray()).ok) return true
        val position = if (target == CHAIN_GATE) "3" else if (target == CHAIN_DOWN) "2" else "1"
        return run(*(table + listOf("-I", chain, position, direction, iface, "-j", target)).toTypedArray()).ok
    }

    private fun run(vararg args: String): com.yuqi.portal.core.ShellResult {
        val command = buildString {
            append(binary)
            append(" -w")
            for (arg in args) append(' ').append(arg)
        }
        return Shell.run(command)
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
        private const val SPLIT_MARK = "##YQ_COUNTERS##"
        private val IPV4 = Regex("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b")
        private val DIRECT_RULE = Regex(
            "^-A (PREROUTING|FORWARD) -s \\d{1,3}(?:\\.\\d{1,3}){3}(?:/32)? -j ACCEPT$"
        )
        private val IFACE_NAME = Regex("^[A-Za-z][A-Za-z0-9_.-]{0,31}$")

        private fun isValidIface(value: String): Boolean = IFACE_NAME.matches(value.trim())

        private fun isValidIp(ip: String): Boolean {
            if (!IPV4.matches(ip.trim())) return false
            return ip.trim().split('.').all { it.toIntOrNull()?.let { v -> v in 0..255 } == true }
        }
    }
}
