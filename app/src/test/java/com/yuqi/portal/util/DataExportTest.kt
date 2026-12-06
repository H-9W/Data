package com.yuqi.portal.util

import com.yuqi.portal.core.DeviceSnapshot
import com.yuqi.portal.core.UiState
import com.yuqi.portal.monitor.ActivityEntry
import com.yuqi.portal.session.SessionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataExportTest {

    @Test
    fun reportEscapesGuestControlledText() {
        val device = DeviceSnapshot(
            mac = "AA:BB:CC:DD:EE:FF",
            ip = "192.168.43.10",
            name = "<script>alert(1)</script>",
            model = "Test & Model",
            status = SessionStatus.APPROVED,
            online = true,
            upBps = 0,
            downBps = 0,
            totalUp = 1024,
            totalDown = 2048,
            upHistory = emptyList(),
            downHistory = emptyList(),
            firstSeen = 1_700_000_000_000,
            onlineSince = 1_700_000_000_000,
            lastSeen = 1_700_000_100_000
        )
        val entries = listOf(ActivityEntry("<b>evil.example</b>", 3, 1_700_000_000_000, 1_700_000_100_000))
        val html = DataExport.buildHtml(UiState(devices = listOf(device), activityTotal = 3)) { entries }

        assertTrue(html.contains("<!DOCTYPE html>"))
        assertTrue(html.contains("域启热点门户"))
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("&lt;b&gt;evil.example&lt;/b&gt;"))
    }

    @Test
    fun emptyStateStillProducesStandalonePage() {
        val html = DataExport.buildHtml(UiState(activityLog = false)) { emptyList() }
        assertTrue(html.contains("当前没有设备记录"))
        assertTrue(html.contains("未上传到任何服务器"))
    }

    @Test
    fun reportMarksHostDeviceAndStatsStart() {
        val host = DeviceSnapshot(
            mac = "11:22:33:44:55:66",
            ip = "192.168.43.5",
            name = "本机",
            model = "peridot",
            status = SessionStatus.APPROVED,
            online = true,
            upBps = 0,
            downBps = 0,
            totalUp = 0,
            totalDown = 0,
            upHistory = emptyList(),
            downHistory = emptyList(),
            firstSeen = 1_700_000_000_000,
            onlineSince = 1_700_000_000_000,
            lastSeen = 1_700_000_100_000
        )
        val guest = host.copy(mac = "AA:BB:CC:DD:EE:FF", ip = "192.168.43.20", name = "访客手机")
        val html = DataExport.buildHtml(
            UiState(
                devices = listOf(host, guest),
                onlineCount = 2,
                selfIps = listOf("192.168.43.5"),
                statsSince = 1_700_000_000_000L
            )
        ) { emptyList() }

        // 本机只标一次，访客设备不会误标
        assertEquals(1, Regex("<span class=\"pill host\">本机</span>").findAll(html).count())
        assertTrue(html.contains("统计起点"))
        assertTrue(html.contains("访客手机"))
    }
}
