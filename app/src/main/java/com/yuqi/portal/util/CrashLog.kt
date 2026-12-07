package com.yuqi.portal.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃兜底记录（1.5 稳定加固）。
 *
 * 应用自己的协程异常已经在 [com.yuqi.portal.core.PortalController] 里接住了，
 * 但真实闪退还有别的来源：主线程 OOM、Compose 渲染、Shizuku binder 断开。
 * 这些以前只能靠 `adb logcat` 事后翻，用户在手机上什么都看不到。
 *
 * 这里挂一个默认未捕获异常处理器：把「最近一次闪退」写进 files/last-crash.txt，
 * 下次启动时读出来塞进「运行日志」并删掉，用户自己就能在设置页看到上次为什么退。
 */
object CrashLog {

    private const val FILE_NAME = "last-crash.txt"
    private const val MAX_CHARS = 900

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(appContext, thread, error) }
            // 交还给系统原有处理器，保证系统弹出的崩溃流程不变
            if (previous != null) previous.uncaughtException(thread, error)
            @Suppress("DEPRECATION")
            if (previous == null) android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    /** 读出上次闪退记录并立即删除，避免每次启动重复提示。 */
    fun takeLast(context: Context): String? {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        if (!file.exists()) return null
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        runCatching { file.delete() }
        return text?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun write(context: Context, thread: Thread, error: Throwable) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val body = buildString {
            append(time).append('\n')
            append("线程 ").append(thread.name).append('\n')
            append(error.javaClass.name).append(": ").append(error.message ?: "").append('\n')
            error.stackTrace.take(6).forEach { frame ->
                append("  at ").append(frame.toString()).append('\n')
            }
        }.take(MAX_CHARS)
        File(context.applicationContext.filesDir, FILE_NAME)
            .writeText(body, Charsets.UTF_8)
    }
}
