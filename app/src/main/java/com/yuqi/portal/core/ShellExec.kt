package com.yuqi.portal.core

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.Writer
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * 常驻 shell 会话：写入命令 + 结束标记，读到标记即认为本次命令结束。
 *
 * root 与 Shizuku 两个后端共用这段实现，只是底层 [Process] 的来源不同：
 * root 来自 `su`，Shizuku 来自 `Shizuku.newProcess` / UserService。
 */
internal class ShellSession(private val process: Process, private val tag: String) {

    private val writer: Writer = OutputStreamWriter(process.outputStream, Charsets.UTF_8)
    private val output = StringBuilder()
    private val bufferLock = Object()
    private val seq = AtomicLong(0)
    private var closed = false
    private var pump: Thread? = null

    val isAlive: Boolean get() = process.isAlive && !closed

    fun start(probe: String = "id", probeTimeoutMs: Long = 4000): Boolean {
        val thread = Thread({
            val reader = BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8))
            val chunk = CharArray(4096)
            try {
                while (true) {
                    val count = reader.read(chunk)
                    if (count < 0) break
                    synchronized(bufferLock) {
                        output.append(chunk, 0, count)
                        bufferLock.notifyAll()
                    }
                }
            } catch (_: Exception) {
                // 进程被销毁时读取会抛异常，忽略即可
            } finally {
                synchronized(bufferLock) {
                    closed = true
                    bufferLock.notifyAll()
                }
            }
        }, "yq-shell-$tag")
        thread.isDaemon = true
        pump = thread
        thread.start()
        val probeResult = exec(probe, probeTimeoutMs) ?: return false
        return probeResult.exitCode == 0
    }

    /** 返回 null 表示会话已不可用，需要降级或重连。 */
    fun exec(command: String, timeoutMs: Long): ShellResult? {
        val id = seq.incrementAndGet()
        val marker = "__YQ_DONE_${id}__"
        synchronized(bufferLock) { output.setLength(0) }
        try {
            writer.write(command)
            writer.write("\n")
            writer.write("echo \"$marker:\$?\"\n")
            writer.flush()
        } catch (_: Exception) {
            return null
        }

        val deadline = System.currentTimeMillis() + timeoutMs
        val result = StringBuilder()
        var exitCode: Int? = null
        var timedOut = false
        val needle = "$marker:"
        // 直接在缓冲区上按字符扫描结束标记：每次等待醒来都复制整段输出会让
        // dumpsys 这类大输出产生 O(n²) 的字符串拷贝，这里改成增量查找。
        var searchFrom = 0
        synchronized(bufferLock) {
            while (true) {
                val at = indexOfBuffer(output, needle, searchFrom)
                if (at >= 0) {
                    val eol = indexOfCharBuffer(output, '\n', at)
                    if (eol >= 0) {
                        exitCode = output.substring(at + needle.length, eol).trim().toIntOrNull() ?: 0
                        result.append(output, 0, at)
                        break
                    }
                    searchFrom = at
                } else {
                    searchFrom = maxOf(searchFrom, output.length - needle.length + 1)
                }
                val remain = deadline - System.currentTimeMillis()
                if (remain <= 0) {
                    timedOut = true
                    break
                }
                if (closed) break
                try {
                    bufferLock.wait(minOf(remain, 200L))
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
        val code = exitCode
        if (timedOut || code == null) return null
        return ShellResult(code, result.toString(), "")
    }

    fun close() {
        runCatching {
            writer.write("exit\n")
            writer.flush()
        }
        runCatching {
            if (!process.waitFor(300, TimeUnit.MILLISECONDS)) process.destroy()
        }
        pump?.interrupt()
    }

    companion object {
        /** 在 StringBuilder 上直接查找子串，不产生临时 String。 */
        internal fun indexOfBuffer(buffer: StringBuilder, needle: String, from: Int): Int {
            val last = buffer.length - needle.length
            var i = maxOf(0, from)
            while (i <= last) {
                var matched = true
                var k = 0
                while (k < needle.length) {
                    if (buffer[i + k] != needle[k]) {
                        matched = false
                        break
                    }
                    k++
                }
                if (matched) return i
                i++
            }
            return -1
        }

        internal fun indexOfCharBuffer(buffer: StringBuilder, target: Char, from: Int): Int {
            var i = maxOf(0, from)
            while (i < buffer.length) {
                if (buffer[i] == target) return i
                i++
            }
            return -1
        }

        /** 一次性执行（没有常驻会话时使用）。 */
        fun runOnce(command: String, timeoutMs: Long, prefix: Array<String>): ShellResult {
            var process: Process? = null
            return try {
                process = ProcessBuilder(*prefix, command).start()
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
                ShellResult(-1, "", e.message ?: "命令执行失败")
            }
        }
    }
}

internal class StreamCollector(private val input: InputStream) : Thread() {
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
