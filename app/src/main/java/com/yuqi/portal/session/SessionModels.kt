package com.yuqi.portal.session

/**
 * 认证模式（1.3 起三种）：
 * - [PASSWORD] 共享密码：访客在门户输入密码即放行；
 * - [APPROVAL] 管理员审批：每台新设备都需要管理员在应用内点「允许」；
 * - [OPEN] 免认证：不做准入拦截，连上热点即可上网，只统计流量与设备（不记录访问域名）。
 */
enum class AuthMode { PASSWORD, APPROVAL, OPEN }

enum class SessionStatus { PENDING, APPROVED, REJECTED }

data class DeviceSession(
    val mac: String,
    var ip: String,
    var name: String,
    var status: SessionStatus,
    var lastSeen: Long,
    var rejectedAt: Long = 0L,
    /** 会话首次创建时间，用于设备页展示「接入时间」。 */
    var firstSeen: Long = 0L
)
