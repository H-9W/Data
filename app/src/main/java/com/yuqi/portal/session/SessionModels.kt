package com.yuqi.portal.session

enum class AuthMode { PASSWORD, APPROVAL }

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
