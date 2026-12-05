package com.yuqi.portal.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun bytesKeepsOneDecimalAboveKb() {
        assertEquals("0 B", Formatters.bytes(0))
        assertEquals("1023 B", Formatters.bytes(1023))
        assertEquals("1.0 KB", Formatters.bytes(1024))
        assertEquals("1.5 KB", Formatters.bytes(1536))
        assertEquals("2.0 MB", Formatters.bytes(2L * 1024 * 1024))
        assertEquals("1.0 GB", Formatters.bytes(1024L * 1024 * 1024))
    }

    @Test
    fun negativeClampsToZero() {
        assertEquals("0 B", Formatters.bytes(-1))
    }

    @Test
    fun rateAppendsPerSecond() {
        assertEquals("1.0 KB/s", Formatters.rate(1024))
        assertEquals("0 B/s", Formatters.rate(0))
    }

    @Test
    fun durationBuckets() {
        assertEquals("不足 1 分钟", Formatters.duration(30_000))
        assertEquals("2 分钟", Formatters.duration(2 * 60_000L))
        assertEquals("1 小时", Formatters.duration(3_600_000L))
        assertEquals("1 小时 5 分", Formatters.duration(3_900_000L))
        assertEquals("1 天", Formatters.duration(86_400_000L))
    }

    @Test
    fun macMasked() {
        assertEquals("aa:bb…", Formatters.maskMac("aa:bb:cc:dd:ee:ff"))
        assertEquals("abc", Formatters.maskMac("abc"))
    }
}
