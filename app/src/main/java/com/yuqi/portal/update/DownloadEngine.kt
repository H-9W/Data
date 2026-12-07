package com.yuqi.portal.update

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/**
 * 1.5.4：下载内核，从 [UpdateManager] 里抽出来，不再依赖任何 Android API。
 *
 * 这样做的好处很直接：整包下载、HTTP Range 续传、服务器忽略 Range 退回整包、摘要计算，
 * 都能在 JVM 单测里用一个本地 `HttpServer` 跑到，不必等真机。
 *
 * 行为约定：
 * - 已有 `.part` 且小于远端大小时，带 `Range: bytes=N-` 续传；服务端回 `206` 才续写，
 *   回 `200`（不支持 Range 或远端文件已变）则清空重下；
 * - 摘要始终是「整包」的 SHA-256：续传前先把已有片段喂给摘要器，再追加新字节；
 * - 网络或 HTTP 错误直接抛 [IOException]，`.part` 由调用方决定保留还是删除（保留才能续传）。
 */
object DownloadEngine {

    /** 下载结果：[size] 是落盘后的完整字节数，[sha256] 是整包摘要（小写十六进制）。 */
    data class Outcome(val size: Long, val sha256: String, val resumedFrom: Long)

    fun download(
        url: String,
        partial: File,
        expectedSize: Long = 0L,
        timeoutMs: Int = 8_000,
        userAgent: String = "YuqiPortal",
        onProgress: (bytes: Long, total: Long) -> Unit = { _, _ -> }
    ): Outcome {
        var existing = if (partial.isFile) partial.length().coerceAtLeast(0L) else 0L
        if (expectedSize > 0 && existing > expectedSize) {
            // 上次留下的临时文件比整包还大，肯定不对，直接丢掉
            partial.delete()
            existing = 0L
        }
        val digest = MessageDigest.getInstance("SHA-256")
        if (existing > 0) partial.inputStream().use { feed(it, digest) }

        val connection = open(url, existing, timeoutMs, userAgent)
        try {
            val code = connection.responseCode
            if (code >= 400) throw IOException("HTTP $code")
            var resumed = existing
            if (existing > 0 && code != HttpURLConnection.HTTP_PARTIAL) {
                resumed = 0L
                digest.reset()
            }
            val length = connection.contentLengthLong
            val total = when {
                code == HttpURLConnection.HTTP_PARTIAL && length > 0 -> resumed + length
                length > 0 -> length
                else -> expectedSize
            }
            connection.inputStream.use { input ->
                FileOutputStream(partial, resumed > 0).use { output ->
                    var bytes = resumed
                    val buffer = ByteArray(8 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        bytes += read
                        onProgress(bytes, total)
                    }
                    output.flush()
                }
            }
            return Outcome(partial.length(), digest.digest().toHex(), resumed)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun open(url: String, rangeFrom: Long, timeoutMs: Int, userAgent: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/vnd.github+json")
            if (rangeFrom > 0L) setRequestProperty("Range", "bytes=$rangeFrom-")
        }

    private fun feed(input: InputStream, digest: MessageDigest) {
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return
            digest.update(buffer, 0, read)
        }
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { String.format(Locale.US, "%02x", it) }
}
