package com.yuqi.portal.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** 1.5：本机地址缓存抽成 [SelfIpProvider] 后，TTL 与失效行为需要有测试兜着。 */
class SelfIpProviderTest {

    private var now = 0L
    private var calls = 0

    @Test
    fun cachesWithinTtlAndRefreshesAfter() {
        var list = listOf("192.168.43.1")
        val provider = SelfIpProvider(ttlMs = 1_000L, clock = { now }, source = {
            calls += 1
            list
        })

        assertEquals(listOf("192.168.43.1"), provider.current())
        assertEquals(1, calls)

        now += 500L
        list = listOf("192.168.44.1")
        // TTL 内继续用旧值，不重复枚举网卡
        assertEquals(listOf("192.168.43.1"), provider.current())
        assertEquals(1, calls)

        now += 600L
        assertEquals(listOf("192.168.44.1"), provider.current())
        assertEquals(2, calls)
    }

    @Test
    fun invalidateForcesNextRead() {
        val provider = SelfIpProvider(ttlMs = 10_000L, clock = { now }, source = {
            calls += 1
            listOf("10.0.0.$calls")
        })
        provider.current()
        provider.invalidate()
        assertEquals(listOf("10.0.0.2"), provider.current())
    }
}
