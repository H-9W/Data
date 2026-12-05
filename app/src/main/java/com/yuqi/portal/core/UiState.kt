package com.yuqi.portal.core

import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.session.SessionStatus

data class UiState(
    val rootGranted: Boolean = false,
    val rootMessage: String = "正在检测 root 权限…",
    val activationMode: ActivationMode = ActivationMode.ROOT,
    val workerCount: Int = 1,
    val workersLive: Int = 0,
    val shellReady: Boolean = false,
    val shellStatus: String = "未检测",
    val shizukuInstalled: Boolean = false,
    val shizukuAuthorized: Boolean = false,
    val newDevice: NewDeviceAlert? = null,
    val hotspot: HotspotInfo? = null,
    val scanning: Boolean = true,
    val iptablesReady: Boolean = false,
    val iptablesBinary: String = "",
    val running: Boolean = false,
    val starting: Boolean = false,
    val port: Int = 8080,
    val authMode: AuthMode = AuthMode.PASSWORD,
    val hasCustomPassword: Boolean = false,
    val dnsHijack: Boolean = true,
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
    val overrideGateway: String = "",
    val detectionSource: String = "",
    val detectionCandidates: List<String> = emptyList(),
    val portalListening: Boolean = false,
    val firewallInstalled: Boolean = false,
    val redirectMode: String = "none",
    val dnsReady: Boolean = false,
    val dnsQueries: Long = 0L,
    val lastSampleAt: Long = 0L
) {
    val portalUrl: String get() = hotspot?.let { "http://${it.gatewayIp}:$port/portal" } ?: ""
    val deviceCount: Int get() = devices.size
    /** 只有 root 模式可以改 iptables。 */
    val firewallCapable: Boolean get() = activationMode == ActivationMode.ROOT && rootGranted
}

/** 新设备接入 / 申请上网时的提示事件。 */
data class NewDeviceAlert(
    val mac: String,
    val ip: String,
    val name: String,
    val model: String,
    val at: Long = System.currentTimeMillis(),
    val needsApproval: Boolean = true
) {
    val title: String get() = if (needsApproval) "新设备申请上网" else "新设备已接入"
    val summary: String get() = listOf(name, model).filter { it.isNotBlank() }.joinToString(" · ")
}

data class DeviceSnapshot(
    val mac: String,
    val ip: String,
    val name: String,
    val model: String = "",
    val status: SessionStatus?,
    val online: Boolean,
    val upBps: Long,
    val downBps: Long,
    val totalUp: Long,
    val totalDown: Long,
    val upHistory: List<Long>,
    val downHistory: List<Long>,
    /** 首次在本热点被发现的时间。 */
    val firstSeen: Long = 0L,
    /** 本次连续在线开始的时间。 */
    val onlineSince: Long = 0L,
    /** 最后一次在线的时间。 */
    val lastSeen: Long = 0L
)
