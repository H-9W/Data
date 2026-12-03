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
        gateway = runCatching {
            JSONObject(handler.configJson("")).optString("gateway", "")
        }.getOrDefault("")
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
        val path = request.path
        val approved = runCatching { handler.isApproved(request.remoteIp) }.getOrDefault(false)

        return when {
            path == "/generate_204" || path == "/gen_204" -> {
                if (approved) HttpResponse(204) else redirectToPortal(port)
            }

            path == "/hotspot-detect.html" || path == "/library/test/success.html" -> {
                if (approved) {
                    plain("Success")
                } else {
                    HttpResponse(200, body = html.toByteArray(Charsets.UTF_8))
                }
            }

            path == "/connecttest.txt" -> {
                if (approved) plain("Microsoft Connect Test") else redirectToPortal(port)
            }

            path == "/ncsi.txt" -> {
                if (approved) plain("Microsoft NCSI") else redirectToPortal(port)
            }

            path == "/portal" || path == "/portal/" || path == "/index.html" ->
                HttpResponse(200, body = html.toByteArray(Charsets.UTF_8))

            path == "/api/config" && request.method == "GET" ->
                json(handler.configJson(request.remoteIp))

            path == "/api/status" && request.method == "GET" ->
                json(handler.statusJson(request.remoteIp))

            path == "/api/login" && request.method == "POST" -> {
                val body = parseBody(request.body)
                val name = body?.optString("name", "").orEmpty()
                if (body == null || !body.has("name") || !body.has("password")) {
                    json("""{"status":"ERROR","message":"参数不完整"}""")
                } else {
                    json(handler.login(request.remoteIp, name, body.optString("password", "")))
                }
            }

            path == "/api/request" && request.method == "POST" -> {
                val body = parseBody(request.body)
                val name = body?.optString("name", "").orEmpty()
                if (body == null || !body.has("name")) {
                    json("""{"status":"ERROR","message":"参数不完整"}""")
                } else {
                    json(handler.requestAccess(request.remoteIp, name))
                }
            }

            path == "/favicon.ico" -> HttpResponse(204)

            approved -> HttpResponse(404, "text/plain; charset=utf-8", body = "Not Found".toByteArray())

            else -> redirectToPortal(port)
        }
    }

    private fun parseBody(raw: String): JSONObject? =
        runCatching { JSONObject(raw) }.getOrNull()

    private fun json(body: String): HttpResponse =
        HttpResponse(200, "application/json; charset=utf-8", body = body.toByteArray(Charsets.UTF_8))

    private fun plain(text: String): HttpResponse =
        HttpResponse(200, "text/plain; charset=utf-8", body = text.toByteArray(Charsets.UTF_8))

    private fun redirectToPortal(port: Int): HttpResponse {
        if (gateway.isBlank()) {
            gateway = runCatching {
                JSONObject(handler.configJson("")).optString("gateway", "")
            }.getOrDefault("")
        }
        val location = if (gateway.isBlank()) "/portal" else "http://$gateway:$port/portal"
        return HttpResponse(
            302,
            "text/html; charset=utf-8",
            mapOf("Location" to location),
            "<html><body>正在跳转到门户…</body></html>".toByteArray(Charsets.UTF_8)
        )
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
        private val FALLBACK_HTML = """
            <!DOCTYPE html><html lang="zh-CN"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>域启热点门户</title></head><body style="font-family:sans-serif;padding:32px">
            <h2>域启热点门户</h2><p>连接热点后，请先完成上网验证。</p></body></html>
        """.trimIndent()
    }
}
