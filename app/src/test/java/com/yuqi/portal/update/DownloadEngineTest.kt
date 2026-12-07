package com.yuqi.portal.update

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Locale

/**
 * 1.5.4：下载内核的 JVM 级验证。
 *
 * 本机起一个极简 HTTP 端点（`ServerSocket` 手写响应，不依赖 Android 里没有的 com.sun 实现），
 * 分别模拟「支持 Range 的 206」「不支持 Range 的 200」「404」，
 * 覆盖整包下载、断点续传、服务端忽略续传退回整包、HTTP 错误这四条路径。
 */
class DownloadEngineTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private var server: MiniServer? = null

    private val payload = ByteArray(96 * 1024) { (it * 31 % 251).toByte() }

    @Before
    fun setUp() {
        server = null
    }

    @After
    fun tearDown() {
        server?.close()
    }

    @Test
    fun downloadsWholeFileWhenNoPartialExists() {
        val url = serve(payload, supportRange = true)
        val target = File(tmp.root, "whole.part")

        val outcome = DownloadEngine.download(url, target, payload.size.toLong())

        assertEquals(payload.size.toLong(), outcome.size)
        assertEquals(0L, outcome.resumedFrom)
        assertEquals(sha256(payload), outcome.sha256)
        assertTrue(target.readBytes().contentEquals(payload))
    }

    @Test
    fun resumesFromExistingPartialAndKeepsWholeDigest() {
        val url = serve(payload, supportRange = true)
        val target = File(tmp.root, "resume.part")
        val firstHalf = 40_000
        target.writeBytes(payload.copyOfRange(0, firstHalf))

        val outcome = DownloadEngine.download(url, target, payload.size.toLong())

        assertEquals(firstHalf.toLong(), outcome.resumedFrom)
        assertEquals(payload.size.toLong(), outcome.size)
        // 续传后的摘要仍然必须是「整包」的摘要
        assertEquals(sha256(payload), outcome.sha256)
        assertTrue(target.readBytes().contentEquals(payload))
    }

    @Test
    fun fallsBackToFullDownloadWhenServerIgnoresRange() {
        val url = serve(payload, supportRange = false)
        val target = File(tmp.root, "fallback.part")
        target.writeBytes(payload.copyOfRange(0, 40_000))

        val outcome = DownloadEngine.download(url, target, payload.size.toLong())

        assertEquals(0L, outcome.resumedFrom)
        assertEquals(payload.size.toLong(), outcome.size)
        assertEquals(sha256(payload), outcome.sha256)
        assertTrue(target.readBytes().contentEquals(payload))
    }

    @Test
    fun dropsOversizedPartialInsteadOfAppending() {
        val url = serve(payload, supportRange = true)
        val target = File(tmp.root, "oversized.part")
        target.writeBytes(ByteArray(payload.size + 4096) { 7 })

        val outcome = DownloadEngine.download(url, target, payload.size.toLong())

        assertEquals(0L, outcome.resumedFrom)
        assertEquals(payload.size.toLong(), outcome.size)
        assertEquals(sha256(payload), outcome.sha256)
    }

    @Test
    fun throwsOnHttpErrorAndLeavesPartialUntouched() {
        val url = serve(payload, supportRange = true, status = 404)
        val target = File(tmp.root, "missing.part")
        target.writeBytes(payload.copyOfRange(0, 1024))
        var failure: IOException? = null
        try {
            DownloadEngine.download(url, target, payload.size.toLong())
        } catch (error: IOException) {
            failure = error
        }
        assertTrue("应当抛 IOException", failure != null)
        assertTrue(failure!!.message!!.contains("404"))
        // 失败不动临时文件，下次才有得续
        assertEquals(1024L, target.length())
    }

    @Test
    fun reportsMonotonicProgressUpToTotal() {
        val url = serve(payload, supportRange = true)
        val target = File(tmp.root, "progress.part")
        var lastBytes = -1L
        var lastTotal = -1L
        var regressed = false

        DownloadEngine.download(url, target, payload.size.toLong()) { bytes, total ->
            if (bytes < lastBytes) regressed = true
            lastBytes = bytes
            lastTotal = total
        }

        assertFalse("进度不应回退", regressed)
        assertEquals(payload.size.toLong(), lastBytes)
        assertEquals(payload.size.toLong(), lastTotal)
    }

    private fun serve(bytes: ByteArray, supportRange: Boolean, status: Int = 200): String {
        val mini = MiniServer(bytes, supportRange, status)
        server = mini
        return "http://127.0.0.1:${mini.port}/apk"
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { String.format(Locale.US, "%02x", it) }

    /** 够用就好的 HTTP/1.0 端点：读完请求头，按 Range 回 206 或整包 200。 */
    private class MiniServer(
        private val bytes: ByteArray,
        private val supportRange: Boolean,
        private val status: Int
    ) : Closeable {

        private val socket = ServerSocket(0, 4, java.net.InetAddress.getByName("127.0.0.1"))
        private val thread = Thread { loop() }.apply {
            isDaemon = true
            start()
        }

        val port: Int get() = socket.localPort

        override fun close() {
            runCatching { socket.close() }
        }

        private fun loop() {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: return
                runCatching { handle(client) }
                runCatching { client.close() }
            }
        }

        private fun handle(client: Socket) {
            val reader = client.getInputStream().bufferedReader(Charsets.ISO_8859_1)
            val requestLine = reader.readLine() ?: return
            if (!requestLine.startsWith("GET ")) return
            var rangeFrom: Long? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    val raw = line.substringAfter(':').trim().removePrefix("bytes=").substringBefore('-')
                    rangeFrom = raw.toLongOrNull()
                }
            }
            val output = client.getOutputStream()
            val head: String
            val body: ByteArray
            val from = if (supportRange) rangeFrom else null
            if (status != 200) {
                head = "HTTP/1.1 $status Error\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                body = ByteArray(0)
            } else if (from != null && from in 0 until bytes.size.toLong()) {
                body = bytes.copyOfRange(from.toInt(), bytes.size)
                head = buildString {
                    append("HTTP/1.1 206 Partial Content\r\n")
                    append("Content-Length: ${body.size}\r\n")
                    append("Content-Range: bytes $from-${bytes.size - 1}/${bytes.size}\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Connection: close\r\n\r\n")
                }
            } else {
                body = bytes
                head = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Length: ${body.size}\r\n")
                    if (supportRange) append("Accept-Ranges: bytes\r\n")
                    append("Connection: close\r\n\r\n")
                }
            }
            output.write(head.toByteArray(Charsets.ISO_8859_1))
            output.write(body)
            output.flush()
        }
    }
}
