package com.yuqi.portal.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuqi.portal.BuildConfig
import com.yuqi.portal.core.ActivationMode
import com.yuqi.portal.core.UiState
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.ui.components.GitHubMark
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.statusColors

private const val GITHUB_URL = "https://github.com/H-9W/Data"
private const val GITHUB_REPO = "H-9W/Data"

/** 打开 Shizuku 本体，方便用户启动服务后回来授权。 */
private fun openShizuku(context: android.content.Context) {
    val intent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
    if (intent == null) {
        Toast.makeText(context, "未检测到 Shizuku 应用，请先安装并启动 Shizuku", Toast.LENGTH_SHORT).show()
    } else {
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, "无法打开 Shizuku", Toast.LENGTH_SHORT).show() }
    }
}

private enum class LogFilter(val label: String) {
    ALL("全部"), WARN("异常"), NORMAL("常规")
}

@Composable
fun SettingsScreen(
    state: UiState,
    onAuthMode: (AuthMode) -> Unit,
    onSetPassword: (String) -> Boolean,
    onSaveOverrides: (String?, String?) -> Unit,
    onAutoDetect: () -> Unit,
    onDnsHijack: (Boolean) -> Unit,
    onClearApprovals: () -> Unit,
    onStopPortal: () -> Unit,
    onRebuildRules: () -> Unit,
    onResetTraffic: () -> Unit,
    onClearLogs: () -> Unit,
    onActivationMode: (ActivationMode) -> Unit,
    onShizukuPermission: () -> Unit,
    onRefreshShell: () -> Unit,
    onMultiCore: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = statusColors()
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var showPasswordDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showStopConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var logFilter by remember { mutableStateOf(LogFilter.ALL) }

    var ifaceText by remember { mutableStateOf(state.overrideIface) }
    var gatewayText by remember { mutableStateOf(state.overrideGateway) }
    LaunchedEffect(state.overrideIface) { ifaceText = state.overrideIface }
    LaunchedEffect(state.overrideGateway) { gatewayText = state.overrideGateway }

    fun openRepo() {
        runCatching { uriHandler.openUri(GITHUB_URL) }
            .onFailure { Toast.makeText(context, "没有可用的浏览器打开链接", Toast.LENGTH_SHORT).show() }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "域启热点门户",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "热点认证门户 · 设备管理与访问控制",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(label = "v${BuildConfig.VERSION_NAME}", color = colors.ok)
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "本次更新",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                UpdateLine("新增「多核运行」：可选 2–4 核，多个常驻 root 会话并行采集与放行")
                UpdateLine("修复访客登录要等一两秒才通：采样读 dumpsys 时不再阻塞门户登录与放行")
                UpdateLine("多核下邻居表 / dumpsys tethering / DHCP 租约拆成三条命令同时读，采集不再排队")
                UpdateLine("iptables 流量计数与热点状态并行读取；读计数不再占用放行锁")
                UpdateLine("部分 ROM 限制 su 并发时自动按实际可用会话数降级，不再卡在一次性 su 兜底")
                UpdateLine("回到应用前台立即刷新一次，不用空等下一轮轮询；密码模式登录即放行保持不变")
            }
        }

        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "激活方式",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    StatusPill(
                        label = state.activationMode.label,
                        color = if (state.shellReady) colors.ok else colors.warn
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.activationMode == ActivationMode.ROOT,
                        onClick = { onActivationMode(ActivationMode.ROOT) },
                        label = { Text("Root") }
                    )
                    FilterChip(
                        selected = state.activationMode == ActivationMode.SHIZUKU,
                        onClick = { onActivationMode(ActivationMode.SHIZUKU) },
                        label = { Text("Shizuku") }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = state.shellStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (state.activationMode == ActivationMode.ROOT) {
                        "Root：可改写 iptables，自动弹窗、准入拦截与流量统计完整可用。"
                    } else {
                        "Shizuku：以 shell 身份读取热点与设备，无需 root；" +
                            "iptables 写入需要 root，因此该模式下不做准入拦截（门户与设备列表照常）。"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRefreshShell) { Text("重新连接") }
                    if (state.activationMode == ActivationMode.SHIZUKU &&
                        !state.shizukuAuthorized
                    ) {
                        Button(onClick = onShizukuPermission) { Text("申请授权") }
                    }
                }
                if (state.activationMode == ActivationMode.SHIZUKU) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(onClick = { openShizuku(context) }) {
                        Text("打开 Shizuku（先确认服务已启动）")
                    }
                }
            }
        }

        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "多核运行",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    StatusPill(
                        label = if (state.workerCount <= 1) "单核" else "${state.workerCount} 核",
                        color = if (state.workerCount > 1 && state.workersLive > 1) colors.ok else colors.neutral
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MultiCoreOption("关闭", state.workerCount <= 1) { onMultiCore(1) }
                    MultiCoreOption("2 核", state.workerCount == 2) { onMultiCore(2) }
                    MultiCoreOption("3 核", state.workerCount == 3) { onMultiCore(3) }
                    MultiCoreOption("4 核", state.workerCount == 4) { onMultiCore(4) }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        state.activationMode != ActivationMode.ROOT ->
                            "当前是 Shizuku 方式，只有共享用户服务一个进程，多核设置暂不生效；切到 Root 后自动启用。"
                        state.workerCount > 1 && state.workersLive < state.workerCount ->
                            "当前 ROM 只允许 ${state.workersLive} 个 su 会话，已自动按实际数量运行；" +
                                "需要更高并行度请检查 Magisk / KernelSU 的并发限制。"
                        else ->
                            "已建立 ${state.workersLive} 个常驻 root 会话：设备发现、流量计数与放行分到不同会话并发执行，" +
                                "采集不再互相排队，轮询更稳、更少卡顿。"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "说明：多核加速的是本机的采集与放行链路，能消除应用自身造成的排队与卡顿；" +
                        "热点本身的链路带宽由手机无线硬件与驱动决定，不会被进程数量倍乘。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "开源地址",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "欢迎 Star",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
                        .clickable { openRepo() }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .clickable { openRepo() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = GitHubMark,
                            contentDescription = "打开 GitHub 仓库",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = GITHUB_REPO,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = GITHUB_URL,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = com.yuqi.portal.ui.components.ExternalLinkMark,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "源码、版本记录与最新安装包都发布在仓库的 Releases 中，点击图标即可跳转。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SectionCard {
                Text(
                    text = "认证模式",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = state.authMode == AuthMode.PASSWORD,
                        onClick = { onAuthMode(AuthMode.PASSWORD) },
                        label = { Text("共享密码") }
                    )
                    FilterChip(
                        selected = state.authMode == AuthMode.APPROVAL,
                        onClick = { onAuthMode(AuthMode.APPROVAL) },
                        label = { Text("管理员审批") }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (state.authMode == AuthMode.PASSWORD) {
                        "访客输入统一密码即可上网，昵称可自行填写，管理员在设备页看到「昵称 · 机型」。"
                    } else {
                        "访客提交昵称后进入待审批，需在设备页放行后才可上网。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DNS 引导（推荐）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "未认证设备的 DNS 指向本机。热点没有上游网络时，系统仍能完成门户探测并弹出认证页。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = state.dnsHijack,
                        onCheckedChange = onDnsHijack
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        !state.dnsHijack -> "已关闭：弱网环境下访客可能收不到「登录网络」提示，需要手动打开门户地址。"
                        state.dnsReady -> "运行中：已应答 ${state.dnsQueries} 次查询，AAAA / HTTPS 返回空应答强制走 IPv4；" +
                            "已放行设备的 DNS 会自动绕过引导，不影响正常上网。"
                        else -> "门户启动后自动生效；显示未运行时请检查端口 15353 是否被占用。"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "上网密码",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (state.hasCustomPassword) {
                                "已设置自定义密码"
                            } else {
                                "默认密码 12345678（尚未修改）"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showPasswordDialog = true },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(text = "修改")
                    }
                }
            }
        }

        item {
            SectionCard {
                Text(
                    text = "热点接口 / 网关覆盖",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "默认自动检测，识别异常时可手动指定。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = ifaceText,
                    onValueChange = { ifaceText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("接口名，如 ap0") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = gatewayText,
                    onValueChange = { gatewayText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("网关 IP，如 192.168.43.1") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            onSaveOverrides(
                                ifaceText.trim().ifBlank { null },
                                gatewayText.trim().ifBlank { null }
                            )
                        },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(text = "保存覆盖")
                    }
                    OutlinedButton(
                        onClick = {
                            ifaceText = ""
                            gatewayText = ""
                            onAutoDetect()
                        },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(text = "自动检测")
                    }
                }
            }
        }

        item {
            SectionCard {
                Text(
                    text = "维护操作",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "以下操作都只影响本机门户，不会修改系统网络设置。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                MaintenanceRow(
                    title = "重建准入规则",
                    desc = "80 端口劫持失效、规则被系统清理时使用",
                    action = "重建",
                    actionColor = MaterialTheme.colorScheme.primary,
                    enabled = state.running,
                    onAction = onRebuildRules
                )
                MaintenanceRow(
                    title = "重置流量统计",
                    desc = "清空设备缓存与速率曲线，保留授权记录",
                    action = "重置",
                    actionColor = colors.warn,
                    enabled = true,
                    onAction = { showResetConfirm = true }
                )
                MaintenanceRow(
                    title = "清空所有授权",
                    desc = "断开全部已放行设备，访客需重新认证",
                    action = "清空",
                    actionColor = colors.danger,
                    enabled = true,
                    onAction = { showClearConfirm = true }
                )
                MaintenanceRow(
                    title = "停止门户并恢复网络",
                    desc = "关闭 HTTP 门户并卸载 iptables 规则",
                    action = "停止",
                    actionColor = colors.warn,
                    enabled = true,
                    onAction = { showStopConfirm = true }
                )
            }
        }

        item {
            SectionCard {
                Text(
                    text = "使用说明",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(10.dp))
                UsageHeading("快速开始")
                UsageStep("1", "选择激活方式：Root（Magisk / KernelSU 授权一次）或 Shizuku（安装并启动 Shizuku 后点「申请授权」）。")
                UsageStep("2", "打开系统「个人热点」，等待仪表盘显示热点接口与网关。")
                UsageStep("3", "回到仪表盘点击「启动门户」，看到「门户运行中」即表示就绪。")
                UsageStep("4", "把门户地址或热点名告诉访客，对方连接后会自动弹出认证页。")
                Spacer(modifier = Modifier.height(10.dp))
                UsageHeading("访客连不上 / 不弹认证页")
                UsageBullet("确认仪表盘「门户自检」中的热点、HTTP 门户、80 端口劫持、准入规则全部为绿。")
                UsageBullet("让对方关闭「私有 DNS」与 VPN，再断开重连热点。")
                UsageBullet("仍然不弹窗时，让对方在浏览器手动打开仪表盘上的门户地址。")
                UsageBullet("提示「无法连接该网络」多为上游本身没有网络，先确认本机可以正常上网。")
                Spacer(modifier = Modifier.height(10.dp))
                UsageHeading("注意事项")
                UsageBullet("无 root 时门户仍可访问，但自动弹窗、准入拦截与流量统计会受限；Shizuku 只能补足「读设备」，改不了 iptables。")
                UsageBullet("系统清理后台会导致门户停止，建议在电池设置中允许本应用后台运行。")
                UsageBullet("iPhone / iPad 只能识别到设备族，Android 会显示原厂机型名称。")
            }
        }

        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "运行日志",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${state.logs.size} 条",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    StatusPill(
                        label = if (state.running) "运行中" else "已停止",
                        color = if (state.running) colors.ok else colors.neutral
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LogFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = logFilter == filter,
                            onClick = { logFilter = filter },
                            label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                val filtered = remember(state.logs, logFilter) {
                    when (logFilter) {
                        LogFilter.ALL -> state.logs
                        LogFilter.WARN -> state.logs.filter { isWarnLine(it) }
                        LogFilter.NORMAL -> state.logs.filter { !isWarnLine(it) }
                    }
                }
                if (filtered.isEmpty()) {
                    Text(
                        text = if (state.logs.isEmpty()) "暂无日志" else "当前筛选下没有日志",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val scrollState = rememberScrollState()
                    LaunchedEffect(filtered.size) {
                        scrollState.animateScrollTo(scrollState.maxValue)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 240.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .verticalScroll(scrollState)
                    ) {
                        Column {
                            filtered.takeLast(120).forEach { line ->
                                Text(
                                    text = line,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    color = if (isWarnLine(line)) {
                                        colors.danger
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (state.logs.isEmpty()) return@OutlinedButton
                            clipboard.setText(AnnotatedString(state.logs.joinToString("\n")))
                            Toast.makeText(context, "日志已复制", Toast.LENGTH_SHORT).show()
                        },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(text = "复制全部", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onClearLogs,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "清空日志",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.danger
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "日志实时刷新",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showPasswordDialog) {
        PasswordDialog(
            onDismiss = { showPasswordDialog = false },
            onSave = { pwd ->
                onSetPassword(pwd).also { ok -> if (ok) showPasswordDialog = false }
            }
        )
    }

    if (showClearConfirm) {
        ConfirmDialog(
            title = "清空所有授权？",
            message = "将断开所有已放行设备并删除授权记录，访客需要重新认证。",
            confirmText = "清空",
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                onClearApprovals()
                showClearConfirm = false
            }
        )
    }

    if (showResetConfirm) {
        ConfirmDialog(
            title = "重置流量统计？",
            message = "将清空设备缓存、速率曲线与累计流量，已放行的设备不会断开。",
            confirmText = "重置",
            onDismiss = { showResetConfirm = false },
            onConfirm = {
                onResetTraffic()
                showResetConfirm = false
            }
        )
    }

    if (showStopConfirm) {
        ConfirmDialog(
            title = "停止门户并恢复网络？",
            message = "将关闭 HTTP 门户并卸载 iptables 规则，访客将无法访问门户。",
            confirmText = "停止",
            onDismiss = { showStopConfirm = false },
            onConfirm = {
                onStopPortal()
                showStopConfirm = false
            }
        )
    }
}

@Composable
private fun MultiCoreOption(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) }
    )
}

@Composable
private fun MaintenanceRow(
    title: String,
    desc: String,
    action: String,
    actionColor: androidx.compose.ui.graphics.Color,
    enabled: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        TextButton(onClick = onAction, enabled = enabled) {
            Text(
                text = action,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) actionColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun UpdateLine(text: String) {
    Row(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(14.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun UsageHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

@Composable
private fun UsageStep(index: String, text: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text(
            text = index,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun UsageBullet(text: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text(
            text = "·",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(12.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun isWarnLine(line: String): Boolean {
    val keywords = listOf(
        "失败", "错误", "异常", "未授权", "未检测", "不可用", "丢失", "拒绝", "超时", "未生效"
    )
    return keywords.any { line.contains(it) }
}

@Composable
private fun PasswordDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "设置上网密码") },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                    },
                    singleLine = true,
                    label = { Text("新密码") },
                    isError = error != null,
                    supportingText = {
                        Text(text = error ?: "至少 4 位字符")
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (input.length < 4) {
                        error = "密码至少 4 位"
                    } else {
                        onSave(input)
                    }
                }
            ) {
                Text(text = "保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        }
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = { Text(text = message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        }
    )
}
