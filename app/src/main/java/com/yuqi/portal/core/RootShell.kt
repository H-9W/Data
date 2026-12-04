package com.yuqi.portal.core

import java.util.concurrent.atomic.AtomicLong

data class ShellResult(val exitCode: Int, val stdout: String, val stderr: String) {
    val ok: Boolean get() = exitCode == 0
}

/**
 * root 后端：所有 su 命令的统一入口，禁止在主线程调用。
 *
 * 默认复用**同一个常驻 su 会话**（只授权一次），而不是每条命令都新起一个 `su -c` 进程，
 * 否则 Magisk / KernelSU 会按轮询频率不停弹「已授予超级用户权限」。
 * 常驻会话不可用时（部分 ROM 的 su 不支持交互模式）自动降级为 `su -c`。
 */
object RootShell {

    private val lock = Any()

    @Volatile
    private var session: ShellSession? = null

    @Volatile
    private var cachedAvailable: Boolean? = null

    @Volatile
    private var cachedAt: Long = 0L

    @Volatile
    private var interactiveSupported = true

    fun isRootAvailable(refresh: Boolean = false): Boolean {
        if (!refresh) {
            cachedAvailable?.let { available ->
                // 已授权可长期复用；未授权只缓存 8 秒，便于用户在启动后再授权
                if (available || System.currentTimeMillis() - cachedAt < 8_000L) return available
            }
        }
        // 交互会话可能在 Magisk / KernelSU 授权弹窗还没点确认时先超时，再补一次 `su -c` 兜底，
        // 否则用户明明点了允许，界面仍然停在「未授权」。
        var result = run("id", 8_000)
        var available = result.exitCode == 0 && result.stdout.contains("uid=0")
        if (!available) {
            result = ShellSession.runOnce("id", 8_000, arrayOf("su", "-c"))
            available = result.exitCode == 0 && result.stdout.contains("uid=0")
        }
        cachedAvailable = available
        cachedAt = System.currentTimeMillis()
        if (!available) closeSession()
        return available
    }

    /** 提前建立常驻会话，让用户只在启动时看到一次授权弹窗。 */
    fun warmUp() {
        // 缓存是「未授权」时必须重新探测：用户可能刚在 Magisk / KernelSU 里点了允许，
        // 或刚从 Shizuku 方式切回来，沿用旧缓存会一直显示未授权。
        if (cachedAvailable == false) {
            invalidate()
        }
        synchronized(lock) {
            if (session?.isAlive == true) return
            openSession()
        }
    }

    fun run(command: String, timeoutMs: Long = 5000): ShellResult {
        synchronized(lock) {
            if (interactiveSupported) {
                val current = session?.takeIf { it.isAlive } ?: openSession()
                if (current != null) {
                    val result = current.exec(command, timeoutMs)
                    if (result != null) return result
                    closeSessionLocked()
                    // 会话异常（超时/进程退出）时不再重试交互模式，直接降级，避免卡顿
                    interactiveSupported = false
                }
            }
        }
        return ShellSession.runOnce(command, timeoutMs, arrayOf("su", "-c"))
    }

    /** 释放常驻会话（应用退出或用户停止门户时调用）。 */
    fun closeSession() {
        synchronized(lock) { closeSessionLocked() }
    }

    private fun closeSessionLocked() {
        val current = session ?: return
        session = null
        runCatching { current.close() }
    }

    private fun openSession(): ShellSession? {
        if (!interactiveSupported) return null
        return try {
            val process = ProcessBuilder("su").start()
            val created = ShellSession(process, "su")
            if (!created.start()) {
                created.close()
                interactiveSupported = false
                null
            } else {
                session = created
                created
            }
        } catch (_: Exception) {
            interactiveSupported = false
            null
        }
    }

    /** 让下一次 [isRootAvailable] 重新探测（用户可能在系统里重新授权）。 */
    fun invalidate() {
        cachedAvailable = null
        cachedAt = 0L
        closeSession()
        interactiveSupported = true
    }
}
