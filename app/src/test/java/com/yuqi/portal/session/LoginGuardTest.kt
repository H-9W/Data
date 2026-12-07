package com.yuqi.portal.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.5：登录失败限流单独成类后，把「窗口内锁定、过期复位、成功清零」三种行为钉死。
 */
class LoginGuardTest {

    private var now = 1_000L
    private fun guard(max: Int = 3, windowMs: Long = 60_000L, tracked: Int = 8) =
        LoginGuard(maxAttempts = max, windowMs = windowMs, maxTracked = tracked) { now }

    @Test
    fun locksAfterMaxFailuresInsideWindow() {
        val g = guard()
        assertFalse(g.isLocked("10.0.0.2"))
        g.onFailure("10.0.0.2")
        g.onFailure("10.0.0.2")
        assertFalse(g.isLocked("10.0.0.2"))
        g.onFailure("10.0.0.2")
        assertTrue(g.isLocked("10.0.0.2"))
    }

    @Test
    fun windowExpiryUnlocks() {
        val g = guard()
        repeat(3) { g.onFailure("10.0.0.3") }
        assertTrue(g.isLocked("10.0.0.3"))
        now += 61_000L
        assertFalse(g.isLocked("10.0.0.3"))
        // 过期后再失败，从 1 重新数
        g.onFailure("10.0.0.3")
        assertFalse(g.isLocked("10.0.0.3"))
    }

    @Test
    fun successClearsFailures() {
        val g = guard()
        repeat(2) { g.onFailure("10.0.0.4") }
        g.onSuccess("10.0.0.4")
        g.onFailure("10.0.0.4")
        g.onFailure("10.0.0.4")
        assertFalse(g.isLocked("10.0.0.4"))
    }

    @Test
    fun tracksAreBounded() {
        val g = guard(tracked = 4)
        // 4 个不同 IP 各失败一次，容量到顶后新 IP 不应该让记录无限增长
        repeat(10) { i ->
            now += 1_000L
            g.onFailure("10.0.1.$i")
        }
        // 旧记录被清掉后可继续登录，不会因为「表满」被永久锁死
        assertFalse(g.isLocked("10.0.1.9"))
    }
}
