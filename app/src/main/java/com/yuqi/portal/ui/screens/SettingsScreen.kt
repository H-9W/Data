package com.yuqi.portal.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuqi.portal.BuildConfig
import com.yuqi.portal.core.ActivationMode
import com.yuqi.portal.core.PortalController
import com.yuqi.portal.core.SettingsView
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.ui.components.Caption
import com.yuqi.portal.ui.components.GitHubMark
import com.yuqi.portal.ui.components.HairlineDivider
import com.yuqi.portal.ui.components.IconTile
import com.yuqi.portal.ui.components.PageHeader
import com.yuqi.portal.ui.components.PrimaryAction
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.SectionTitle
import com.yuqi.portal.ui.components.SegmentedPill
import com.yuqi.portal.ui.components.SettingRow
import com.yuqi.portal.ui.components.SoftButton
import com.yuqi.portal.ui.components.StatBlock
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.statusColors
import com.yuqi.portal.ui.theme.isDarkSurface
import com.yuqi.portal.ui.theme.tabNum

private const val GITHUB_URL = "https://github.com/H-9W/Data"
private const val GITHUB_REPO = "H-9W/Data"

private enum class SettingsRoute { HOME, ACTIVATION, AUTH, NETWORK, MAINTENANCE, LOGS, ABOUT }

private enum class LogFilter(val label: String) {
    ALL("全部"), WARN("异常"), NORMAL("常规")
}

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

/**
 * 设置：入口页 + 五个二级页。
 *
 * 之前所有设置项、使用说明、120 行日志挤在同一个 LazyColumn 里，
 * 任何一次采样都会让整页十几个卡片重新组合；现在入口页只吃 [SettingsView] 切片，
 * 二级页按需组合，日志单独成页并交给 LazyColumn 回收。
 */
@Composable
fun SettingsScreen(controller: PortalController) {
    val view by controller.settingsView.collectAsStateWithLifecycle()
    var route by rememberSaveable { mutableStateOf(SettingsRoute.HOME) }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()

    // 入口页是第 0 页，二级页是第 1 页：打开就向左滑进去，返回就向右滑回来，
    // 和底部导航用的是同一套分页动作，手指滑到哪一页就落在哪一页。
    fun go(target: SettingsRoute) {
        route = target
        scope.launch {
            pagerState.animateScrollToPage(
                if (target == SettingsRoute.HOME) 0 else 1,
                animationSpec = tween(260)
            )
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        when (pagerState.settledPage) {
            0 -> if (route != SettingsRoute.HOME) route = SettingsRoute.HOME
            1 -> if (route == SettingsRoute.HOME) route = SettingsRoute.ACTIVATION
        }
    }

    BackHandler(enabled = pagerState.currentPage > 0) { go(SettingsRoute.HOME) }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        pageSpacing = 0.dp
    ) { page ->
        Box(modifier = Modifier.fillMaxSize().graphicsLayer()) {
            if (page == 0) {
                SettingsHome(view = view, onOpen = { go(it) })
            } else {
                when (route) {
                    SettingsRoute.HOME, SettingsRoute.ACTIVATION -> ActivationPage(
                        view = view,
                        onActivationMode = controller::setActivationMode,
                        onShizukuPermission = controller::requestShizukuPermission,
                        onRefreshShell = controller::refreshShellStatus,
                        onMultiCore = controller::setMultiCore,
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.AUTH -> AuthPage(
                        view = view,
                        onAuthMode = controller::setAuthMode,
                        onSetPassword = controller::setPassword,
                        onDnsHijack = controller::setDnsHijack,
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.NETWORK -> NetworkPage(
                        view = view,
                        onSaveOverrides = { iface, gateway -> controller.updateOverrides(iface, gateway) },
                        onAutoDetect = {
                            controller.updateOverrides(null, null)
                            controller.refreshEnvironment()
                        },
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.MAINTENANCE -> MaintenancePage(
                        view = view,
                        onRebuildRules = controller::rebuildFirewall,
                        onResetTraffic = controller::resetTrafficStats,
                        onClearApprovals = controller::clearApprovals,
                        onStopPortal = controller::stopPortal,
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.LOGS -> LogsPage(controller = controller, onBack = { go(SettingsRoute.HOME) })

                    SettingsRoute.ABOUT -> AboutPage(onBack = { go(SettingsRoute.HOME) })
                }
            }
        }
    }
}

// ---------------- 入口页 ----------------

@Composable
private fun SettingsHome(view: SettingsView, onOpen: (SettingsRoute) -> Unit) {
    val colors = statusColors()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            PageHeader(title = "设置", subtitle = "激活方式、准入规则与运行维护")
        }

        item(key = "status") {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "域启热点门户", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "热点认证门户 · 设备管理与访问控制",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(label = "v${BuildConfig.VERSION_NAME}", color = colors.ok)
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row {
                    StatBlock(
                        label = "激活方式",
                        value = view.activationMode.label,
                        modifier = Modifier.weight(1f),
                        valueStyle = MaterialTheme.typography.titleMedium
                    )
                    StatBlock(
                        label = "认证模式",
                        value = if (view.authMode == AuthMode.PASSWORD) "共享密码" else "管理员审批",
                        modifier = Modifier.weight(1.3f),
                        valueStyle = MaterialTheme.typography.titleMedium
                    )
                    StatBlock(
                        label = "并行会话",
                        value = if (view.workerCount <= 1) "单核" else "${view.workerCount} 核",
                        modifier = Modifier.weight(1f),
                        valueStyle = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }

        item(key = "group-connect") {
            SectionCard(padding = 8.dp) {
                SettingRow(
                    icon = Icons.Filled.Lock,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "激活与权限",
                    subtitle = view.shellStatus,
                    value = if (view.shellReady) "就绪" else "未就绪",
                    onClick = { onOpen(SettingsRoute.ACTIVATION) }
                )
                HairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
                SettingRow(
                    icon = Icons.Filled.Person,
                    iconTint = colors.warn,
                    title = "认证与上网密码",
                    subtitle = if (view.authMode == AuthMode.PASSWORD) {
                        "访客输入共享密码即可上网"
                    } else {
                        "访客提交后由管理员放行"
                    },
                    onClick = { onOpen(SettingsRoute.AUTH) }
                )
            }
        }

        item(key = "group-network") {
            SectionCard(padding = 8.dp) {
                SettingRow(
                    icon = Icons.Filled.Settings,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "热点接口与网关",
                    subtitle = view.hotspot?.let { "${it.interfaceName} · ${it.gatewayIp}" } ?: "自动检测",
                    onClick = { onOpen(SettingsRoute.NETWORK) }
                )
                HairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
                SettingRow(
                    icon = Icons.Filled.CheckCircle,
                    iconTint = if (view.dnsReady) colors.ok else colors.neutral,
                    title = "DNS 引导",
                    subtitle = if (view.dnsHijack) {
                        if (view.dnsReady) "运行中 · 已应答 ${view.dnsQueries} 次" else "已开启，门户启动后生效"
                    } else {
                        "已关闭：弱网下可能不弹认证页"
                    },
                    onClick = { onOpen(SettingsRoute.AUTH) }
                )
            }
        }

        item(key = "group-maintain") {
            SectionCard(padding = 8.dp) {
                SettingRow(
                    icon = Icons.Filled.Build,
                    iconTint = colors.warn,
                    title = "维护与重置",
                    subtitle = "重建规则、重置统计、清空授权、停止门户",
                    onClick = { onOpen(SettingsRoute.MAINTENANCE) }
                )
                HairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
                SettingRow(
                    icon = Icons.AutoMirrored.Filled.List,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "运行日志",
                    subtitle = "完整记录保存在这里，可筛选与复制",
                    value = "${view.logCount} 条",
                    onClick = { onOpen(SettingsRoute.LOGS) }
                )
                HairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
                SettingRow(
                    icon = Icons.Filled.Info,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "关于与本次更新",
                    subtitle = "版本说明、开源地址与使用指引",
                    onClick = { onOpen(SettingsRoute.ABOUT) }
                )
            }
        }
    }
}

// ---------------- 二级页容器 ----------------

@Composable
private fun SubPage(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDarkSurface()) 0.7f else 1f))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        content()
    }
}

// ---------------- 激活与权限 ----------------

@Composable
private fun ActivationPage(
    view: SettingsView,
    onActivationMode: (ActivationMode) -> Unit,
    onShizukuPermission: () -> Unit,
    onRefreshShell: () -> Unit,
    onMultiCore: (Int) -> Unit,
    onBack: () -> Unit
) {
    val colors = statusColors()
    val context = LocalContext.current
    SubPage(
        title = "激活与权限",
        subtitle = "root / Shizuku 与并行会话",
        onBack = onBack
    ) {
        item(key = "mode") {
            SectionCard {
                SectionTitle(
                    title = "激活方式",
                    subtitle = "两种方式都由你选择，切换后立即生效",
                    trailing = {
                        StatusPill(
                            label = if (view.shellReady) "就绪" else "未就绪",
                            color = if (view.shellReady) colors.ok else colors.warn
                        )
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
                SegmentedPill(
                    options = listOf("Root", "Shizuku"),
                    selectedIndex = if (view.activationMode == ActivationMode.ROOT) 0 else 1,
                    onSelect = {
                        onActivationMode(if (it == 0) ActivationMode.ROOT else ActivationMode.SHIZUKU)
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = view.shellStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Caption(
                    if (view.activationMode == ActivationMode.ROOT) {
                        "Root：可改写 iptables，自动弹窗、准入拦截与流量统计完整可用。"
                    } else {
                        "Shizuku：以 shell 身份读取热点与设备，无需 root；iptables 写入需要 root，" +
                            "该模式不做准入拦截（门户与设备列表照常）。"
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(text = "重新连接", onClick = onRefreshShell)
                    if (view.activationMode == ActivationMode.SHIZUKU && !view.shizukuAuthorized) {
                        SoftButton(text = "申请 Shizuku 授权", onClick = onShizukuPermission)
                    }
                }
                if (view.activationMode == ActivationMode.SHIZUKU) {
                    Spacer(modifier = Modifier.height(8.dp))
                    SoftButton(
                        text = "打开 Shizuku 检查服务",
                        onClick = { openShizuku(context) },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "multi") {
            SectionCard {
                SectionTitle(
                    title = "并行会话",
                    subtitle = "把采集、计数与放行分到多个常驻 root 会话",
                    trailing = {
                        StatusPill(
                            label = if (view.workerCount <= 1) "单核" else "${view.workerCount} 核",
                            color = if (view.workerCount > 1 && view.workersLive > 1) colors.ok else colors.neutral
                        )
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
                SegmentedPill(
                    options = listOf("关闭", "2 核", "3 核", "4 核"),
                    selectedIndex = (view.workerCount - 1).coerceIn(0, 3),
                    onSelect = { onMultiCore(it + 1) }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = when {
                        view.activationMode != ActivationMode.ROOT ->
                            "Shizuku 方式只有共享用户服务一个进程，并行设置在 Root 下才生效。"
                        view.workerCount > 1 && view.workersLive < view.workerCount ->
                            "当前 ROM 只允许 ${view.workersLive} 个 su 会话，已自动按实际数量运行。"
                        else ->
                            "已建立 ${view.workersLive} 个常驻 root 会话，采样与放行不再互相排队。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                HairlineDivider()
                Spacer(modifier = Modifier.height(10.dp))
                Caption(
                    "说明：并行会话加速的是本机采集与放行链路，能消除应用自身造成的排队；" +
                        "热点链路带宽由手机无线硬件决定，不会被进程数量倍乘。"
                )
            }
        }
    }
}

// ---------------- 认证与密码 ----------------

@Composable
private fun AuthPage(
    view: SettingsView,
    onAuthMode: (AuthMode) -> Unit,
    onSetPassword: (String) -> Boolean,
    onDnsHijack: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val colors = statusColors()
    var showPasswordDialog by remember { mutableStateOf(false) }

    SubPage(title = "认证与上网密码", subtitle = "访客如何获得上网权限", onBack = onBack) {
        item(key = "auth") {
            SectionCard {
                SectionTitle(title = "认证模式", subtitle = "切换后立即生效，已放行设备不受影响")
                Spacer(modifier = Modifier.height(12.dp))
                SegmentedPill(
                    options = listOf("共享密码", "管理员审批"),
                    selectedIndex = if (view.authMode == AuthMode.PASSWORD) 0 else 1,
                    onSelect = { onAuthMode(if (it == 0) AuthMode.PASSWORD else AuthMode.APPROVAL) }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Caption(
                    if (view.authMode == AuthMode.PASSWORD) {
                        "访客输入统一密码即可上网，昵称可自行填写，设备页显示「昵称 · 机型」。"
                    } else {
                        "访客提交昵称后进入待审批，管理员在权限页放行后才可上网。"
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
                HairlineDivider()
                Spacer(modifier = Modifier.height(6.dp))
                SettingRow(
                    icon = Icons.Filled.Lock,
                    iconTint = colors.warn,
                    title = "上网密码",
                    subtitle = if (view.hasCustomPassword) "已设置自定义密码" else "默认密码 12345678（尚未修改）",
                    value = "修改",
                    onClick = { showPasswordDialog = true }
                )
            }
        }

        item(key = "dns") {
            SectionCard {
                SettingRow(
                    icon = Icons.Filled.CheckCircle,
                    iconTint = if (view.dnsReady) colors.ok else colors.neutral,
                    title = "DNS 引导",
                    subtitle = "未认证设备的 DNS 指向本机，弱网时也能弹出认证页",
                    trailing = {
                        Switch(checked = view.dnsHijack, onCheckedChange = onDnsHijack)
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Caption(
                    when {
                        !view.dnsHijack ->
                            "已关闭：弱网环境下访客可能收不到「登录网络」提示，需要手动打开门户地址。"
                        view.dnsReady ->
                            "运行中：已应答 ${view.dnsQueries} 次查询；AAAA / HTTPS 返回空应答强制走 IPv4。"
                        else ->
                            "门户启动后自动生效；显示未运行时请检查端口 15353 是否被占用。"
                    }
                )
            }
        }
    }

    if (showPasswordDialog) {
        PasswordDialog(
            onDismiss = { showPasswordDialog = false },
            onSave = { pwd -> onSetPassword(pwd).also { ok -> if (ok) showPasswordDialog = false } }
        )
    }
}

// ---------------- 网络 ----------------

@Composable
private fun NetworkPage(
    view: SettingsView,
    onSaveOverrides: (String?, String?) -> Unit,
    onAutoDetect: () -> Unit,
    onBack: () -> Unit
) {
    val colors = statusColors()
    var ifaceText by remember { mutableStateOf(view.overrideIface) }
    var gatewayText by remember { mutableStateOf(view.overrideGateway) }
    LaunchedEffect(view.overrideIface) { ifaceText = view.overrideIface }
    LaunchedEffect(view.overrideGateway) { gatewayText = view.overrideGateway }

    SubPage(title = "热点接口与网关", subtitle = "默认自动检测，识别异常时可手动指定", onBack = onBack) {
        item(key = "current") {
            SectionCard {
                SectionTitle(title = "当前识别结果", subtitle = view.detectionSource.ifBlank { "尚未检测" })
                Spacer(modifier = Modifier.height(10.dp))
                InfoRow("热点接口", view.hotspot?.interfaceName ?: "未检测到", view.hotspot != null)
                InfoRow("网关地址", view.hotspot?.gatewayIp ?: "—", view.hotspot != null)
                InfoRow(
                    "80 端口劫持",
                    when (view.redirectMode) {
                        "REDIRECT" -> "REDIRECT 已生效"
                        "DNAT" -> "DNAT 已生效"
                        else -> "未生效"
                    },
                    view.redirectMode != "none"
                )
                InfoRow("准入规则", if (view.firewallInstalled) "已安装" else "未安装", view.firewallInstalled)
            }
        }

        item(key = "override") {
            SectionCard {
                SectionTitle(title = "手动覆盖", subtitle = "留空即回到自动检测")
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = ifaceText,
                    onValueChange = { ifaceText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    label = { Text("接口名，如 ap0") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = gatewayText,
                    onValueChange = { gatewayText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    label = { Text("网关 IP，如 192.168.43.1") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                )
                Spacer(modifier = Modifier.height(14.dp))
                PrimaryAction(
                    text = "保存覆盖",
                    container = MaterialTheme.colorScheme.primary,
                    onClick = {
                        onSaveOverrides(
                            ifaceText.trim().ifBlank { null },
                            gatewayText.trim().ifBlank { null }
                        )
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                SoftButton(
                    text = "恢复自动检测",
                    onClick = {
                        ifaceText = ""
                        gatewayText = ""
                        onAutoDetect()
                    },
                    color = colors.warn
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, ok: Boolean) {
    val colors = statusColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = tabNum),
            fontWeight = FontWeight.Medium,
            color = if (ok) MaterialTheme.colorScheme.onSurface else colors.warn
        )
    }
}

// ---------------- 维护 ----------------

@Composable
private fun MaintenancePage(
    view: SettingsView,
    onRebuildRules: () -> Unit,
    onResetTraffic: () -> Unit,
    onClearApprovals: () -> Unit,
    onStopPortal: () -> Unit,
    onBack: () -> Unit
) {
    val colors = statusColors()
    var confirm by remember { mutableStateOf<ConfirmKind?>(null) }

    SubPage(title = "维护与重置", subtitle = "只影响本机门户，不修改系统网络设置", onBack = onBack) {
        item(key = "maintain") {
            SectionCard(padding = 8.dp) {
                SettingRow(
                    icon = Icons.Filled.Refresh,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "重建准入规则",
                    subtitle = "80 端口劫持失效、规则被系统清理时使用",
                    value = "重建",
                    onClick = { if (view.running) onRebuildRules() }
                )
                HairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
                SettingRow(
                    icon = Icons.Filled.Build,
                    iconTint = colors.warn,
                    title = "重置流量统计",
                    subtitle = "清空设备缓存与速率曲线，保留授权记录",
                    value = "重置",
                    onClick = { confirm = ConfirmKind.RESET }
                )
                HairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
                SettingRow(
                    icon = Icons.Filled.Delete,
                    iconTint = colors.danger,
                    title = "清空所有授权",
                    subtitle = "断开全部已放行设备，访客需重新认证",
                    value = "清空",
                    onClick = { confirm = ConfirmKind.CLEAR }
                )
                HairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
                SettingRow(
                    icon = Icons.Filled.Warning,
                    iconTint = colors.danger,
                    title = "停止门户并恢复网络",
                    subtitle = "关闭 HTTP 门户并卸载 iptables 规则",
                    value = "停止",
                    onClick = { confirm = ConfirmKind.STOP }
                )
            }
        }

        item(key = "state") {
            SectionCard {
                SectionTitle(title = "当前状态")
                Spacer(modifier = Modifier.height(10.dp))
                InfoRow("门户", if (view.running) "运行中" else "已停止", view.running)
                InfoRow("待处理", "${view.pendingCount} 台", true)
                InfoRow("iptables", if (view.iptablesReady) "可用" else "不可用", view.iptablesReady)
            }
        }
    }

    confirm?.let { kind ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(text = kind.title) },
            text = { Text(text = kind.message, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                TextButton(onClick = {
                    when (kind) {
                        ConfirmKind.RESET -> onResetTraffic()
                        ConfirmKind.CLEAR -> onClearApprovals()
                        ConfirmKind.STOP -> onStopPortal()
                    }
                    confirm = null
                }) {
                    Text(text = kind.confirm, color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text(text = "取消") }
            }
        )
    }
}

private enum class ConfirmKind(val title: String, val message: String, val confirm: String) {
    CLEAR("清空所有授权？", "将断开所有已放行设备并删除授权记录，访客需要重新认证。", "清空"),
    RESET("重置流量统计？", "将清空设备缓存、速率曲线与累计流量，已放行的设备不会断开。", "重置"),
    STOP("停止门户并恢复网络？", "将关闭 HTTP 门户并卸载 iptables 规则，访客将无法访问门户。", "停止")
}

// ---------------- 日志 ----------------

@Composable
private fun LogsPage(controller: PortalController, onBack: () -> Unit) {
    val colors = statusColors()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state by controller.uiState.collectAsStateWithLifecycle()
    var filterIndex by remember { mutableIntStateOf(0) }
    val filter = LogFilter.entries[filterIndex]
    val filtered = remember(state.logs, filter) {
        when (filter) {
            LogFilter.ALL -> state.logs
            LogFilter.WARN -> state.logs.filter { isWarnLine(it) }
            LogFilter.NORMAL -> state.logs.filter { !isWarnLine(it) }
        }
    }
    val listState = rememberLazyListState()
    val visible = remember(filtered) { filtered.takeLast(120) }
    // 打开时直接跳到最新一条，不做滚动动画（动画期间会连续触发布局）
    LaunchedEffect(Unit) {
        if (filtered.isNotEmpty()) listState.scrollToItem(filtered.lastIndex)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "header") {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "运行日志", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "${state.logs.size} 条 · 最新的在最下方",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = if (state.running) "运行中" else "已停止",
                        color = if (state.running) colors.ok else colors.neutral
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                SegmentedPill(
                    options = LogFilter.entries.map { it.label },
                    selectedIndex = filterIndex,
                    onSelect = { filterIndex = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(
                        text = "复制",
                        onClick = {
                            if (state.logs.isEmpty()) return@SoftButton
                            clipboard.setText(AnnotatedString(state.logs.joinToString("\n")))
                            Toast.makeText(context, "日志已复制", Toast.LENGTH_SHORT).show()
                        },
                        enabled = state.logs.isNotEmpty()
                    )
                    SoftButton(
                        text = "清空",
                        onClick = controller::clearLogs,
                        color = colors.danger
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty") {
                SectionCard { Caption("暂无日志") }
            }
        }

        // 只渲染最近 120 行，交给 LazyColumn 回收，不再一次性组合上百个 Text
        items(visible.size, key = { index -> "log-$index" }) { index ->
            val line = visible[index]
            Text(
                text = line,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = if (isWarnLine(line)) colors.danger else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun isWarnLine(line: String): Boolean {
    val keywords = listOf(
        "失败", "错误", "异常", "未授权", "未检测", "不可用", "丢失", "拒绝", "超时", "未生效"
    )
    return keywords.any { line.contains(it) }
}

// ---------------- 关于 ----------------

@Composable
private fun AboutPage(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val colors = statusColors()

    fun openRepo() {
        runCatching { uriHandler.openUri(GITHUB_URL) }
            .onFailure { Toast.makeText(context, "没有可用的浏览器打开链接", Toast.LENGTH_SHORT).show() }
    }

    SubPage(title = "关于", subtitle = "版本说明与使用指引", onBack = onBack) {
        item(key = "about") {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(
                        icon = Icons.Filled.Star,
                        tint = MaterialTheme.colorScheme.primary,
                        size = 46.dp,
                        iconSize = 22.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "域启热点门户", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} · 全新界面设计",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "update") {
            SectionCard {
                SectionTitle(title = "本次更新", subtitle = "v1.2 全新设计语言 · 滑动切换")
                Spacer(modifier = Modifier.height(10.dp))
                UpdateLine("流量趋势动画升级：曲线入场自左向右生长，网格同步淡入；末端采样点带呼吸光点，每次新数据从底部弹入到位，不再硬切一格")
                UpdateLine("滑动模块优化：底部导航横滑加入惯性——快速一挥直接走一格、慢拖按落点就近吸附，跨页给轻微触感；整页滑动一次手势最多翻一页，不会甩过两页")
                UpdateLine("分段滑块松手后弹性落位，跨格同样有触感反馈，拖动时不在旧位置回跳")
                UpdateLine("部分界面细节：导航图标加大、文字字距收紧、角标改为白描边小圆点；流量卡图例增加实时状态点，峰值单独标注")
                UpdateLine("全新界面设计：实时 / 权限 / 设置三页与访客门户重做，大圆角卡片、发丝描边分层、等宽数字，设置拆为入口页 + 六个二级页")
                UpdateLine("三页横向滑动切换：手指滑到哪一页，底部导航高亮块就跟到哪，滑动与点击共用同一套状态")
                UpdateLine("悬浮玻璃导航：半透明胶囊 + 柔和高亮描边，内容从下方经过时可见透色；整条导航支持按住横滑换页，松手落到最近一页")
                UpdateLine("设置二级页同样左右滑动进出，返回手势与返回键一致；分段选择器（激活方式 / 并行会话 / 设备筛选）改为可拖动滑块，松手即生效")
                UpdateLine("流畅度专项：流量曲线自绘替代第三方图表库（包体 3.7MB → 1.3MB）、三页常驻、状态按页切片、去掉顶部渐变压暗与投影离屏层")
                UpdateLine("真机实测：三页连续滑动掉帧 1.7%、设置二级页 1.6%、导航横滑 1.7%，95 分位 22–24ms")
                UpdateLine("保留 1.1.3 的全部修复：密码登录即放行、读计数不占放行锁、并行会话自动降级")
            }
        }

        item(key = "repo") {
            SectionCard {
                SectionTitle(title = "开源地址", subtitle = "源码、版本记录与安装包都在 Releases")
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkSurface()) 0.14f else 0.07f))
                        .clickable { openRepo() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = GitHubMark,
                            contentDescription = "打开 GitHub 仓库",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = GITHUB_REPO,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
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
            }
        }

        item(key = "usage") {
            SectionCard {
                SectionTitle(title = "使用指引")
                Spacer(modifier = Modifier.height(10.dp))
                UsageHeading("快速开始")
                UsageStep("1", "选择激活方式：Root 授权一次，或用 Shizuku 以 shell 身份读取。")
                UsageStep("2", "打开系统「个人热点」，等待实时页显示接口与网关。")
                UsageStep("3", "点击「启动门户」，看到「门户运行中」即表示就绪。")
                UsageStep("4", "把门户地址或热点名告诉访客，对方连接后自动弹出认证页。")
                Spacer(modifier = Modifier.height(12.dp))
                UsageHeading("访客连不上或不弹认证页")
                UsageBullet("确认实时页「门户自检」全部为绿。")
                UsageBullet("让对方关闭「私有 DNS」与 VPN，再断开重连热点。")
                UsageBullet("仍不弹窗时，让对方在浏览器手动打开门户地址。")
                UsageBullet("提示「无法连接该网络」多半是上游本身没有网络。")
                Spacer(modifier = Modifier.height(12.dp))
                UsageHeading("注意事项")
                UsageBullet("无 root 时门户仍可访问，但自动弹窗、拦截与流量统计受限。")
                UsageBullet("系统清理后台会导致门户停止，建议允许本应用后台运行。")
                UsageBullet("iPhone / iPad 只能识别到设备族，Android 会显示原厂机型名称。")
            }
        }

        item(key = "footer") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Caption("域启热点门户 · 仅限已授权的访客使用")
            }
        }
    }
}

@Composable
private fun UpdateLine(text: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.width(8.dp))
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

@Composable
private fun PasswordDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(text = "设置上网密码") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = null
                },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                label = { Text("新密码") },
                isError = error != null,
                supportingText = { Text(text = error ?: "至少 4 位字符") }
            )
        },
        confirmButton = {
            TextButton(onClick = {
                if (input.length < 4) error = "密码至少 4 位" else onSave(input)
            }) {
                Text(text = "保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = "取消") }
        }
    )
}
