package com.yuqi.portal.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 结束标记的增量扫描：模拟「输出分多块追加」的真实情况，
 * 确保增量查找与原来的 `output.toString().indexOf(marker)` 结果一致。
 */
class ShellMarkerScanTest {

    private val marker = "__YQ_DONE_7__:"

    @Test
    fun findsMarkerInSingleChunk() {
        val buffer = StringBuilder("uid=0(root)\n__YQ_DONE_7__:0\n")
        val at = ShellSession.indexOfBuffer(buffer, marker, 0)
        assertEquals(12, at)
        val eol = ShellSession.indexOfCharBuffer(buffer, '\n', at)
        // 标记后面先跟退出码（0），再是换行
        assertEquals(at + marker.length + 1, eol)
        assertEquals("0", buffer.substring(at + marker.length, eol))
    }

    @Test
    fun findsMarkerSplitAcrossChunks() {
        val buffer = StringBuilder("dumpsys tethering\nTETHERED 1000\n")
        assertEquals(-1, ShellSession.indexOfBuffer(buffer, marker, 0))

        // 只收到标记的前半段：找不到，并且下次只需从尾部附近继续扫描
        buffer.append("__YQ_DONE_7")
        var from = 0
        assertEquals(-1, ShellSession.indexOfBuffer(buffer, marker, from))
        from = maxOf(from, buffer.length - marker.length + 1)

        // 标记补齐，但退出码与换行还没来：能找到标记，找不到行尾
        buffer.append("__:")
        val at = ShellSession.indexOfBuffer(buffer, marker, from)
        assertEquals(buffer.indexOf(marker), at)
        assertEquals(-1, ShellSession.indexOfCharBuffer(buffer, '\n', at))

        // 收到退出码与换行后即可取出结果
        buffer.append("0\n")
        assertEquals(at, ShellSession.indexOfBuffer(buffer, marker, from))
        val eol = ShellSession.indexOfCharBuffer(buffer, '\n', at)
        assertEquals("0", buffer.substring(at + marker.length, eol))
    }

    @Test
    fun searchesForwardWithoutMissingLaterMarker() {
        // 从中间位置开始查找时，后面的标记仍然能被找到（增量搜索不回退）
        val buffer = StringBuilder("a\n__YQ_DONE_7__:1\n")
        assertEquals(2, ShellSession.indexOfBuffer(buffer, marker, 2))
        assertEquals(buffer.indexOf(marker), ShellSession.indexOfBuffer(buffer, marker, 0))
    }

    @Test
    fun returnsMinusOneWhenBufferShorterThanMarker() {
        val buffer = StringBuilder("__YQ")
        assertEquals(-1, ShellSession.indexOfBuffer(buffer, marker, 0))
        assertEquals(-1, ShellSession.indexOfCharBuffer(buffer, '\n', 0))
    }
}
