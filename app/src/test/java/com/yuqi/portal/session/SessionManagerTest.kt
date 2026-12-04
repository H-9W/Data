package com.yuqi.portal.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionManagerTest {

    private class FakeSettings(private val password: String = "secret") : SessionSettings {
        val approved = LinkedHashMap<String, String>()
        val setCalls = mutableListOf<Pair<String, String>>()
        val removeCalls = mutableListOf<String>()

        override fun checkPassword(pwd: String): Boolean = pwd == password

        override fun approvedName(mac: String): String? = approved[mac]

        override fun setApproved(mac: String, name: String) {
            approved[mac] = name
            setCalls += mac to name
        }

        override fun removeApproved(mac: String) {
            approved.remove(mac)
            removeCalls += mac
        }
    }

    private val mac = "AA:BB:CC:DD:EE:FF"
    private val normalizedMac = "aa:bb:cc:dd:ee:ff"
    private val ip = "192.168.43.5"

    private val approvedCalls = mutableListOf<Triple<String, String, String>>()
    private val revokedCalls = mutableListOf<String>()

    private fun manager(settings: FakeSettings) = SessionManager(
        settings,
        onApproved = { m, i, n -> approvedCalls += Triple(m, i, n) },
        onRevoked = { revokedCalls += it }
    )

    @Test
    fun authenticate_correctPassword_approvesAndNotifies() {
        val settings = FakeSettings()
        val sut = manager(settings)

        val outcome = sut.authenticate(ip, mac, "my-phone", "secret")

        assertTrue(outcome is AuthOutcome.Ok)
        assertEquals(SessionStatus.APPROVED, (outcome as AuthOutcome.Ok).status)
        assertEquals(SessionStatus.APPROVED, sut.statusOf(mac))
        assertEquals(1, approvedCalls.size)
        assertEquals(Triple(normalizedMac, ip, "my-phone"), approvedCalls.single())
        assertEquals(1, settings.setCalls.size)
        assertEquals("my-phone", settings.approved[normalizedMac])
    }

    @Test
    fun authenticate_wrongPassword_returnsErrorWithoutNotify() {
        val settings = FakeSettings()
        val sut = manager(settings)

        val outcome = sut.authenticate(ip, mac, "my-phone", "wrong")

        assertEquals(AuthOutcome.Err("密码错误"), outcome)
        assertTrue(approvedCalls.isEmpty())
        assertTrue(settings.setCalls.isEmpty())
        assertEquals(null, sut.statusOf(mac))
    }

    @Test
    fun requestAccess_entersPending() {
        val sut = manager(FakeSettings())

        val outcome = sut.requestAccess(ip, mac, "my-phone")

        assertEquals(AuthOutcome.Ok(SessionStatus.PENDING, "等待管理员审批…"), outcome)
        assertEquals(SessionStatus.PENDING, sut.statusOf(mac))
        assertEquals(1, sut.pendingCount())
    }

    @Test
    fun approve_marksApprovedAndPersists() {
        val settings = FakeSettings()
        val sut = manager(settings)
        sut.requestAccess(ip, mac, "my-phone")

        val ok = sut.approve(mac)

        assertTrue(ok)
        assertEquals(SessionStatus.APPROVED, sut.statusOf(mac))
        assertEquals(1, settings.setCalls.size)
        assertEquals(normalizedMac to "my-phone", settings.setCalls.single())
        assertEquals(Triple(normalizedMac, ip, "my-phone"), approvedCalls.single())
    }

    @Test
    fun reject_thenImmediateRequestAccess_isRejectedInCooldown() {
        val sut = manager(FakeSettings())
        sut.requestAccess(ip, mac, "my-phone")

        assertTrue(sut.reject(mac))
        val outcome = sut.requestAccess(ip, mac, "my-phone")

        assertEquals(AuthOutcome.Err("申请已被拒绝，请 60 秒后再试"), outcome)
        assertEquals(SessionStatus.REJECTED, sut.statusOf(mac))
    }

    @Test
    fun disconnect_resetsToPendingAndRevokes() {
        val settings = FakeSettings()
        val sut = manager(settings)
        sut.authenticate(ip, mac, "my-phone", "secret")

        sut.disconnect(mac)

        assertEquals(SessionStatus.PENDING, sut.statusOf(mac))
        assertEquals(listOf(ip), revokedCalls)
        assertEquals(listOf(normalizedMac), settings.removeCalls)
    }

    @Test
    fun remove_dropsSessionAndRevokesApproval() {
        val settings = FakeSettings()
        val sut = manager(settings)
        sut.authenticate(ip, mac, "my-phone", "secret")

        val removedIp = sut.remove(mac)

        assertEquals(ip, removedIp)
        assertEquals(null, sut.statusOf(mac))
        assertEquals(null, settings.approved[normalizedMac])
        assertEquals(listOf(ip), revokedCalls)
    }

    @Test
    fun remove_returnsNullForUnknownDevice() {
        val sut = manager(FakeSettings())

        assertEquals(null, sut.remove(mac))
    }

    @Test
    fun macResolvedLater_migratesIpSessionAndKeepsApproval() {
        val settings = FakeSettings()
        val sut = manager(settings)

        // MAC 还没解析出来时，先以 ip:<ip> 作为临时键完成认证
        sut.authenticate(ip, "ip:$ip", "my-phone", "secret")
        assertEquals(SessionStatus.APPROVED, sut.statusOf("ip:$ip"))

        // 后续采样拿到 MAC，同一 IP 的会话应迁移到 MAC 键且保持已放行
        sut.ensureSession(mac, ip, "my-phone")

        assertEquals(SessionStatus.APPROVED, sut.statusOf(mac))
        assertEquals(null, sut.statusOf("ip:$ip"))
        assertEquals(1, sut.all().size)
        assertEquals("my-phone", settings.approved[normalizedMac])
        assertEquals(null, settings.approved["ip:$ip"])
    }
}
