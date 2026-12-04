package com.yuqi.portal.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.yuqi.portal.core.ShellServiceBinder
import java.util.concurrent.TimeUnit

/**
 * Shizuku UserService：由 Shizuku 以 shell 身份托管的服务，
 * 在里面执行 `sh -c` 就等价于 `adb shell`，不需要 root，也不会反复弹授权。
 *
 * 输出用独立线程持续读走，避免 `dumpsys` 这类大输出把管道写满导致卡死；
 * 回传前截断，避免超过 Binder 1MB 事务上限。
 */
class ShizukuUserService : Service() {

    private val binder = ShellServiceBinder { command, timeoutMs ->
        var process: Process? = null
        val output = StringBuilder()
        val lock = Any()
        try {
            val started = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            process = started

            val drain = Thread({
                runCatching {
                    started.inputStream.bufferedReader().use { reader ->
                        val buffer = CharArray(4096)
                        while (true) {
                            val read = reader.read(buffer)
                            if (read <= 0) break
                            synchronized(lock) {
                                if (output.length < MAX_OUTPUT) output.append(buffer, 0, read)
                            }
                        }
                    }
                }
            }, "yq-shell-drain").apply {
                isDaemon = true
                start()
            }

            val finished = started.waitFor(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
            if (!finished) {
                started.destroy()
                drain.join(200)
                "__YQ_EXIT__-1\n执行超时"
            } else {
                drain.join(400)
                val text = synchronized(lock) { output.toString() }
                "__YQ_EXIT__${started.exitValue()}\n$text"
            }
        } catch (e: Exception) {
            runCatching { process?.destroy() }
            "__YQ_EXIT__-1\n${e.message ?: "执行失败"}"
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    private companion object {
        const val MAX_OUTPUT = 200_000
    }
}
