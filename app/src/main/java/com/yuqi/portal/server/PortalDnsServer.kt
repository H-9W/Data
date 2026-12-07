package com.yuqi.portal.server

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketAddress
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * 内置 DNS 应答器（1.1 升级版）。
 *
 * 未通过认证的访客设备，所有 DNS 查询都会被防火墙重定向到这里：
 * - `A` 查询一律返回网关地址，保证 `connectivitycheck.gstatic.com` 这类
 *   门户探测域名一定能解析成功，从而稳定弹出「登录网络」页面；
 * - `AAAA` / `HTTPS` / `SVCB` 返回 NOERROR 空应答，强制客户端走 IPv4，
 *   避免部分机型优先走 IPv6 绕过门户；
 * - 支持 EDNS0：回显 OPT 记录（UDP 1232），不再因为带 OPT 的查询被丢弃；
 * - TTL 固定 0，认证成功后不会继续吃到「域名 → 网关」的旧缓存。
 *
 * 已放行设备的 DNS 规则里提前 RETURN，因此不受影响。
 */
class PortalDnsServer(
    private val gatewayProvider: () -> String,
    private val port: Int = DEFAULT_PORT,
    /** 收到查询时回调源 IP 与被查询域名：设备发现与「访问记录」都靠它。 */
    private val onQuery: ((String, String) -> Unit)? = null,
    /**
     * 已放行设备的判定：为 true 时不再返回「域名 → 网关」，而是真的去上游解析，
     * 这样放行后的设备既能正常上网，也能继续被记录访问了哪些域名。
     */
    private val isApproved: ((String) -> Boolean)? = null,
    /** 上游 DNS 列表（系统当前网络的 DNS + 公共 DNS 兜底）。 */
    private val upstreams: (() -> List<String>)? = null
) {

    @Volatile
    private var running = false

    private var socket: DatagramSocket? = null
    private var thread: Thread? = null

    /**
     * 1.4：上游转发不再占用接收循环。
     * 原来一次上游超时（1.1s）× 多个上游会把整个 DNS 循环堵住，所有设备一起变慢；
     * 现在转发放到小线程池，接收循环只做分包和门户应答。
     */
    @Volatile
    private var forwarder: ThreadPoolExecutor? = null

    /** 每个转发线程复用一条 UDP socket，避免每次查询都新建（省 fd 与系统调用）。 */
    private val forwardSocket = object : ThreadLocal<DatagramSocket>() {
        override fun initialValue(): DatagramSocket =
            DatagramSocket().apply { soTimeout = UPSTREAM_TIMEOUT_MS }
    }

    private val queryCount = AtomicLong(0)
    private val answerCount = AtomicLong(0)
    /** 被查询过的不同域名数量（1.3）：设置页与自检卡用来判断「访问记录」是否在工作。 */
    private val hostSet = java.util.Collections.newSetFromMap(java.util.HashMap<String, Boolean>())

    @Volatile
    private var lastHost: String = ""

    @Volatile
    private var lastQueryAt: Long = 0L

    val isRunning: Boolean get() = running
    val queries: Long get() = queryCount.get()
    val answers: Long get() = answerCount.get()
    val uniqueHosts: Int get() = synchronized(hostSet) { hostSet.size }
    val lastQueryTime: Long get() = lastQueryAt

    fun lastQueryHost(): String = lastHost

    /** 1.3.4：清零统计口径（查询数 / 不同域名数），不中断正在运行的 DNS 服务。 */
    fun resetStats() {
        queryCount.set(0)
        answerCount.set(0)
        synchronized(hostSet) { hostSet.clear() }
        lastHost = ""
        lastQueryAt = 0L
    }

    fun start(): Boolean {
        if (running) return true
        return try {
            val udp = DatagramSocket(null as SocketAddress?)
            udp.reuseAddress = true
            udp.bind(InetSocketAddress("0.0.0.0", port))
            socket = udp
            forwarder = ThreadPoolExecutor(
                FORWARD_THREADS,
                FORWARD_THREADS,
                30L,
                TimeUnit.SECONDS,
                ArrayBlockingQueue(FORWARD_QUEUE),
                { runnable -> Thread(runnable, "yq-dns-fwd").apply { isDaemon = true } }
            ).apply { allowCoreThreadTimeOut(true) }
            running = true
            thread = Thread({ loop(udp) }, "yq-dns").apply {
                isDaemon = true
                start()
            }
            true
        } catch (_: Exception) {
            running = false
            runCatching { socket?.close() }
            socket = null
            forwarder?.shutdownNow()
            forwarder = null
            false
        }
    }

    fun stop() {
        running = false
        runCatching { socket?.close() }
        socket = null
        thread?.interrupt()
        thread = null
        forwarder?.shutdownNow()
        forwarder = null
    }

    private fun loop(udp: DatagramSocket) {
        val buffer = ByteArray(1500)
        while (running) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                udp.receive(packet)
            } catch (_: Exception) {
                if (!running) break else continue
            }
            try {
                val request = packet.data.copyOfRange(0, packet.length)
                val ip = packet.address?.hostAddress.orEmpty()
                val host = hostOf(request)
                queryCount.incrementAndGet()
                lastQueryAt = System.currentTimeMillis()
                if (host.isNotBlank()) {
                    lastHost = host
                    synchronized(hostSet) { hostSet.add(host) }
                }
                // 已放行设备：转发到上游真实解析（同时记录域名）；未放行仍返回门户地址
                val needsForward = host.isNotBlank() && isApproved?.invoke(ip) == true
                val pool = forwarder
                if (needsForward && pool != null && !pool.isShutdown &&
                    runCatching {
                        pool.execute { forwardAsync(request, packet, udp, ip, host) }
                    }.isSuccess
                ) {
                    continue
                }
                // 线程池满 / 未放行：同步走门户应答，至少保证设备能解析到网关
                val response = buildResponse(request) ?: continue
                udp.send(DatagramPacket(response, response.size, packet.address, packet.port))
                answerCount.incrementAndGet()
                runCatching { onQuery?.invoke(ip, host) }
            } catch (_: Exception) {
                // 单包异常不影响服务
            }
        }
    }

    /** 在转发线程里完成一次上游往返；失败则回落门户应答，不让设备断网。 */
    private fun forwardAsync(
        request: ByteArray,
        client: DatagramPacket,
        udp: DatagramSocket,
        ip: String,
        host: String
    ) {
        val forwarded = runCatching { forwardToUpstream(request, client, udp) }.getOrDefault(false)
        if (!forwarded) {
            runCatching {
                buildResponse(request)?.let { response ->
                    udp.send(DatagramPacket(response, response.size, client.address, client.port))
                }
            }
        }
        answerCount.incrementAndGet()
        runCatching { onQuery?.invoke(ip, host) }
    }

    /**
     * 已放行设备：把原始查询转发给上游 DNS（先系统当前网络的 DNS，再公共 DNS 兜底），
     * 应答原样送回客户端。全部上游都失败时返回 false，交给门户应答兜底，
     * 避免设备因为一次上游抖动就彻底解析不到。
     */
    private fun forwardToUpstream(
        request: ByteArray,
        client: DatagramPacket,
        udp: DatagramSocket
    ): Boolean {
        val servers = upstreams?.invoke().orEmpty().filter { it.isNotBlank() }
        if (servers.isEmpty()) return false
        val socket = runCatching { forwardSocket.get() }.getOrNull() ?: return false
        for (server in servers) {
            if (!running) return false
            val ok = runCatching {
                socket.send(DatagramPacket(request, request.size, InetSocketAddress(server, 53)))
                val buffer = ByteArray(2048)
                val reply = DatagramPacket(buffer, buffer.size)
                socket.receive(reply)
                if (reply.length <= 0) {
                    false
                } else {
                    val out = reply.data.copyOfRange(0, reply.length)
                    udp.send(DatagramPacket(out, out.size, client.address, client.port))
                    true
                }
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    /** 只取问题段的域名（用于访问记录），不依赖应答构造。 */
    private fun hostOf(query: ByteArray): String {
        if (query.size < HEADER_SIZE) return ""
        if ((readU16(query, 2) and 0x8000) != 0) return ""
        if (readU16(query, 4) != 1) return ""
        val end = skipName(query, HEADER_SIZE) ?: return ""
        if (end > query.size) return ""
        return readName(query, HEADER_SIZE)
    }

    internal fun buildResponse(query: ByteArray): ByteArray? {
        if (query.size < HEADER_SIZE) return null
        val flags = readU16(query, 2)
        val opcode = (flags shr 11) and 0x0F
        if ((flags and 0x8000) != 0 || opcode != 0) return null
        val questions = readU16(query, 4)
        if (questions != 1) return null

        val nameEnd = skipName(query, HEADER_SIZE) ?: return null
        if (nameEnd + 4 > query.size) return null
        val qType = readU16(query, nameEnd)
        val qClass = readU16(query, nameEnd + 2)
        val questionEnd = nameEnd + 4

        lastHost = readName(query, HEADER_SIZE).lowercase(Locale.US)

        val wantsA = qType == TYPE_A || qType == TYPE_ANY
        val ipBytes = if (wantsA) ipv4Bytes(gatewayProvider()) else null

        // 带 EDNS0 的查询要回一条 OPT，否则部分客户端会判定应答无效
        val hasEdns = hasOptRecord(query, questionEnd)

        val answerCount = if (ipBytes != null) 1 else 0
        val optBytes = if (hasEdns) EDNS_OPT.size else 0
        val capacity = questionEnd + (if (answerCount == 1) ANSWER_SIZE else 0) + optBytes
        val out = ByteArray(capacity)

        out[0] = query[0]
        out[1] = query[1]
        // QR=1, RD 跟随请求, RA=1, RCODE=0
        val rd = flags and 0x0100
        writeU16(out, 2, 0x8000 or rd or 0x0080)
        writeU16(out, 4, 1)
        writeU16(out, 6, answerCount)
        writeU16(out, 8, 0)
        writeU16(out, 10, if (hasEdns) 1 else 0)

        System.arraycopy(query, HEADER_SIZE, out, HEADER_SIZE, questionEnd - HEADER_SIZE)

        var offset = questionEnd
        if (ipBytes != null) {
            out[offset++] = 0xC0.toByte()
            out[offset++] = 0x0C
            writeU16(out, offset, TYPE_A); offset += 2
            writeU16(out, offset, qClass.takeIf { it != 0 } ?: CLASS_IN); offset += 2
            writeU32(out, offset, TTL_SECONDS); offset += 4
            writeU16(out, offset, 4); offset += 2
            for (byte in ipBytes) out[offset++] = byte
        }
        if (hasEdns) {
            System.arraycopy(EDNS_OPT, 0, out, offset, EDNS_OPT.size)
        }
        return out
    }

    /** 跳过域名（含压缩指针），返回问题类型字段的偏移。 */
    private fun skipName(data: ByteArray, start: Int): Int? {
        var offset = start
        var hops = 0
        while (offset < data.size) {
            val length = data[offset].toInt() and 0xFF
            if (length == 0) return offset + 1
            if (length and 0xC0 == 0xC0) {
                if (offset + 1 >= data.size) return null
                return offset + 2
            }
            if (length > 63) return null
            offset += length + 1
            hops++
            if (hops > 64) return null
        }
        return null
    }

    /** 还原域名文本，仅用于日志。 */
    private fun readName(data: ByteArray, start: Int): String {
        val builder = StringBuilder()
        var offset = start
        var guard = 0
        while (offset < data.size && guard++ < 32) {
            val length = data[offset].toInt() and 0xFF
            if (length == 0) break
            if (length and 0xC0 == 0xC0) break
            if (length > 63) break
            if (offset + 1 + length > data.size) break
            if (builder.isNotEmpty()) builder.append('.')
            builder.append(String(data, offset + 1, length, Charsets.US_ASCII))
            offset += length + 1
        }
        return builder.toString()
    }

    private fun hasOptRecord(data: ByteArray, from: Int): Boolean {
        var offset = from
        while (offset + 11 <= data.size) {
            val nameEnd = skipName(data, offset) ?: return false
            if (nameEnd + 10 > data.size) return false
            val type = readU16(data, nameEnd)
            val length = readU16(data, nameEnd + 8)
            if (type == TYPE_OPT) return true
            offset = nameEnd + 10 + length
        }
        return false
    }

    private fun ipv4Bytes(value: String): ByteArray? {
        val parts = value.trim().split('.')
        if (parts.size != 4) return null
        val bytes = ByteArray(4)
        for (i in 0..3) {
            val part = parts[i].toIntOrNull() ?: return null
            if (part !in 0..255) return null
            bytes[i] = part.toByte()
        }
        if (bytes.all { it.toInt() == 0 }) return null
        return bytes
    }

    private fun readU16(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

    private fun writeU16(data: ByteArray, offset: Int, value: Int) {
        data[offset] = ((value shr 8) and 0xFF).toByte()
        data[offset + 1] = (value and 0xFF).toByte()
    }

    private fun writeU32(data: ByteArray, offset: Int, value: Int) {
        data[offset] = ((value shr 24) and 0xFF).toByte()
        data[offset + 1] = ((value shr 16) and 0xFF).toByte()
        data[offset + 2] = ((value shr 8) and 0xFF).toByte()
        data[offset + 3] = (value and 0xFF).toByte()
    }

    companion object {
        const val DEFAULT_PORT = 15353
        private const val HEADER_SIZE = 12
        private const val ANSWER_SIZE = 16
        /** 1.4：上游转发线程数 / 排队上限 / 单次上游超时。 */
        private const val FORWARD_THREADS = 4
        private const val FORWARD_QUEUE = 32
        private const val UPSTREAM_TIMEOUT_MS = 1100
        // TTL 用 0：登录成功后客户端不能继续沿用「域名 → 网关」的缓存
        private const val TTL_SECONDS = 0
        private const val TYPE_A = 1
        private const val TYPE_OPT = 41
        private const val TYPE_ANY = 255
        private const val CLASS_IN = 1

        /** 空 OPT：root name + type 41 + udp size 1232 + ttl 0 + rdlen 0。 */
        private val EDNS_OPT = byteArrayOf(
            0x00, 0x00, 0x29,
            0x04, 0xD0.toByte(),
            0x00, 0x00, 0x00, 0x00,
            0x00, 0x00
        )
    }
}
