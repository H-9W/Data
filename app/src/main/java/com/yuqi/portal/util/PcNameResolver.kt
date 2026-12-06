package com.yuqi.portal.util

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * NetBIOS 计算机名查询（1.3.2）。
 *
 * 浏览器不会把「DESKTOP-XXXX」这类计算机名放进 UA，但 Windows 默认会应答 NetBIOS 名称查询（UDP 137）。
 * 热点侧向客户端 IP 发一个 NBSTAT 通配查询，解析返回的 16 字节名称表，就能拿到真实计算机名。
 *
 * 只在局域网内发一个约 60 字节的 UDP 包，800 毫秒超时，失败返回 null，不阻塞主流程。
 */
object PcNameResolver {

    private const val TIMEOUT_MS = 800

    fun lookup(ip: String): String? {
        if (ip.isBlank()) return null
        val target = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null
        if (target.isLoopbackAddress || !target.isSiteLocalAddress) return null

        val socket = runCatching { DatagramSocket() }.getOrNull() ?: return null
        return try {
            socket.soTimeout = TIMEOUT_MS
            val query = nbstatQuery()
            socket.send(DatagramPacket(query, query.size, target, 137))
            val buffer = ByteArray(1024)
            val packet = DatagramPacket(buffer, buffer.size)
            socket.receive(packet)
            parseNames(buffer, packet.length)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { socket.close() }
        }
    }

    /**
     * 通配 NBSTAT 查询：事务号任意，问题名为 0x20 + 'CK' + 30 个 'A'，
     * 类型 0x0021（NBSTAT），类 0x0001（IN）。
     */
    private fun nbstatQuery(): ByteArray {
        val name = ByteArray(34)
        name[0] = 0x20
        name[1] = 'C'.code.toByte()
        name[2] = 'K'.code.toByte()
        for (i in 3 until 33) name[i] = 'A'.code.toByte()
        name[33] = 0x00

        return ByteArray(12 + name.size + 4).apply {
            this[0] = 0x82.toByte()
            this[1] = 0x28.toByte()
            this[2] = 0x00
            this[3] = 0x00
            this[5] = 0x01  // QDCOUNT = 1
            name.copyInto(this, destinationOffset = 12)
            val typeOffset = 12 + name.size
            this[typeOffset] = 0x00
            this[typeOffset + 1] = 0x21
            this[typeOffset + 3] = 0x01
        }
    }

    /** 解析答复中的名称表：取第一个 suffix 为 0x00、且不是组名的条目。 */
    private fun parseNames(data: ByteArray, length: Int): String? {
        if (length < 12) return null
        val qdCount = readU16(data, 4)
        val anCount = readU16(data, 6)
        if (anCount < 1) return null

        var offset = 12
        repeat(qdCount) {
            offset = skipName(data, offset, length) ?: return null
            offset += 4
        }

        repeat(anCount) {
            offset = skipName(data, offset, length) ?: return null
            if (offset + 10 > length) return null
            val type = readU16(data, offset)
            offset += 8 // type(2) + class(2) + ttl(4)
            val rdLength = readU16(data, offset)
            offset += 2
            val end = (offset + rdLength).coerceAtMost(length)
            if (type == 0x0021 && offset < end) {
                val count = data[offset].toInt() and 0xFF
                var entry = offset + 1
                repeat(count) {
                    if (entry + 18 > end) return@repeat
                    val flags = ((data[entry + 16].toInt() and 0xFF) shl 8) or (data[entry + 17].toInt() and 0xFF)
                    val suffix = data[entry + 15].toInt() and 0xFF
                    val group = flags and 0x8000 != 0
                    if (!group && suffix == 0x00) {
                        val name = String(data, entry, 15, Charsets.US_ASCII)
                            .trim()
                            .trimEnd('\u0000')
                        if (name.isNotBlank() && name.none { it.code < 0x20 }) return name
                    }
                    entry += 18
                }
            }
            offset = end
        }
        return null
    }

    /** 名称可能是压缩指针（0xC0）或带长度的标签序列；返回下一个字段的偏移。 */
    private fun skipName(data: ByteArray, start: Int, length: Int): Int? {
        var offset = start
        var steps = 0
        while (offset < length && steps < 64) {
            val len = data[offset].toInt() and 0xFF
            if (len == 0) return offset + 1
            if (len and 0xC0 == 0xC0) return offset + 2
            offset += len + 1
            steps++
        }
        return null
    }

    private fun readU16(data: ByteArray, offset: Int): Int {
        if (offset + 1 >= data.size) return 0
        return ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
    }
}
