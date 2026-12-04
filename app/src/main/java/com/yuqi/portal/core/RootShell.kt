package com.yuqi.portal.core

import java.io.InputStream
import java.util.concurrent.TimeUnit

data class ShellResult(val exitCode: Int, val stdout: String, val stderr: String) {
    val ok: Boolean get() = exitCode == 0
}

/**
 * 所有 su 命令的统一入口，禁止在主线程调用。
 */
object RootShell {

    @Volatile
    private var cachedAvailable: Boolean? = null

    @Volatile
    private var cachedAt: Long = 0L

    fun isRootAvailable(refresh: Boolean = false): Boolean {
        if (!refresh) {
            cachedAvailable?.let { available ->
                // 已授权可长期复用；未授权只缓存 8 秒，便于用户在启动后再授权
                if (available || System.currentTimeMillis() - cachedAt < 8_000L) return available
            }
        }
        val result = run("id", 4000)
        val available = result.exitCode == 0 && result.stdout.contains("uid=0")
        cachedAvailable = available
        cachedAt = System.currentTimeMillis()
        return available
    }

    fun run(command: String, timeoutMs: Long = 5000): ShellResult {
        var process: Process? = null
        return try {
            process = ProcessBuilder("su", "-c", command).start()
            val out = StreamCollector(process.inputStream).also { it.start() }
            val err = StreamCollector(process.errorStream).also { it.start() }
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroy()
                out.join(500)
                err.join(500)
                ShellResult(-1, out.text(), err.text())
            } else {
                out.join(1000)
                err.join(1000)
                ShellResult(process.exitValue(), out.text(), err.text())
            }
        } catch (e: Exception) {
            process?.destroy()
            ShellResult(-1, "", e.message ?: "su 执行失败")
        }
    }

    private class StreamCollector(private val input: InputStream) : Thread() {
        private val builder = StringBuilder()

        init {
            isDaemon = true
        }

        override fun run() {
            try {
                input.bufferedReader().use { reader ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val n = reader.read(buffer)
                        if (n < 0) break
                        synchronized(builder) { builder.append(buffer, 0, n) }
                    }
                }
            } catch (_: Exception) {
                // 进程被销毁时读取会抛异常，忽略即可
            }
        }

        fun text(): String = synchronized(builder) { builder.toString() }
    }
}
