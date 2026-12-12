package com.yuqi.portal.core

import androidx.compose.runtime.Immutable
import com.yuqi.portal.monitor.RecentVisit
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.session.SessionStatus

/**
 * 单一状态源。所有字段只通过 [copy] 替换，列表字段本身不再被原地修改，
 * 因此可以安全地标记为 [Immutable] —— Compose 才能跳过「参数没变」的子树。
 */
@Immutable
data class UiState(
    val rootGranted: Boolean = false,
    val rootMessage: String = "正在检测 root 权限…",
    val activationMode: ActivationMode = ActivationMode.ROOT,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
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
    /** 被查询过的不同域名数量（访问记录来源）。 */
    val dnsHosts: Int = 0,
    /** 是否记录访客访问过的域名。 */
    val activityLog: Boolean = true,
    /** 已记录的访问条数（累加次数）。 */
    val activityTotal: Int = 0,
    /** 最近访问流（最多 8 条），实时页使用。 */
    val recentVisits: List<RecentVisit> = emptyList(),
    /** 访问记录版本号：详情页据此重组，不必把全量记录塞进状态。 */
    val activityVersion: Long = 0L,
    /** 自检探测结果：门户本机 HTTP 与内置 DNS 的真实往返。 */
    val portalProbeOk: Boolean = false,
    val portalProbeMs: Int = 0,
    val dnsProbeOk: Boolean = false,
    val dnsProbeMs: Int = 0,
    /** 前台实时刷新间隔（毫秒），1.3.2 起可在安全中心调整。 */
    val sampleIntervalMs: Int = 2000,
    /** 本机当前所有站点内 IPv4（1.3.3 新增）：用于在设备列表里标出「本机 / 本设备」。 */
    val selfIps: List<String> = emptyList(),
    /** 上一次导出 HTML 的引用（content:// 或文件绝对路径），1.3.3 起用于应用内预览。 */
    val lastExportRef: String? = null,
    /** 上一次导出的位置文案（下载/域启/xxx.html），1.3.4：避免在界面里直接展示 content:// 地址。 */
    val lastExportLabel: String? = null,
    /** 本次统计的起点（启动门户或清除数据的时间），1.3.4 起用于导出页说明。 */
    val statsSince: Long = 0L,
    val lastSampleAt: Long = 0L
) {
    val portalUrl: String get() = hotspot?.let { "http://${it.gatewayIp}:$port/portal" } ?: ""
    val deviceCount: Int get() = devices.size

    /** 设备列表里属于本机的那一台（本机既开热点、又连自己的热点时会出现）。 */
    val selfDevice: DeviceSnapshot? get() = devices.firstOrNull { it.ip.isNotBlank() && it.ip in selfIps }

    /** 只有 root 模式可以改 iptables。 */
    val firewallCapable: Boolean get() = activationMode == ActivationMode.ROOT && rootGranted
}

/**
 * 1.4：忽略纯时钟字段（本轮采样时间、设备最后出现时间）后比较内容。
 *
 * 用来避免「什么都没变也写一次状态」：在线设备的 lastSeen 每轮都在变、全 0 的历史
 * 每轮都是新列表，直接比 `==` 永远不相等，结果每 2 秒都会叫醒一次界面。
 */
fun UiState.sameContentAs(other: UiState): Boolean {
    if (this === other) return true
    if (this == other) return true
    val a = copy(lastSampleAt = 0L, devices = devices.map { it.copy(lastSeen = 0L) })
    val b = other.copy(lastSampleAt = 0L, devices = other.devices.map { it.copy(lastSeen = 0L) })
    return a == b
}

/** 新设备接入 / 申请上网时的提示事件。 */
@Immutable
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

@Immutable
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

/**
 * 应用级事件：只包含需要根级处理的瞬时信息（提示条、新设备弹窗）。
 * 根布局订阅它，就不会因为每 2 秒的流量采样而整棵树重组。
 */
@Immutable
data class UiEvents(
    val message: String? = null,
    val newDevice: NewDeviceAlert? = null
)

/**
 * 设置页的专用切片：只含设置相关字段。
 * 流量、设备速率、日志等高频字段不进来，设置页在自己打开时基本不会重组。
 */
@Immutable
data class SettingsView(
    val activationMode: ActivationMode = ActivationMode.ROOT,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val shellReady: Boolean = false,
    val shellStatus: String = "未检测",
    val shizukuInstalled: Boolean = false,
    val shizukuAuthorized: Boolean = false,
    val workerCount: Int = 1,
    val workersLive: Int = 0,
    val authMode: AuthMode = AuthMode.PASSWORD,
    val hasCustomPassword: Boolean = false,
    val dnsHijack: Boolean = true,
    val dnsReady: Boolean = false,
    val dnsQueries: Long = 0L,
    val dnsHosts: Int = 0,
    val activityLog: Boolean = true,
    val activityTotal: Int = 0,
    val overrideIface: String = "",
    val overrideGateway: String = "",
    val hotspot: HotspotInfo? = null,
    val running: Boolean = false,
    val pendingCount: Int = 0,
    val iptablesReady: Boolean = false,
    val firewallInstalled: Boolean = false,
    val redirectMode: String = "none",
    val detectionSource: String = "",
    val sampleIntervalMs: Int = 2000,
    val logCount: Int = 0
)

fun UiState.toSettingsView(): SettingsView = SettingsView(
    activationMode = activationMode,
    themeMode = themeMode,
    shellReady = shellReady,
    shellStatus = shellStatus,
    shizukuInstalled = shizukuInstalled,
    shizukuAuthorized = shizukuAuthorized,
    workerCount = workerCount,
    workersLive = workersLive,
    authMode = authMode,
    hasCustomPassword = hasCustomPassword,
    dnsHijack = dnsHijack,
    dnsReady = dnsReady,
    dnsQueries = dnsQueries,
    dnsHosts = dnsHosts,
    activityLog = activityLog,
    activityTotal = activityTotal,
    overrideIface = overrideIface,
    overrideGateway = overrideGateway,
    hotspot = hotspot,
    running = running,
    pendingCount = pendingCount,
    iptablesReady = iptablesReady,
    firewallInstalled = firewallInstalled,
    redirectMode = redirectMode,
    detectionSource = detectionSource,
    sampleIntervalMs = sampleIntervalMs,
    logCount = logs.size
)

fun UiState.toEvents(): UiEvents = UiEvents(message = message, newDevice = newDevice)
