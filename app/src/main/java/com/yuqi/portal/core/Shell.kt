package com.yuqi.portal.core

/** 激活方式：root 或 Shizuku。两者互斥，切换后需要重新检测环境。 */
enum class ActivationMode(val label: String) {
    ROOT("Root"),
    SHIZUKU("Shizuku");

    companion object {
        fun parse(value: String?): ActivationMode =
            entries.firstOrNull { it.name == value } ?: ROOT
    }
}

/**
 * 命令执行的统一入口：根据当前激活方式路由到 root 或 Shizuku。
 *
 * 只有 root 模式能改写 iptables；Shizuku 是 shell 身份，读写系统信息可以，
 * 改防火墙会被内核拒绝，因此 [canFirewall] 只在 root 模式返回 true。
 */
object Shell {

    @Volatile
    var mode: ActivationMode = ActivationMode.ROOT
        private set

    fun switchTo(value: ActivationMode) {
        if (mode == value) return
        closeSessions()
        // 切回 root 时清掉旧的「未授权 / 交互会话失效」缓存，否则会一直显示授权失败
        if (value == ActivationMode.ROOT) RootShell.invalidate()
        mode = value
    }

    /** 手动「重新检测」：两种后端都重置，再重新探测一次。 */
    fun refresh() {
        RootShell.invalidate()
        ShizukuShell.reset()
        warmUp()
    }

    fun run(command: String, timeoutMs: Long = 5000): ShellResult =
        if (mode == ActivationMode.SHIZUKU) {
            ShizukuShell.run(command, timeoutMs)
        } else {
            RootShell.run(command, timeoutMs)
        }

    /** 是否具备执行 shell 命令的能力（不区分身份）。 */
    fun isReady(): Boolean =
        if (mode == ActivationMode.SHIZUKU) ShizukuShell.isAuthorized() else RootShell.isRootAvailable()

    /** Shizuku 是 shell 身份，改不了 iptables。 */
    fun canFirewall(): Boolean =
        mode == ActivationMode.ROOT && RootShell.isRootAvailable()

    fun warmUp() {
        if (mode == ActivationMode.SHIZUKU) ShizukuShell.warmUp() else RootShell.warmUp()
    }

    /** 多核并行度（1~4）：只对 Root 生效，Shizuku 共用一个用户服务进程。 */
    fun setWorkerCount(count: Int) {
        RootShell.setWorkerCount(count)
    }

    fun workerCount(): Int =
        if (mode == ActivationMode.ROOT) RootShell.liveWorkerCount().coerceAtLeast(1) else 1

    fun parallelEnabled(): Boolean =
        mode == ActivationMode.ROOT && RootShell.targetWorkerCount() > 1

    fun closeSessions() {
        runCatching { RootShell.closeSession() }
        runCatching { ShizukuShell.close() }
    }

    fun statusText(): String = when (mode) {
        ActivationMode.ROOT -> if (RootShell.isRootAvailable()) "Root 已授权" else "Root 未授权"
        ActivationMode.SHIZUKU -> ShizukuShell.statusText()
    }

    fun invalidate() {
        RootShell.invalidate()
    }
}
