package com.yuqi.portal.core

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock

data class ShellResult(val exitCode: Int, val stdout: String, val stderr: String) {
    val ok: Boolean get() = exitCode == 0
}

/**
 * root 后端：所有 su 命令的统一入口，禁止在主线程调用。
 *
 * 默认复用**同一个常驻 su 会话**（只授权一次），而不是每条命令都新起一个 `su -c` 进程，
 * 否则 Magisk / KernelSU 会按轮询频率不停弹「已授予超级用户权限」。
 * 常驻会话不可用时（部分 ROM 的 su 不支持交互模式）自动降级为 `su -c`。
 *
 * 多核模式：可维护 1~[MAX_WORKERS] 个常驻会话，命令按「空闲会话」分发，
 * 采集（dumpsys / ip neigh）与放行（iptables）不再互相排队。
 * 会话数量固定后再变化时只增删差额，避免频繁重建触发授权提示。
 */
object RootShell {

    const val MAX_WORKERS = 4

    private val lock = Any()

    /** 常驻会话池，数量跟随 [targetWorkers]。 */
    private val workers = ArrayList<Worker>()

    @Volatile
    private var targetWorkers = 1

    private val cursor = AtomicInteger(0)

    @Volatile
    private var cachedAvailable: Boolean? = null

    @Volatile
    private var cachedAt = 0L

    @Volatile
    private var interactiveSupported = true

    private class Worker(val session: ShellSession) {
        val gate = ReentrantLock()
        @Volatile
        var retired = false
    }

    /** 设置并行会话数（1 = 单核，与旧版行为一致）。 */
    fun setWorkerCount(count: Int) {
        val target = count.coerceIn(1, MAX_WORKERS)
        synchronized(lock) {
            targetWorkers = target
            while (workers.size > target) {
                retireLocked(workers.removeAt(workers.size - 1))
            }
        }
    }

    fun targetWorkerCount(): Int = targetWorkers

    /** 当前实际存活的会话数，用于界面显示。 */
    fun liveWorkerCount(): Int = synchronized(lock) {
        workers.count { !it.retired && it.session.isAlive }
    }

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
        synchronized(lock) { ensureWorkersLocked() }
    }

    fun run(command: String, timeoutMs: Long = 5000): ShellResult {
        val worker = acquire(timeoutMs + 1_000L)
        if (worker != null) {
            try {
                val result = worker.session.exec(command, timeoutMs)
                if (result != null) return result
                // 会话已不可用：摘掉这个 worker，只影响这一条命令，其它 worker 继续可用
                retire(worker)
            } catch (_: Throwable) {
                retire(worker)
            } finally {
                if (worker.gate.isHeldByCurrentThread) worker.gate.unlock()
            }
        }
        return ShellSession.runOnce(command, timeoutMs, arrayOf("su", "-c"))
    }

    /** 释放全部常驻会话（应用退出或用户停止门户时调用）。 */
    fun closeSession() {
        val closed = synchronized(lock) {
            val list = workers.toList()
            workers.clear()
            list
        }
        for (worker in closed) retire(worker)
    }

    /** 让下一次 [isRootAvailable] 重新探测（用户可能在系统里重新授权）。 */
    fun invalidate() {
        cachedAvailable = null
        cachedAt = 0L
        interactiveSupported = true
        closeSession()
    }

    // ---------------- 内部实现 ----------------

    private fun retire(worker: Worker) {
        worker.retired = true
        synchronized(lock) { workers.remove(worker) }
        runCatching { worker.session.close() }
    }

    private fun retireLocked(worker: Worker) {
        worker.retired = true
        runCatching { worker.session.close() }
    }

    private fun ensureWorkersLocked() {
        if (!interactiveSupported) return
        if (workers.size >= targetWorkers) return
        while (workers.size < targetWorkers) {
            val session = openSessionLocked() ?: break
            workers += Worker(session)
        }
    }

    /** 取一个空闲会话；都在忙时轮询等待，超时返回 null（调用方降级为一次性 su）。 */
    private fun acquire(timeoutMs: Long): Worker? {
        synchronized(lock) { ensureWorkersLocked() }
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val snapshot = synchronized(lock) {
                if (workers.isEmpty()) emptyList() else workers.toList()
            }
            if (snapshot.isEmpty()) return null
            val start = (cursor.getAndIncrement() and Int.MAX_VALUE) % snapshot.size
            for (i in snapshot.indices) {
                val worker = snapshot[(start + i) % snapshot.size]
                if (worker.retired) continue
                if (!worker.gate.tryLock()) continue
                if (worker.session.isAlive) return worker
                worker.gate.unlock()
                retire(worker)
            }
            if (System.currentTimeMillis() >= deadline) return null
            try {
                Thread.sleep(3)
            } catch (_: InterruptedException) {
                return null
            }
        }
    }

    private fun openSessionLocked(): ShellSession? {
        if (!interactiveSupported) return null
        return try {
            val process = ProcessBuilder("su").start()
            val created = ShellSession(process, "su${workers.size + 1}")
            if (!created.start()) {
                created.close()
                interactiveSupported = false
                null
            } else {
                created
            }
        } catch (_: Exception) {
            interactiveSupported = false
            null
        }
    }
}

/**
 * 并行执行：多核模式下把多条互不依赖的命令分到不同常驻会话同时跑，
 * 例如「邻居表 / dumpsys tethering / DHCP 租约」原本串行约 3 次 su 往返，
 * 并行后总耗时接近最慢的那一条。
 */
object ShellParallel {

    private val executor = Executors.newFixedThreadPool(RootShell.MAX_WORKERS) { runnable ->
        Thread(runnable, "yq-parallel").apply { isDaemon = true }
    }

    /** 当前可并行度：Root 多核时等于会话数，Shizuku / 单核时为 1。 */
    fun capacity(): Int =
        if (Shell.mode == ActivationMode.ROOT) RootShell.liveWorkerCount() else 1

    /**
     * 按顺序返回每条命令的结果。可并行度不足时按批次并行，保证不会超过会话数。
     * 单条命令失败不影响其它命令的结果。
     */
    fun groupRun(commands: List<Pair<String, Long>>): List<ShellResult> {
        if (commands.isEmpty()) return emptyList()
        val capacity = capacity()
        if (capacity <= 1 || commands.size == 1) {
            return commands.map { (command, timeout) -> Shell.run(command, timeout) }
        }
        return commands.chunked(capacity).flatMap { chunk ->
            if (chunk.size == 1) {
                listOf(Shell.run(chunk[0].first, chunk[0].second))
            } else {
                val futures = chunk.map { (command, timeout) ->
                    executor.submit(Callable { Shell.run(command, timeout) })
                }
                futures.map { future ->
                    runCatching { future.get() }.getOrElse {
                        ShellResult(-1, "", it.message ?: "并行执行失败")
                    }
                }
            }
        }
    }
}
