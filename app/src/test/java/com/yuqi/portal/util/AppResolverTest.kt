package com.yuqi.portal.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppResolverTest {

    @Test
    fun wechatBeatsBroaderQqRule() {
        val hit = AppResolver.resolve("weixin.qq.com")
        assertEquals("微信", hit?.name)
        assertEquals("com.tencent.mm", hit?.packageName)
    }

    @Test
    fun subdomainMatchesParentRule() {
        val hit = AppResolver.resolve("cdn.bilibili.com")
        assertEquals("哔哩哔哩", hit?.name)
    }

    @Test
    fun unknownDomainStaysUnidentified() {
        assertNull(AppResolver.resolve("example-random-host.invalid"))
        assertEquals("未识别应用", AppResolver.displayName("example-random-host.invalid"))
        assertEquals("—", AppResolver.packageName("example-random-host.invalid"))
    }

    @Test
    fun caseAndWhitespaceAreNormalized() {
        val hit = AppResolver.resolve("  DouYin.COM ")
        assertEquals("抖音", hit?.name)
    }
}
