package com.yuqi.portal.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证「按页切片」的投影只跟踪自己关心的字段。
 *
 * 这是 1.2 掉帧修复的基础：如果流量/日志写入也会改变设置页切片，
 * 设置页仍会每 2 秒重组一次，切片就失去意义。
 */
class UiStateProjectionTest {

    private fun baseState() = UiState(
        hotspot = HotspotInfo("ap0", "192.168.43.1"),
        running = true,
        onlineCount = 2,
        workerCount = 2,
        workersLive = 2,
        shellReady = true,
        authMode = com.yuqi.portal.session.AuthMode.PASSWORD
    )

    @Test
    fun settingsViewIgnoresTrafficAndTime() {
        val a = baseState()
        val b = a.copy(
            totalDownBps = 8_192_000,
            totalUpBps = 1_024_000,
            downHistory = List(60) { it.toLong() },
            upHistory = List(60) { it.toLong() },
            lastSampleAt = 123_456_789L,
            onlineCount = 9
        )
        assertEquals(a.toSettingsView(), b.toSettingsView())
    }

    @Test
    fun settingsViewTracksSettingsFields() {
        val a = baseState()
        assertNotEquals(a.toSettingsView(), a.copy(workerCount = 4).toSettingsView())
        assertNotEquals(a.toSettingsView(), a.copy(authMode = com.yuqi.portal.session.AuthMode.APPROVAL).toSettingsView())
        assertNotEquals(a.toSettingsView(), a.copy(dnsReady = true).toSettingsView())
        assertNotEquals(a.toSettingsView(), a.copy(overrideIface = "wlan1").toSettingsView())
    }

    @Test
    fun settingsViewTracksLogCountOnly() {
        val a = baseState()
        assertEquals(0, a.toSettingsView().logCount)
        assertEquals(2, a.copy(logs = listOf("a", "b")).toSettingsView().logCount)
    }

    @Test
    fun eventsIgnoreSampling() {
        val a = baseState()
        val b = a.copy(totalDownBps = 42, devices = emptyList(), lastSampleAt = 99L)
        assertEquals(a.toEvents(), b.toEvents())
        assertNotEquals(a.toEvents(), a.copy(message = "检测完成").toEvents())
    }

    @Test
    fun deviceSnapshotEqualityEnablesSkipping() {
        val device = DeviceSnapshot(
            mac = "aa:bb:cc:dd:ee:ff",
            ip = "192.168.43.23",
            name = "小明",
            model = "iPhone",
            status = com.yuqi.portal.session.SessionStatus.APPROVED,
            online = true,
            upBps = 10,
            downBps = 20,
            totalUp = 1,
            totalDown = 2,
            upHistory = List(3) { 0L },
            downHistory = List(3) { 0L }
        )
        // 值相同的新实例必须相等，卡片才能被 Compose 跳过
        assertEquals(device, device.copy())
        assertNotEquals(device, device.copy(downBps = 21))
    }

    @Test
    fun sameContentIgnoresSampleClock() {
        val device = DeviceSnapshot(
            mac = "aa:bb:cc:dd:ee:ff",
            ip = "192.168.43.23",
            name = "小明",
            status = com.yuqi.portal.session.SessionStatus.APPROVED,
            online = true,
            upBps = 0,
            downBps = 0,
            totalUp = 0,
            totalDown = 0,
            upHistory = List(60) { 0L },
            downHistory = List(60) { 0L },
            lastSeen = 1_000L
        )
        val a = baseState().copy(devices = listOf(device), lastSampleAt = 1_000L)
        // 只有采样时间和「最后出现时间」前进，速率 / 流量 / 在线状态都没变
        val b = a.copy(
            lastSampleAt = 3_000L,
            devices = listOf(device.copy(lastSeen = 3_000L, upHistory = List(60) { 0L }))
        )
        assertTrue(a.sameContentAs(b))
        // 真的变了就不能跳过
        assertFalse(a.sameContentAs(b.copy(totalDownBps = 4_096)))
        assertFalse(a.sameContentAs(b.copy(devices = listOf(device.copy(online = false)))))
        assertFalse(a.sameContentAs(b.copy(running = false)))
    }
}
