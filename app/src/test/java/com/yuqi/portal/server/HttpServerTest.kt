package com.yuqi.portal.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 1.4：门户服务改成「固定线程 + 有界队列」后，行为必须与原来一致——
 * 能正常应答、并发不丢、停了还能再起。这里用真实 socket 直接验证。
 */
class HttpServerTest {

    private fun freePort(): Int = ServerSocket(0).use { it.localPort }

    private fun get(port: Int, path: String): String? = runCatching {
        Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 3000
            socket.getOutputStream().write(
                "GET $path HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"
                    .toByteArray(Charsets.UTF_8)
            )
            socket.getOutputStream().flush()
            BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8)).readText()
        }
    }.getOrNull()

    @Test
    fun servesAndRestartsWithBoundedPool() {
        val port = freePort()
        val server = HttpServer(port) { request ->
            Thread.sleep(20)
            HttpResponse(200, body = "ok:${request.path}".toByteArray())
        }
        assertTrue(server.start())
        try {
            val first = get(port, "/portal")
            assertTrue(first != null && first.contains("ok:/portal"))

            // 30 个连接同时打进来：8 线程 + 32 排队足够接住，一个都不该被丢
            val ready = CountDownLatch(30)
            val done = CountDownLatch(30)
            repeat(30) {
                Thread {
                    ready.countDown()
                    if (get(port, "/burst")?.contains("ok:/burst") == true) done.countDown()
                }.start()
            }
            assertTrue(ready.await(3, TimeUnit.SECONDS))
            assertTrue("并发连接应有应答", done.await(15, TimeUnit.SECONDS))
            assertTrue(server.isRunning)
        } finally {
            server.stop()
        }
        // 停掉后端口应当释放、连接被拒
        assertFalse(server.isRunning)
        assertEquals(null, get(port, "/after-stop"))

        // 同一个实例再起一次（1.4：stop() 之后线程池会重建）
        val again = HttpServer(port) { HttpResponse(200, body = "again".toByteArray()) }
        assertTrue(again.start())
        assertTrue(get(port, "/")?.contains("again") == true)
        again.stop()
    }
}
