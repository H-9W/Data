package com.yuqi.portal.server

import android.content.Context
import org.json.JSONObject

interface PortalHandler {
    fun portalHtml(): String
    fun configJson(remoteIp: String): String
    fun login(remoteIp: String, name: String, password: String): String
    fun requestAccess(remoteIp: String, name: String): String
    fun statusJson(remoteIp: String): String
    fun isApproved(remoteIp: String): Boolean
    fun onRequest(remoteIp: String, path: String)
    /** 访客浏览器 UA，用于识别真实设备型号（如 Android 14; 23127PN0CC）。 */
    fun onUserAgent(remoteIp: String, userAgent: String) {}
    /** 当前热点网关，用于构造绝对跳转地址。 */
    fun gatewayIp(): String = ""
    /** 门户端口，用于构造绝对跳转地址。 */
    fun portalPort(): Int = 8080
}

class PortalServer(
    private val context: Context,
    private val handler: PortalHandler
) {

    private var server: HttpServer? = null

    @Volatile
    private var running = false

    private var gateway: String = ""

    private val html: String by lazy { loadPortalHtml() }

    val isRunning: Boolean get() = running

    fun start(port: Int): Boolean {
        if (running) return true
        gateway = resolveGateway()
        val http = HttpServer(port) { request -> route(request, port) }
        server = http
        running = http.start()
        if (!running) {
            server = null
        }
        return running
    }

    fun stop() {
        running = false
        server?.stop()
        server = null
    }

    private fun route(request: HttpRequest, port: Int): HttpResponse {
        runCatching { handler.onRequest(request.remoteIp, request.path) }
        request.headers["user-agent"]?.let { ua ->
            runCatching { handler.onUserAgent(request.remoteIp, ua) }
        }
        val path = request.path.lowercase()
        val approved = runCatching { handler.isApproved(request.remoteIp) }.getOrDefault(false)

        if (request.method == "OPTIONS") {
            return HttpResponse(
                204,
                headers = mapOf(
                    "Allow" to "GET, HEAD, POST, OPTIONS",
                    "Access-Control-Allow-Methods" to "GET, HEAD, POST, OPTIONS",
                    "Access-Control-Allow-Headers" to "Content-Type"
                )
            )
        }

        return when {
            path == "/wpad.dat" -> plain("", 404)

            isCaptiveProbeRedirect(path) -> {
                if (approved) probeSuccess(path) else redirectToPortal(request, port)
            }

            isCaptiveProbeHtml(path) -> {
                if (approved) {
                    HttpResponse(
                        status = 200,
                        contentType = "text/html; charset=utf-8",
                        headers = htmlHeaders(),
                        body = SUCCESS_HTML.toByteArray(Charsets.UTF_8)
                    )
                } else {
                    portalHtmlResponse()
                }
            }

            path == "/" || path == "/portal" || path == "/portal/" || path == "/index.html" ->
                portalHtmlResponse()

            path == "/api/config" && request.method == "GET" ->
                json(handler.configJson(request.remoteIp))

            path == "/api/status" && request.method == "GET" ->
                json(handler.statusJson(request.remoteIp))

            path == "/api/login" && request.method == "POST" -> {
                val body = parseBody(request.body)
                if (body == null || !body.has("name") || !body.has("password")) {
                    json("""{"status":"ERROR","message":"参数不完整"}""")
                } else {
                    val name = body.optString("name", "").trim().take(NAME_LIMIT)
                    json(handler.login(request.remoteIp, name, body.optString("password", "")))
                }
            }

            path == "/api/request" && request.method == "POST" -> {
                val body = parseBody(request.body)
                if (body == null || !body.has("name")) {
                    json("""{"status":"ERROR","message":"参数不完整"}""")
                } else {
                    val name = body.optString("name", "").trim().take(NAME_LIMIT)
                    json(handler.requestAccess(request.remoteIp, name))
                }
            }

            path == "/favicon.ico" -> HttpResponse(204)

            path.startsWith("/api/") -> json("""{"status":"ERROR","message":"接口不存在"}""", 404)

            approved -> HttpResponse(404, "text/plain; charset=utf-8", body = "Not Found".toByteArray())

            else -> redirectToPortal(request, port)
        }
    }

    private fun isCaptiveProbeRedirect(path: String): Boolean = when (path) {
        "/generate_204", "/gen_204", "/connecttest.txt", "/ncsi.txt", "/success.txt",
        "/canonical.html", "/captiveportal" -> true

        else -> false
    }

    private fun isCaptiveProbeHtml(path: String): Boolean = when (path) {
        "/hotspot-detect.html", "/library/test/success.html" -> true
        else -> false
    }

    private fun probeSuccess(path: String): HttpResponse = when (path) {
        "/generate_204", "/gen_204" -> HttpResponse(204)
        "/connecttest.txt" -> plain("Microsoft Connect Test")
        "/ncsi.txt" -> plain("Microsoft NCSI")
        "/success.txt" -> plain("success")
        "/canonical.html", "/captiveportal" -> redirectToPortal(request = null, port = handler.portalPort())
        else -> plain("Success")
    }

    private fun parseBody(raw: String): JSONObject? =
        runCatching { JSONObject(raw) }.getOrNull()

    private fun json(body: String, status: Int = 200): HttpResponse =
        HttpResponse(
            status,
            "application/json; charset=utf-8",
            headers = noStoreHeaders(),
            body = body.toByteArray(Charsets.UTF_8)
        )

    private fun plain(text: String, status: Int = 200): HttpResponse =
        HttpResponse(status, "text/plain; charset=utf-8", body = text.toByteArray(Charsets.UTF_8))

    private fun portalHtmlResponse(): HttpResponse = HttpResponse(
        status = 200,
        contentType = "text/html; charset=utf-8",
        headers = htmlHeaders(),
        body = html.toByteArray(Charsets.UTF_8)
    )

    private fun redirectToPortal(request: HttpRequest?, port: Int): HttpResponse {
        val target = portalUrl(request, port)
        // 网关未知时直接返回门户页面，避免相对跳转被解析到探测域名而打不开
        if (target.isBlank()) return portalHtmlResponse()
        return HttpResponse(
            status = 302,
            contentType = "text/html; charset=utf-8",
            headers = htmlHeaders() + mapOf("Location" to target),
            body = "<html><body>正在跳转到门户…</body></html>".toByteArray(Charsets.UTF_8)
        )
    }

    private fun portalUrl(request: HttpRequest?, port: Int): String {
        val gw = handler.gatewayIp().ifBlank { gateway }.ifBlank {
            request?.headers?.get("host")?.substringBefore(':')?.takeIf { looksLikeIpv4(it) }.orEmpty()
        }
        return if (gw.isBlank()) "" else "http://$gw:$port/portal"
    }

    private fun resolveGateway(): String =
        runCatching { handler.gatewayIp() }.getOrDefault("")

    private fun noStoreHeaders(): Map<String, String> = mapOf(
        "Cache-Control" to "no-store, no-cache, must-revalidate",
        "Pragma" to "no-cache",
        "Expires" to "0",
        "X-Content-Type-Options" to "nosniff",
        "X-Frame-Options" to "DENY",
        "Referrer-Policy" to "no-referrer",
        "Permissions-Policy" to "geolocation=(), camera=(), microphone=()"
    )

    /** 门户页面额外加 CSP：页面本身只用同源脚本与内联样式，禁止被任何站点嵌套。 */
    private fun htmlHeaders(): Map<String, String> = noStoreHeaders() + mapOf(
        "Content-Security-Policy" to CSP
    )

    private fun looksLikeIpv4(value: String): Boolean =
        value.split('.').let { parts ->
            parts.size == 4 && parts.all { it.toIntOrNull()?.let { v -> v in 0..255 } == true }
        }

    private fun loadPortalHtml(): String {
        val fromAsset = runCatching {
            context.assets.open("portal/index.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
        if (!fromAsset.isNullOrBlank()) return fromAsset
        val fromHandler = runCatching { handler.portalHtml() }.getOrDefault("")
        if (fromHandler.isNotBlank()) return fromHandler
        return FALLBACK_HTML
    }

    companion object {
        private const val NAME_LIMIT = 20

        private const val CSP = "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'"

        private val SUCCESS_HTML = """
            <HTML><HEAD><TITLE>Success</TITLE></HEAD><BODY>Success</BODY></HTML>
        """.trimIndent()

        private val FALLBACK_HTML = """
            <!DOCTYPE html><html lang="zh-CN"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>域启热点门户</title></head><body style="font-family:sans-serif;padding:32px">
            <h2>域启热点门户</h2><p>连接热点后，请先完成上网验证。</p></body></html>
        """.trimIndent()
    }
}
