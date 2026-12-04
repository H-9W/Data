package com.yuqi.portal.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortalDnsServerTest {

    private fun query(host: String, type: Int, edns: Boolean = false): ByteArray {
        val out = ArrayList<Byte>()
        fun u16(value: Int) {
            out.add(((value shr 8) and 0xFF).toByte())
            out.add((value and 0xFF).toByte())
        }
        fun u32(value: Int) {
            u16((value shr 16) and 0xFFFF)
            u16(value and 0xFFFF)
        }
        u16(0x1234)
        u16(0x0100)
        u16(1)
        u16(0)
        u16(0)
        u16(if (edns) 1 else 0)
        host.split('.').forEach { label ->
            out.add(label.length.toByte())
            label.toByteArray(Charsets.US_ASCII).forEach { out.add(it) }
        }
        out.add(0)
        u16(type)
        u16(1)
        if (edns) {
            out.add(0)
            u16(41)
            u16(1232)
            u32(0)
            u16(0)
        }
        return out.toByteArray()
    }

    private fun u16At(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

    private val server = PortalDnsServer({ "192.168.43.1" })

    @Test
    fun `A 查询返回网关地址`() {
        val response = server.buildResponse(query("connectivitycheck.gstatic.com", 1))
        assertNotNull(response)
        response!!
        assertEquals("QR 位应为应答", 1, (response[2].toInt() and 0x80) shr 7)
        assertEquals(1, u16At(response, 6))
        val answerEnd = response.size
        assertEquals("192.168.43.1", response.copyOfRange(answerEnd - 4, answerEnd).joinToString(".") { (it.toInt() and 0xFF).toString() })
    }

    @Test
    fun `AAAA 查询返回空应答强制 IPv4`() {
        val response = server.buildResponse(query("www.baidu.com", 28))!!
        assertEquals(0, u16At(response, 6))
        assertEquals(0, response[3].toInt() and 0x0F)
    }

    @Test
    fun `带 EDNS0 的查询回显 OPT`() {
        val plain = server.buildResponse(query("portal.test", 1))!!
        val edns = server.buildResponse(query("portal.test", 1, edns = true))!!
        assertEquals(0, u16At(plain, 10))
        assertEquals(1, u16At(edns, 10))
        assertEquals("OPT 类型", 41, u16At(edns, edns.size - 11 + 1))
        assertEquals("UDP size 1232", 1232, u16At(edns, edns.size - 8))
    }

    @Test
    fun `非查询报文与异常包直接丢弃`() {
        assertEquals(null, server.buildResponse(ByteArray(4)))
        val answer = query("portal.test", 1).also { it[2] = (it[2].toInt() or 0x80).toByte() }
        assertEquals(null, server.buildResponse(answer))
        assertTrue(true)
    }
}
