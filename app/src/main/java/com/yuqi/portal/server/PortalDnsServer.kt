package com.yuqi.portal.server

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketAddress

/**
 * 极简 DNS 应答器：未通过认证的访客设备所有 DNS 查询都会返回本热点网关地址。
 *
 * 为什么需要它：门户自动弹出的前提是客户端能解析 `connectivitycheck.gstatic.com`
 * 这类探测域名。热点上游没网 / 私有 DNS 时解析会失败，系统就不会判定「需要登录网络」，
 * 表现就是「连上了热点但一直不弹认证页」。把 DNS 指到网关后，探测请求一定能到达
 * 门户的 80 端口劫持规则，从而稳定弹出认证页。
 *
 * 已放行设备的 NAT 规则中提前 RETURN，因此不受影响。
 */
class PortalDnsServer(
    private val gatewayProvider: () -> String,
    private val port: Int = DEFAULT_PORT
) {

    @Volatile
    private var running = false

    private var socket: DatagramSocket? = null
    private var thread: Thread? = null

    val isRunning: Boolean get() = running

    fun start(): Boolean {
        if (running) return true
        return try {
            val udp = DatagramSocket(null as SocketAddress?)
            udp.reuseAddress = true
            udp.bind(InetSocketAddress("0.0.0.0", port))
            socket = udp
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
            false
        }
    }

    fun stop() {
        running = false
        runCatching { socket?.close() }
        socket = null
        thread?.interrupt()
        thread = null
    }

    private fun loop(udp: DatagramSocket) {
        val buffer = ByteArray(1024)
        while (running) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                udp.receive(packet)
            } catch (_: Exception) {
                if (!running) break else continue
            }
            try {
                val request = packet.data.copyOfRange(0, packet.length)
                val response = buildResponse(request) ?: continue
                udp.send(
                    DatagramPacket(
                        response,
                        response.size,
                        packet.address,
                        packet.port
                    )
                )
            } catch (_: Exception) {
                // 单包异常不影响服务
            }
        }
    }

    /** 解析 A 查询并返回网关地址；其他类型返回空应答，促使客户端回退 IPv4。 */
    private fun buildResponse(query: ByteArray): ByteArray? {
        if (query.size < DNS_HEADER_SIZE) return null
        val flags = readU16(query, 2)
        val opcode = (flags shr 11) and 0x0F
        // 只处理标准查询
        if ((flags and 0x8000) != 0 || opcode != 0) return null
        val questions = readU16(query, 4)
        if (questions != 1) return null

        val nameEnd = skipName(query, DNS_HEADER_SIZE) ?: return null
        if (nameEnd + 4 > query.size) return null
        val qType = readU16(query, nameEnd)
        val qClass = readU16(query, nameEnd + 2)
        if (qClass != CLASS_IN) return null
        val questionEnd = nameEnd + 4

        val wantsA = qType == TYPE_A || qType == TYPE_ANY
        val gateway = gatewayProvider()
        val ipBytes = if (wantsA) ipv4Bytes(gateway) else null

        val answerCount = if (ipBytes != null) 1 else 0
        val capacity = questionEnd + if (answerCount == 1) ANSWER_SIZE else 0
        val out = ByteArray(capacity)

        // Header：响应 + 递归可用
        out[0] = query[0]
        out[1] = query[1]
        writeU16(out, 2, 0x8180)
        writeU16(out, 4, 1)
        writeU16(out, 6, answerCount)
        writeU16(out, 8, 0)
        writeU16(out, 10, 0)

        // Question 原样回显
        System.arraycopy(query, DNS_HEADER_SIZE, out, DNS_HEADER_SIZE, questionEnd - DNS_HEADER_SIZE)

        if (ipBytes != null) {
            var offset = questionEnd
            // 压缩指针指向 offset 12 的域名
            out[offset++] = 0xC0.toByte()
            out[offset++] = 0x0C
            writeU16(out, offset, TYPE_A); offset += 2
            writeU16(out, offset, CLASS_IN); offset += 2
            writeU32(out, offset, TTL_SECONDS); offset += 4
            writeU16(out, offset, 4); offset += 2
            for (byte in ipBytes) out[offset++] = byte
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
        private const val DNS_HEADER_SIZE = 12
        private const val ANSWER_SIZE = 16
        // TTL 用 0：登录成功后客户端不能继续沿用「域名 → 网关」的缓存，
        // 否则会出现「认证成功但几十秒内上不了网」的假故障。
        private const val TTL_SECONDS = 0
        private const val TYPE_A = 1
        private const val TYPE_ANY = 255
        private const val CLASS_IN = 1
    }
}
