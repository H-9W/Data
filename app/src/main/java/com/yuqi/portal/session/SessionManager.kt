package com.yuqi.portal.session

import java.util.Locale

sealed class AuthOutcome {
    data class Ok(val status: SessionStatus, val message: String = "") : AuthOutcome()
    data class Err(val message: String) : AuthOutcome()
}

interface SessionSettings {
    val authMode: AuthMode
    fun checkPassword(pwd: String): Boolean
    fun approvedName(mac: String): String?
    fun setApproved(mac: String, name: String)
    fun removeApproved(mac: String)
}

/**
 * 会话以 MAC 为主键，无法解析 MAC 时使用 "ip:<ip>"。
 */
class SessionManager(
    private val settings: SessionSettings,
    private val onApproved: (mac: String, ip: String, name: String) -> Unit,
    private val onRevoked: (ip: String) -> Unit
) {

    private val sessions = LinkedHashMap<String, DeviceSession>()
    private val generatedName = Regex("^设备-.*")

    @Synchronized
    fun authenticate(ip: String, mac: String, name: String, password: String): AuthOutcome {
        if (!settings.checkPassword(password)) return AuthOutcome.Err("密码错误")
        val session = ensureSessionLocked(mac, ip, name)
        session.status = SessionStatus.APPROVED
        session.rejectedAt = 0L
        session.lastSeen = System.currentTimeMillis()
        val displayName = session.name.ifBlank { name.ifBlank { "访客" } }
        settings.setApproved(session.mac, displayName)
        onApproved(session.mac, session.ip, session.name)
        // 密码模式下登录即放行：同一 IP 下若还留有按 MAC 建键的待审批会话
        // （登录时 MAC 缓存还没就绪，用了 "ip:xxx" 临时键），一并置为已放行，
        // 否则管理端会继续把该设备列在「待确认」里，要求管理员再点一次。
        approveSessionsByIpLocked(ip, displayName)
        return AuthOutcome.Ok(SessionStatus.APPROVED, "已通过验证，可以上网了")
    }

    @Synchronized
    fun requestAccess(ip: String, mac: String, name: String): AuthOutcome {
        val session = ensureSessionLocked(mac, ip, name)
        val now = System.currentTimeMillis()
        // 免认证模式：门户只用来展示信息，访客不需要密码/审批，直接标记放行
        if (settings.authMode == AuthMode.OPEN) {
            session.status = SessionStatus.APPROVED
            session.rejectedAt = 0L
            session.lastSeen = now
            return AuthOutcome.Ok(SessionStatus.APPROVED, "免认证模式，可以直接上网")
        }
        if (session.status == SessionStatus.APPROVED) {
            session.lastSeen = now
            return AuthOutcome.Ok(SessionStatus.APPROVED, "已通过验证，可以上网了")
        }
        if (session.status == SessionStatus.REJECTED && now - session.rejectedAt < REJECT_COOLDOWN_MS) {
            return AuthOutcome.Err("申请已被拒绝，请 60 秒后再试")
        }
        session.status = SessionStatus.PENDING
        session.rejectedAt = 0L
        session.lastSeen = now
        if (name.isNotBlank()) session.name = name
        return AuthOutcome.Ok(SessionStatus.PENDING, "等待管理员审批…")
    }

    /** 当前已放行的 IP 集合：DNS 转发判定用（放行设备要真实解析，只记录域名）。 */
    @Synchronized
    fun approvedIps(): Set<String> = sessions.values
        .asSequence()
        .filter { it.status == SessionStatus.APPROVED && it.ip.isNotBlank() }
        .map { it.ip }
        .toSet()

    @Synchronized
    fun approve(mac: String): Boolean {
        val session = sessions[key(mac)] ?: return false
        session.status = SessionStatus.APPROVED
        session.rejectedAt = 0L
        settings.setApproved(session.mac, session.name.ifBlank { "访客" })
        onApproved(session.mac, session.ip, session.name)
        return true
    }

    /**
     * 免认证模式：每轮采样把在线设备标成已放行，只更新状态与在线时间，
     * 不写授权名单、也不触发防火墙放行（该模式根本不安装拦截规则）。
     */
    @Synchronized
    fun markOpen(mac: String, ip: String, name: String) {
        val session = ensureSessionLocked(mac, ip, name)
        if (session.status != SessionStatus.APPROVED) session.status = SessionStatus.APPROVED
        if (ip.isNotBlank()) session.ip = ip
        session.lastSeen = System.currentTimeMillis()
    }

    @Synchronized
    fun reject(mac: String): Boolean {
        val session = sessions[key(mac)] ?: return false
        val wasApproved = session.status == SessionStatus.APPROVED
        session.status = SessionStatus.REJECTED
        session.rejectedAt = System.currentTimeMillis()
        settings.removeApproved(session.mac)
        if (wasApproved) onRevoked(session.ip)
        return true
    }

    @Synchronized
    fun disconnect(mac: String) {
        val session = sessions[key(mac)] ?: return
        session.status = SessionStatus.PENDING
        session.rejectedAt = 0L
        settings.removeApproved(session.mac)
        onRevoked(session.ip)
    }

    /**
     * 彻底移除一条设备记录：断开授权、删除持久化的放行记录，并从内存会话中删除。
     * 返回该设备最后一次使用的 IP，供调用方撤销防火墙规则与隐藏列表项。
     */
    @Synchronized
    fun remove(mac: String): String? {
        val session = sessions.remove(key(mac)) ?: return null
        settings.removeApproved(session.mac)
        if (session.status == SessionStatus.APPROVED) onRevoked(session.ip)
        return session.ip
    }

    /** 移除指定 IP 的所有会话（用于清理无法解析 MAC 的遗留记录）。 */
    @Synchronized
    fun removeByIp(ip: String): List<String> {
        if (ip.isBlank()) return emptyList()
        val removed = sessions.values.filter { it.ip == ip }.map { it.mac }
        for (mac in removed) remove(mac)
        return removed
    }

    @Synchronized
    fun statusOf(mac: String): SessionStatus? {
        val key = key(mac)
        sessions[key]?.let { return it.status }
        return if (settings.approvedName(key) != null) SessionStatus.APPROVED else null
    }

    @Synchronized
    fun statusForIp(ip: String): SessionStatus? =
        sessions.values.firstOrNull { it.ip == ip }?.status

    @Synchronized
    fun isApproved(mac: String): Boolean = statusOf(mac) == SessionStatus.APPROVED

    @Synchronized
    fun pendingCount(): Int =
        // 共享密码模式下没有「待管理员确认」这个概念：访客自己输入密码即可上网，
        // 未经认证的设备只能算「待登录」，不能进入待审批队列。
        if (settings.authMode == AuthMode.PASSWORD) 0
        else sessions.values.count { it.status == SessionStatus.PENDING }

    @Synchronized
    fun all(): List<DeviceSession> =
        sessions.values.sortedByDescending { it.lastSeen }.map { it.copy() }

    @Synchronized
    fun noteSeen(mac: String, ip: String, name: String?) {
        val session = ensureSessionLocked(mac, ip, name.orEmpty())
        session.lastSeen = System.currentTimeMillis()
        session.ip = ip
        if (!name.isNullOrBlank() && !generatedName.matches(name)) session.name = name
    }

    @Synchronized
    fun ensureSession(mac: String, ip: String, name: String): DeviceSession =
        ensureSessionLocked(mac, ip, name)

    private fun ensureSessionLocked(mac: String, ip: String, name: String): DeviceSession {
        val key = keyOf(mac, ip)
        // MAC 解析成功后将旧的 "ip:<ip>" 会话迁移过来，避免同一设备出现两条记录
        if (key != "ip:$ip") {
            val legacy = sessions.remove("ip:$ip")
            if (legacy != null && sessions[key] == null) {
                sessions[key] = legacy.copy(mac = key, ip = ip)
            }
            // 不管 MAC 键上是否已有会话，都把「ip:<ip>」键下保存过的放行转过来，
            // 否则会出现「访客已用密码登录，管理端仍显示待确认」。
            val legacyApproved = settings.approvedName("ip:$ip")
                ?: legacy?.takeIf { it.status == SessionStatus.APPROVED }?.name
            if (legacyApproved != null) {
                settings.setApproved(key, legacyApproved)
                settings.removeApproved("ip:$ip")
                sessions[key]?.status = SessionStatus.APPROVED
                if (sessions[key]?.name.isNullOrBlank()) sessions[key]?.name = legacyApproved
            }
        }
        // 同一 IP 上已有放行会话时，新建的 MAC 会话直接继承放行状态
        val approvedByIp = sessions.values.firstOrNull {
            it.ip == ip && it.status == SessionStatus.APPROVED
        }
        var session = sessions[key]
        if (session == null) {
            val persisted = settings.approvedName(key)
                ?: settings.approvedName(ip)
                ?: approvedByIp?.name
            val now = System.currentTimeMillis()
            session = DeviceSession(
                mac = key,
                ip = ip,
                name = persisted.orEmpty(),
                status = if (persisted != null) SessionStatus.APPROVED else SessionStatus.PENDING,
                lastSeen = now,
                firstSeen = now
            )
            sessions[key] = session
        } else {
            session.ip = ip
            if (session.firstSeen <= 0L) session.firstSeen = System.currentTimeMillis()
        }
        if (name.isNotBlank() && !generatedName.matches(name)) {
            session.name = name
        } else if (session.name.isBlank()) {
            session.name = name
        }
        return session
    }

    /** 把同一 IP 下的所有会话（含按 MAC 建键、仍待审批的那条）全部置为已放行。 */
    private fun approveSessionsByIpLocked(ip: String, name: String) {
        if (ip.isBlank()) return
        val duplicated = sessions.values.filter { it.ip == ip && it.status != SessionStatus.APPROVED }
        for (item in duplicated) {
            item.status = SessionStatus.APPROVED
            item.rejectedAt = 0L
            item.lastSeen = System.currentTimeMillis()
            if (item.name.isBlank()) item.name = name
            settings.setApproved(item.mac, item.name)
            onApproved(item.mac, item.ip, item.name)
        }
    }

    private fun key(mac: String): String = mac.trim().lowercase(Locale.US)

    private fun keyOf(mac: String, ip: String): String {
        val normalized = mac.trim().lowercase(Locale.US)
        return normalized.ifEmpty { "ip:$ip" }
    }

    companion object {
        private const val REJECT_COOLDOWN_MS = 60_000L
    }
}
