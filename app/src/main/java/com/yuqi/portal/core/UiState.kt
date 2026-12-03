package com.yuqi.portal.core

import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.session.SessionStatus

data class UiState(
    val rootGranted: Boolean = false,
    val rootMessage: String = "正在检测 root 权限…",
    val hotspot: HotspotInfo? = null,
    val scanning: Boolean = true,
    val iptablesReady: Boolean = false,
    val iptablesBinary: String = "",
    val running: Boolean = false,
    val starting: Boolean = false,
    val port: Int = 8080,
    val authMode: AuthMode = AuthMode.PASSWORD,
    val hasCustomPassword: Boolean = false,
    val devices: List<DeviceSnapshot> = emptyList(),
    val onlineCount: Int = 0,
    val pendingCount: Int = 0,
    val totalUpBps: Long = 0,
    val totalDownBps: Long = 0,
    val totalUpBytes: Long = 0,
    val totalDownBytes: Long = 0,
    val upHistory: List<Long> = emptyList(),
    val downHistory: List<Long> = emptyList(),
    val logs: List<String> = emptyList(),
    val message: String? = null,
    val overrideIface: String = "",
    val overrideGateway: String = ""
) {
    val portalUrl: String get() = hotspot?.let { "http://${it.gatewayIp}:$port/portal" } ?: ""
}

data class DeviceSnapshot(
    val mac: String, val ip: String, val name: String,
    val model: String = "",
    val status: SessionStatus?, val online: Boolean,
    val upBps: Long, val downBps: Long,
    val totalUp: Long, val totalDown: Long,
    val upHistory: List<Long>, val downHistory: List<Long>
)
