package com.yuqi.portal.session

import java.util.concurrent.ConcurrentHashMap

/**
 * 1.5：门户登录失败限流，从 `PortalController` 里抽出来单独成类。
 *
 * 原来「计数 + 窗口 + 清理」三件事散在控制器里，既不好测，也有一个隐患：
 * `ConcurrentHashMap` 只增不减，被反复换 IP 的扫描器打过之后会一直留着失败记录。
 * 这里把窗口内计数、成功后清零、过期清理和容量上限收拢到一处。
 */
class LoginGuard(
    private val maxAttempts: Int = 8,
    private val windowMs: Long = 60_000L,
    private val maxTracked: Int = 256,
    private val clock: () -> Long = System::currentTimeMillis
) {

    private data class Attempt(var count: Int, var windowAt: Long)

    private val attempts = ConcurrentHashMap<String, Attempt>()

    /** 窗口内失败次数已达上限：本次请求直接拒答，不再比对密码。 */
    fun isLocked(ip: String): Boolean {
        val attempt = attempts[ip] ?: return false
        if (clock() - attempt.windowAt > windowMs) {
            attempts.remove(ip)
            return false
        }
        return attempt.count >= maxAttempts
    }

    fun onFailure(ip: String) {
        val now = clock()
        val attempt = attempts[ip]
        if (attempt == null || now - attempt.windowAt > windowMs) {
            if (attempts.size >= maxTracked) sweep(now)
            attempts[ip] = Attempt(1, now)
        } else {
            attempt.count += 1
        }
    }

    fun onSuccess(ip: String) {
        attempts.remove(ip)
    }

    fun reset() = attempts.clear()

    /** 容量到顶时先清过期记录；仍满则整体清空，宁可放宽一次也不无限涨内存。 */
    private fun sweep(now: Long) {
        val expired = attempts.entries.filter { now - it.value.windowAt > windowMs }.map { it.key }
        expired.forEach { attempts.remove(it) }
        if (attempts.size >= maxTracked) attempts.clear()
    }
}
