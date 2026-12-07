package com.yuqi.portal.server

import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

private const val MAX_BODY_BYTES = 64 * 1024
private const val MAX_HEADER_LINES = 100
private const val MAX_LINE_LENGTH = 8192
/** 1.4：并发连接有上限，避免访客疯狂开连接时把线程数堆上去（每个线程默认 8MB 栈）。 */
private const val WORKER_THREADS = 8
private const val QUEUE_SIZE = 32

data class HttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val body: String,
    val remoteIp: String
)

data class HttpResponse(
    val status: Int,
    val contentType: String = "text/html; charset=utf-8",
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray = ByteArray(0)
)

/**
 * 零依赖轻量 HTTP 服务，每个连接处理完即关闭（Connection: close）。
 */
class HttpServer(
    private val port: Int,
    private val handler: (HttpRequest) -> HttpResponse
) {

    @Volatile
    private var running = false

    private var serverSocket: ServerSocket? = null

    /** 1.4：固定线程 + 有界队列。队列满了直接拒绝（关闭连接），不再无限堆线程。 */
    @Volatile
    private var executor: ThreadPoolExecutor? = null

    val isRunning: Boolean get() = running

    fun start(): Boolean {
        if (running) return true
        val socket = try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("0.0.0.0", port))
            }
        } catch (_: Exception) {
            // 端口被占：已创建的 socket 必须关掉，否则每次重试都漏一个文件描述符
            return false
        }
        val pool = ThreadPoolExecutor(
            WORKER_THREADS,
            WORKER_THREADS,
            30L,
            TimeUnit.SECONDS,
            ArrayBlockingQueue(QUEUE_SIZE),
            { runnable -> Thread(runnable, "yq-http").apply { isDaemon = true } }
        ).apply { allowCoreThreadTimeOut(true) }
        serverSocket = socket
        executor = pool
        running = true
        Thread({ acceptLoop(socket) }, "yq-http-accept").apply { isDaemon = true }.start()
        return true
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        executor?.shutdownNow()
        executor = null
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running) {
            val client = try {
                socket.accept()
            } catch (_: Exception) {
                if (!running) break else continue
            }
            val pool = executor
            if (pool == null || pool.isShutdown) {
                runCatching { client.close() }
                continue
            }
            // 拒绝执行（队列已满）时直接断开，让客户端退避，而不是继续攒线程
            try {
                pool.execute { handleClient(client) }
            } catch (_: Exception) {
                runCatching { client.close() }
            }
        }
    }

    private fun handleClient(client: Socket) {
        try {
            client.soTimeout = 5000
            val input = BufferedInputStream(client.getInputStream(), 4096)
            val output = client.getOutputStream()

            val requestLine = readLine(input) ?: return
            if (requestLine.length > MAX_LINE_LENGTH) return
            val parts = requestLine.split(' ', limit = 3)
            if (parts.size < 2) return
            val method = parts[0].uppercase(Locale.US)
            val target = parts[1]

            val headers = LinkedHashMap<String, String>()
            var headerLines = 0
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                if (++headerLines > MAX_HEADER_LINES || line.length > MAX_LINE_LENGTH) return
                val idx = line.indexOf(':')
                if (idx > 0) {
                    headers[line.substring(0, idx).trim().lowercase(Locale.US)] =
                        line.substring(idx + 1).trim()
                }
            }

            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            if (contentLength > MAX_BODY_BYTES) {
                writeResponse(
                    output, method,
                    HttpResponse(413, "text/plain; charset=utf-8", body = "Payload Too Large".toByteArray())
                )
                return
            }
            val bodyBytes = if (contentLength > 0 && method != "GET" && method != "HEAD") {
                readBytes(input, contentLength)
            } else ByteArray(0)

            val (rawPath, query) = splitTarget(target)
            val path = decode(rawPath)
            val request = HttpRequest(
                method = method,
                path = path,
                query = query,
                headers = headers,
                body = String(bodyBytes, Charsets.UTF_8),
                remoteIp = client.inetAddress?.hostAddress ?: ""
            )

            val response = if (method == "GET" || method == "HEAD" || method == "POST" || method == "OPTIONS") {
                try {
                    handler(request)
                } catch (e: Exception) {
                    HttpResponse(500, "text/plain; charset=utf-8", body = ("服务器错误：" + (e.message ?: "")).toByteArray())
                }
            } else {
                HttpResponse(405, "text/plain; charset=utf-8", body = "Method Not Allowed".toByteArray())
            }
            writeResponse(output, method, response)
        } catch (_: Exception) {
            // 单个连接异常不影响整体服务
        } finally {
            runCatching { client.close() }
        }
    }

    private fun splitTarget(target: String): Pair<String, Map<String, String>> {
        val normalized = if (target.startsWith("http://") || target.startsWith("https://")) {
            runCatching {
                val uri = URI(target)
                val path = uri.rawPath?.ifEmpty { "/" } ?: "/"
                val query = uri.rawQuery?.let { "?$it" } ?: ""
                path + query
            }.getOrDefault(target)
        } else target

        val idx = normalized.indexOf('?')
        if (idx < 0) return normalized to emptyMap()
        val path = normalized.substring(0, idx).ifEmpty { "/" }
        val queryString = normalized.substring(idx + 1)
        val query = LinkedHashMap<String, String>()
        for (pair in queryString.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val key = if (eq < 0) pair else pair.substring(0, eq)
            val value = if (eq < 0) "" else pair.substring(eq + 1)
            if (key.isNotEmpty()) query[decode(key)] = decode(value)
        }
        return path to query
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun readLine(input: InputStream): String? {
        val builder = StringBuilder()
        var previous = -1
        while (true) {
            val b = input.read()
            if (b < 0) return if (builder.isEmpty()) null else builder.toString()
            if (b == '\n'.code) {
                if (previous == '\r'.code && builder.isNotEmpty()) {
                    builder.setLength(builder.length - 1)
                }
                return builder.toString()
            }
            builder.append(b.toChar())
            previous = b
        }
    }

    private fun readBytes(input: InputStream, length: Int): ByteArray {
        val data = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val n = input.read(data, offset, length - offset)
            if (n < 0) break
            offset += n
        }
        return if (offset == length) data else data.copyOf(offset)
    }

    private fun writeResponse(output: OutputStream, method: String, response: HttpResponse) {
        val header = buildString {
            append("HTTP/1.1 ${response.status} ${reason(response.status)}\r\n")
            append("Content-Type: ${response.contentType}\r\n")
            for ((key, value) in response.headers) append("$key: $value\r\n")
            append("Content-Length: ${response.body.size}\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(Charsets.UTF_8))
        if (method != "HEAD" && response.body.isNotEmpty()) output.write(response.body)
        output.flush()
    }

    private fun reason(status: Int): String = when (status) {
        200 -> "OK"
        204 -> "No Content"
        302 -> "Found"
        400 -> "Bad Request"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        413 -> "Payload Too Large"
        500 -> "Internal Server Error"
        else -> "OK"
    }
}
