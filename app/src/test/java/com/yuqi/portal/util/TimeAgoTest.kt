package com.yuqi.portal.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 相对时间文案（1.6.1）：边界值最容易写错，这里把四条分界各自钉一遍。
 */
class TimeAgoTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `刚发生的访问显示刚刚`() {
        assertEquals("刚刚", TimeAgo.format(now, now))
        assertEquals("刚刚", TimeAgo.format(now - 1L, now))
        assertEquals("刚刚", TimeAgo.format(now - 59_999L, now))
    }

    @Test
    fun `一分钟到一小时按分钟`() {
        assertEquals("1 分钟前", TimeAgo.format(now - 60_000L, now))
        assertEquals("59 分钟前", TimeAgo.format(now - 59L * 60_000L, now))
        assertEquals("59 分钟前", TimeAgo.format(now - 3_599_999L, now))
    }

    @Test
    fun `一小时到一天按小时`() {
        assertEquals("1 小时前", TimeAgo.format(now - 3_600_000L, now))
        assertEquals("23 小时前", TimeAgo.format(now - 23L * 3_600_000L, now))
        assertEquals("23 小时前", TimeAgo.format(now - 86_399_999L, now))
    }

    @Test
    fun `超过一天落到日期时间`() {
        val at = now - 86_400_000L
        val expected = Formatters.dateTime(at)
        assertEquals(expected, TimeAgo.format(at, now))
        assertTrue("超一天后不应再出现小时文案", "小时前" !in expected)
    }

    @Test
    fun `时间戳跑到未来不显示负数`() {
        assertEquals("刚刚", TimeAgo.format(now + 5_000L, now))
        assertEquals("刚刚", TimeAgo.format(now + 86_400_000L, now))
    }
}
