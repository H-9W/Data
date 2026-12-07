package com.yuqi.portal.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.webkit.WebView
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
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
import com.yuqi.portal.util.AppResolver
import com.yuqi.portal.util.DataExport
import com.yuqi.portal.util.Formatters
import kotlinx.coroutines.delay
import java.io.File

private const val GITHUB_URL = "https://github.com/H-9W/Data"
private const val GITHUB_REPO = "H-9W/Data"

private enum class SettingsRoute { HOME, ACTIVATION, AUTH, SECURITY, NETWORK, MAINTENANCE, LOGS, EXPORT, EXPORT_PREVIEW, ABOUT }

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
    var previewHtml by remember { mutableStateOf<String?>(null) }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    // 连点不同入口时只走最后一段动画：取消上一次还在跑的翻页，避免动画排队、页面来回晃
    var navJob by remember { mutableStateOf<Job?>(null) }

    // 入口页是第 0 页，二级页是第 1 页：打开就向左滑进去，返回就向右滑回来，
    // 和底部导航用的是同一套分页动作，手指滑到哪一页就落在哪一页。
    fun go(target: SettingsRoute) {
        route = target
        navJob?.cancel()
        navJob = scope.launch {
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

    BackHandler(enabled = pagerState.currentPage > 0) {
        go(if (route == SettingsRoute.EXPORT_PREVIEW) SettingsRoute.EXPORT else SettingsRoute.HOME)
    }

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
                        onActivityLog = controller::setActivityLog,
                        onClearActivity = controller::clearActivity,
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.SECURITY -> SecurityPage(
                        view = view,
                        onActivityLog = controller::setActivityLog,
                        onDnsHijack = controller::setDnsHijack,
                        onAuthMode = controller::setAuthMode,
                        onSampleInterval = controller::setSampleInterval,
                        onOpenActivation = { go(SettingsRoute.ACTIVATION) },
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
                        onClearActivity = controller::clearActivity,
                        onClearApprovals = controller::clearApprovals,
                        onStopPortal = controller::stopPortal,
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.LOGS -> LogsPage(controller = controller, onBack = { go(SettingsRoute.HOME) })

                    SettingsRoute.EXPORT -> ExportPage(
                        controller = controller,
                        onPreview = {
                            previewHtml = it
                            go(SettingsRoute.EXPORT_PREVIEW)
                        },
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.EXPORT_PREVIEW -> HtmlPreviewPage(
                        html = previewHtml.orEmpty(),
                        onBack = { go(SettingsRoute.EXPORT) }
                    )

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
                        value = when (view.authMode) {
                            AuthMode.PASSWORD -> "共享密码"
                            AuthMode.APPROVAL -> "管理员审批"
                            AuthMode.OPEN -> "免认证"
                        },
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
                    subtitle = when (view.authMode) {
                        AuthMode.PASSWORD -> "访客输入共享密码即可上网"
                        AuthMode.APPROVAL -> "访客提交后由管理员放行"
                        AuthMode.OPEN -> "免认证：连上热点直接上网，不记录域名"
                    },
                    onClick = { onOpen(SettingsRoute.AUTH) }
                )
            }
        }

        item(key = "group-security") {
            SectionCard(padding = 8.dp) {
                SettingRow(
                    icon = Icons.Filled.Lock,
                    iconTint = colors.ok,
                    title = "安全中心",
                    subtitle = "安全评分、权限实时状态与刷新节奏",
                    value = if (view.authMode == AuthMode.OPEN || !view.hasCustomPassword) "待加固" else "已加固",
                    onClick = { onOpen(SettingsRoute.SECURITY) }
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
                    icon = Icons.Filled.Share,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "导出数据",
                    subtitle = "导出 HTML 报告、应用内预览与清除本次数据",
                    onClick = { onOpen(SettingsRoute.EXPORT) }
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
    onActivityLog: (Boolean) -> Unit,
    onClearActivity: () -> Unit,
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
                    options = listOf("共享密码", "管理员审批", "免认证"),
                    selectedIndex = when (view.authMode) {
                        AuthMode.PASSWORD -> 0
                        AuthMode.APPROVAL -> 1
                        AuthMode.OPEN -> 2
                    },
                    onSelect = {
                        onAuthMode(
                            when (it) {
                                0 -> AuthMode.PASSWORD
                                1 -> AuthMode.APPROVAL
                                else -> AuthMode.OPEN
                            }
                        )
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Caption(
                    when (view.authMode) {
                        AuthMode.PASSWORD ->
                            "访客输入统一密码即可上网，昵称可自行填写，设备页显示「昵称 · 机型」。"
                        AuthMode.APPROVAL ->
                            "访客提交昵称后进入待审批，管理员在权限页放行后才可上网。"
                        AuthMode.OPEN ->
                            "免认证：不安装准入规则、不改写 DNS，连上热点直接上网；只统计流量与设备，不记录访问域名。"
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
                            "运行中：已应答 ${view.dnsQueries} 次、涉及 ${view.dnsHosts} 个域名；AAAA / HTTPS 返回空应答强制走 IPv4。"
                        else ->
                            "门户启动后自动生效；显示未运行时请检查端口 15353 是否被占用。"
                    }
                )
            }
        }

        item(key = "activity") {
            SectionCard {
                SectionTitle(title = "访客访问记录", subtitle = "记录域名并推断应用，只存在内存，重启即清空")
                Spacer(modifier = Modifier.height(6.dp))
                SettingRow(
                    icon = Icons.AutoMirrored.Filled.List,
                    iconTint = if (view.activityLog) colors.ok else colors.neutral,
                    title = "记录访问域名",
                    subtitle = if (view.activityTotal > 0) {
                        "已记录 ${view.activityTotal} 次访问，共 ${view.dnsHosts} 个域名"
                    } else {
                        "开启后可在设备详情里看到该设备访问过什么"
                    },
                    trailing = {
                        Switch(checked = view.activityLog, onCheckedChange = onActivityLog)
                    }
                )
                if (view.activityTotal > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    HairlineDivider()
                    SettingRow(
                        icon = Icons.Filled.Delete,
                        iconTint = colors.warn,
                        title = "清空访问记录",
                        subtitle = "只清空域名记录，不影响流量统计与授权",
                        onClick = onClearActivity
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Caption("访问记录来自内置 DNS 的解析请求：能看到域名、访问次数与推断的应用名/包名，看不到具体网页内容与 HTTPS 路径；应用识别按域名特征库推断，可能不准。仅在「权限 → 点击某台设备 → 详情」里展示，可在设置里导出为 HTML。")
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

// ---------------- 安全中心 ----------------

private data class SecuritySnapshot(
    val notifications: Boolean,
    val batteryUnrestricted: Boolean
)

private fun readSecuritySnapshot(context: Context): SecuritySnapshot {
    val notifications = runCatching {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }.getOrDefault(false)
    val power = context.getSystemService(PowerManager::class.java)
    val battery = runCatching {
        power?.isIgnoringBatteryOptimizations(context.packageName) == true
    }.getOrDefault(false)
    return SecuritySnapshot(notifications, battery)
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    runCatching { context.startActivity(intent) }
        .onFailure { Toast.makeText(context, "无法打开通知设置", Toast.LENGTH_SHORT).show() }
}

private fun openBatterySettings(context: Context) {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    runCatching { context.startActivity(intent) }
        .onFailure { Toast.makeText(context, "无法打开电池优化设置", Toast.LENGTH_SHORT).show() }
}

/**
 * 安全中心（1.3.2）：
 * 把散落在各页的安全相关开关集中成一张体检表 —— 评分、逐项风险、系统权限实时状态、
 * 采样节奏（1/2/3/5 秒，立即作用到下一次轮询）。
 */
@Composable
private fun SecurityPage(
    view: SettingsView,
    onActivityLog: (Boolean) -> Unit,
    onDnsHijack: (Boolean) -> Unit,
    onAuthMode: (AuthMode) -> Unit,
    onSampleInterval: (Int) -> Unit,
    onOpenActivation: () -> Unit,
    onBack: () -> Unit
) {
    val colors = statusColors()
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(readSecuritySnapshot(context)) }

    // 权限会被用户在系统设置里随时改动，这里每 2 秒重新读一次，回到页面即是最新状态
    LaunchedEffect(Unit) {
        while (true) {
            snapshot = readSecuritySnapshot(context)
            delay(2000)
        }
    }

    val risks = remember(
        view.authMode, view.hasCustomPassword, view.activityLog,
        view.dnsHijack, view.pendingCount, view.shellReady, snapshot
    ) {
        buildList {
            if (view.authMode == AuthMode.OPEN) {
                add("免认证已开启：连上热点的设备无需验证即可上网" to false)
            }
            if (!view.hasCustomPassword && view.authMode != AuthMode.OPEN) {
                add("仍在使用默认密码 12345678" to false)
            }
            if (!view.activityLog) add("访问记录已关闭，设备详情看不到应用" to false)
            if (!view.dnsHijack) add("DNS 引导已关闭，弱网下可能不弹认证页" to false)
            if (!view.shellReady) add("准入引擎未就绪，无法拦截未认证设备" to false)
            if (view.pendingCount > 0) add("${view.pendingCount} 台设备等待审批" to false)
            if (!snapshot.notifications) add("通知权限未开启，新设备提醒会被系统拦截" to false)
            if (!snapshot.batteryUnrestricted) add("未加入电池优化白名单，后台可能被限频" to false)
        }
    }

    val score = 55 +
        when (view.authMode) {
            AuthMode.PASSWORD -> 20
            AuthMode.APPROVAL -> 25
            AuthMode.OPEN -> 0
        } +
        (if (view.hasCustomPassword) 10 else 0) +
        (if (view.activityLog) 5 else 0) +
        (if (view.dnsHijack) 5 else 0) +
        (if (view.shellReady) 5 else 0)
    val level = when {
        score >= 85 -> "优秀"
        score >= 70 -> "良好"
        score >= 50 -> "一般"
        else -> "风险"
    }
    val levelColor = when {
        score >= 85 -> colors.ok
        score >= 70 -> colors.warn
        else -> colors.danger
    }

    SubPage(title = "安全中心", subtitle = "安全检查 · 权限状态 · 实时刷新", onBack = onBack) {
        item(key = "score") {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "安全评分", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$score",
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = levelColor
                            )
                            Text(
                                text = " / 100",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(label = level, color = levelColor)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Caption(
                    if (risks.isEmpty()) {
                        "当前没有发现明显风险：准入、密码、记录与权限都在位。"
                    } else {
                        "发现 ${risks.size} 项可以加固的地方，逐条处理后评分会同步上升。"
                    }
                )
            }
        }

        item(key = "checks") {
            SectionCard {
                SectionTitle(title = "检查项", subtitle = "按当前运行状态实时计算")
                Spacer(modifier = Modifier.height(4.dp))
                if (risks.isEmpty()) {
                    SecurityCheckRow("全部通过", "准入、密码、DNS、访问记录与系统权限均正常", true)
                } else {
                    risks.forEach { (text, ok) -> SecurityCheckRow(text, if (ok) "正常" else "建议处理", ok) }
                }
                Spacer(modifier = Modifier.height(8.dp))
                HairlineDivider()
                Spacer(modifier = Modifier.height(6.dp))
                InfoRow("应用识别库", "${AppResolver.appCount} 个应用", true)
                InfoRow("门户监听", if (view.running) "运行中" else "已停止", view.running)
            }
        }

        item(key = "permissions") {
            SectionCard {
                SectionTitle(title = "权限实时状态", subtitle = "每 2 秒重新读取；通知与电池优化可点右侧去系统设置")
                Spacer(modifier = Modifier.height(6.dp))
                SettingRow(
                    icon = Icons.Filled.CheckCircle,
                    iconTint = if (snapshot.notifications) colors.ok else colors.warn,
                    title = "通知权限",
                    subtitle = "新设备接入、审批结果通过通知提醒",
                    value = if (snapshot.notifications) "已开启" else "去开启",
                    onClick = { openNotificationSettings(context) }
                )
                HairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
                SettingRow(
                    icon = Icons.Filled.Refresh,
                    iconTint = if (snapshot.batteryUnrestricted) colors.ok else colors.warn,
                    title = "电池优化",
                    subtitle = "加入白名单后，后台轮询与门户不易被系统限速",
                    value = if (snapshot.batteryUnrestricted) "未受限" else "去设置",
                    onClick = { openBatterySettings(context) }
                )
                HairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
                SettingRow(
                    icon = Icons.Filled.Lock,
                    iconTint = if (view.shellReady) colors.ok else colors.danger,
                    title = "准入权限",
                    subtitle = view.shellStatus,
                    value = if (view.shellReady) "就绪" else "去处理",
                    onClick = onOpenActivation
                )
            }
        }

        item(key = "realtime") {
            SectionCard {
                SectionTitle(title = "实时设置", subtitle = "改动立即生效，不需要重启门户")
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "刷新间隔",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                SegmentedPill(
                    options = listOf("1 秒", "2 秒", "3 秒", "5 秒"),
                    selectedIndex = when (view.sampleIntervalMs) {
                        1000 -> 0
                        3000 -> 2
                        5000 -> 3
                        else -> 1
                    },
                    onSelect = { index ->
                        onSampleInterval(when (index) {
                            0 -> 1000
                            2 -> 3000
                            3 -> 5000
                            else -> 2000
                        })
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Caption("间隔越短越及时，但读取 dumpsys 与 iptables 的耗电也更高；界面退到后台会自动降频。")
                Spacer(modifier = Modifier.height(12.dp))
                HairlineDivider()
                Spacer(modifier = Modifier.height(4.dp))
                SettingRow(
                    icon = Icons.AutoMirrored.Filled.List,
                    iconTint = if (view.activityLog) colors.ok else colors.neutral,
                    title = "访问记录",
                    subtitle = "记录域名并推断应用，仅在设备详情展示",
                    trailing = { Switch(checked = view.activityLog, onCheckedChange = onActivityLog) }
                )
                HairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
                SettingRow(
                    icon = Icons.Filled.CheckCircle,
                    iconTint = if (view.dnsHijack) colors.ok else colors.neutral,
                    title = "DNS 引导",
                    subtitle = "未认证设备解析到本机，稳定弹出认证页",
                    trailing = { Switch(checked = view.dnsHijack, onCheckedChange = onDnsHijack) }
                )
            }
        }

        item(key = "harden") {
            SectionCard {
                SectionTitle(title = "一键加固", subtitle = "只调整本应用设置，不改系统网络")
                Spacer(modifier = Modifier.height(10.dp))
                Caption(
                    when {
                        view.authMode == AuthMode.OPEN -> "将关闭免认证并切回共享密码，避免任何人连上即可上网。"
                        !view.activityLog -> "将重新开启访问记录，设备详情才能看到访问过什么。"
                        else -> "会把刷新间隔调回 2 秒，并保持记录与 DNS 引导开启。"
                    }
                )
                Spacer(modifier = Modifier.height(14.dp))
                PrimaryAction(
                    text = "一键加固",
                    container = MaterialTheme.colorScheme.primary,
                    onClick = {
                        if (view.authMode == AuthMode.OPEN) onAuthMode(AuthMode.PASSWORD)
                        if (!view.activityLog) onActivityLog(true)
                        if (!view.dnsHijack) onDnsHijack(true)
                        onSampleInterval(2000)
                        Toast.makeText(context, "已应用安全加固", Toast.LENGTH_SHORT).show()
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Caption("通知与电池优化属于系统权限，需要点上面的「去开启 / 去设置」手动确认。")
            }
        }
    }
}

@Composable
private fun SecurityCheckRow(title: String, detail: String, ok: Boolean) {
    val colors = statusColors()
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val dot = if (ok) colors.ok else colors.warn
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dot)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ---------------- 维护 ----------------

@Composable
private fun MaintenancePage(
    view: SettingsView,
    onRebuildRules: () -> Unit,
    onResetTraffic: () -> Unit,
    onClearActivity: () -> Unit,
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
                    icon = Icons.Filled.Person,
                    iconTint = colors.neutral,
                    title = "清空访问记录",
                    subtitle = "只删除域名记录，授权与流量统计不受影响",
                    value = "${view.activityTotal} 个",
                    onClick = { confirm = ConfirmKind.ACTIVITY }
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
                        ConfirmKind.ACTIVITY -> onClearActivity()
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
    STOP("停止门户并恢复网络？", "将关闭 HTTP 门户并卸载 iptables 规则，访客将无法访问门户。", "停止"),
    ACTIVITY("清空访问记录？", "只删除域名访问记录，已放行设备与流量统计都不受影响。", "清空")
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
    val warnCount = remember(state.logs) { state.logs.count { isWarnLine(it) } }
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
                            text = "${state.logs.size} 条 · 异常 $warnCount 条 · 最新的在最下方",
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
                Spacer(modifier = Modifier.height(6.dp))
                Caption("当前筛选  条 · 异常  条 · 正常  条")
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(
                        text = "复制",
                        onClick = {
                            if (filtered.isEmpty()) return@SoftButton
                            clipboard.setText(AnnotatedString(filtered.joinToString("\n")))
                            Toast.makeText(context, "已复制 ${filtered.size} 条日志", Toast.LENGTH_SHORT).show()
                        },
                        enabled = filtered.isNotEmpty()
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
                SectionCard {
                    Caption(
                        when (filter) {
                            LogFilter.ALL -> "暂无日志，启动门户后这里会出现每一步操作记录"
                            LogFilter.WARN -> "当前没有异常日志，DNS、防火墙与门户都正常"
                            LogFilter.NORMAL -> "当前没有正常流程日志"
                        }
                    )
                }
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

// ---------------- 导出 ----------------

/**
 * 导出数据（1.3.1 新增）。
 *
 * 只在本机生成一份 HTML：设备流量、在线状态、访问过的域名与推断应用。
 * 写入「下载/域启」，不申请存储权限（Android 10+ 走 MediaStore）。
 */
@Composable
private fun ExportPage(
    controller: PortalController,
    onPreview: (String) -> Unit,
    onBack: () -> Unit
) {
    val state by controller.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<DataExport.Result?>(null) }
    var lastHtml by remember { mutableStateOf<String?>(null) }
    var justExported by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val colors = statusColors()

    fun previewRef(ref: String) {
        if (busy) return
        busy = true
        scope.launch {
            val html = withContext(Dispatchers.IO) {
                runCatching {
                    if (ref.startsWith("content://")) {
                        context.contentResolver.openInputStream(Uri.parse(ref))
                            ?.bufferedReader()
                            ?.use { it.readText() }
                    } else {
                        val file = File(ref)
                        if (file.isFile) file.readText() else null
                    }
                }.getOrNull()
            }
            busy = false
            if (html.isNullOrBlank()) {
                Toast.makeText(context, "报告文件已不存在，请重新导出", Toast.LENGTH_SHORT).show()
            } else {
                onPreview(html)
            }
        }
    }

    SubPage(title = "导出数据", subtitle = "设备流量与访问记录 · HTML 报告", onBack = onBack) {
        item(key = "intro") {
            SectionCard {
                SectionTitle(title = "报告内容", subtitle = "本机生成，不上传任何服务器")
                Spacer(modifier = Modifier.height(10.dp))
                InfoRow("设备", "${state.devices.size} 台", true)
                InfoRow("访问记录", "${state.activityTotal} 条 · ${state.dnsHosts} 个域名", state.activityTotal > 0)
                InfoRow("记录开关", if (state.activityLog) "已开启" else "已关闭", state.activityLog)
                InfoRow(
                    "统计起点",
                    if (state.statsSince > 0) Formatters.dateTime(state.statsSince) else "尚未开始统计",
                    state.statsSince > 0
                )
                InfoRow("输出格式", "单文件 HTML · 自带样式", true)
            }
        }

        item(key = "action") {
            SectionCard(padding = 16.dp) {
                Text(
                    text = "导出会为每台设备写入上下行流量、在线状态与接入时间，并列出该设备访问过的域名、" +
                        "推断的应用名和包名。报告可直接用浏览器打开或转发保存。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                PrimaryAction(
                    text = if (busy) "正在生成报告…" else "导出为 HTML",
                    enabled = !busy,
                    icon = Icons.Filled.Share,
                    onClick = {
                        if (busy) return@PrimaryAction
                        busy = true
                        scope.launch {
                            // 1.3.5：生成与写入都兜住，异常只落到结果卡里提示，不让它冒泡把应用带崩
                            val outcome = withContext(Dispatchers.IO) {
                                runCatching {
                                    val html = DataExport.buildHtml(state, controller::activityFor)
                                    html to DataExport.save(context, html)
                                }.getOrElse { error ->
                                    null to DataExport.Result(
                                        false,
                                        "生成失败：${error.message ?: error.javaClass.simpleName}"
                                    )
                                }
                            }
                            val html = outcome.first
                            val saved = outcome.second
                            result = saved
                            lastHtml = if (saved.ok) html else null
                            busy = false
                            if (saved.ok && html != null) {
                                val ref = saved.uri?.toString() ?: saved.filePath
                                justExported = ref
                                controller.rememberExport(ref, saved.location)
                            }
                            Toast.makeText(
                                context,
                                if (saved.ok) "已导出到 ${saved.location}" else "导出失败：${saved.location}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                )
            }
        }

        result?.let { saved ->
            item(key = "result") {
                SectionCard {
                    SectionTitle(
                        title = if (saved.ok) "导出完成" else "导出失败",
                        subtitle = if (saved.ok) "可以直接在应用内预览，不必去文件管理器查找" else "请检查存储空间后重试"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = saved.location,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (saved.ok) colors.ok else colors.danger
                    )
                    if (saved.ok && saved.bytes > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "文件大小 ${Formatters.bytes(saved.bytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (saved.ok) {
                        Spacer(modifier = Modifier.height(12.dp))
                        PrimaryAction(
                            text = "查看 HTML 报告",
                            enabled = !busy,
                            icon = Icons.Filled.Info,
                            onClick = {
                                val html = lastHtml
                                if (html != null) {
                                    onPreview(html)
                                } else {
                                    previewRef(saved.uri?.toString() ?: saved.filePath.orEmpty())
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        // 1.3.5：导出后可以直接交给浏览器或聊天工具，不必先去文件管理器找
                        SoftButton(
                            text = "用其他应用打开",
                            color = MaterialTheme.colorScheme.primary,
                            enabled = !busy,
                            onClick = {
                                val intent = DataExport.viewIntent(context, saved)
                                if (intent == null) {
                                    Toast.makeText(context, "报告地址已失效，请重新导出", Toast.LENGTH_SHORT).show()
                                } else {
                                    val launched = runCatching { context.startActivity(intent) }.isSuccess
                                    if (!launched) {
                                        Toast.makeText(
                                            context,
                                            "没有可打开 HTML 的应用，请到「下载/域启」查看",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // 刚导出的那一份已经在上面「导出完成」卡里给了入口，这里不再重复一次
        state.lastExportRef?.takeIf { it != justExported }?.let { ref ->
            item(key = "last") {
                SectionCard {
                    SectionTitle(title = "上次导出的报告", subtitle = "保留在本机，可直接预览")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        // 1.4：老记录没有「给人看的位置」，按引用反查可读文件名，别把 content:// 露给用户
                        text = state.lastExportLabel ?: ref.let { DataExport.labelFor(context, it) },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    PrimaryAction(
                        text = "查看上次报告",
                        enabled = !busy,
                        icon = Icons.Filled.Info,
                        onClick = { previewRef(ref) }
                    )
                }
            }
        }

        item(key = "clear") {
            SectionCard {
                SectionTitle(title = "清除本次数据", subtitle = "清空后从下一次采样重新累计")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "会清空当前设备列表、上下行流量与访问记录，保留已导出的 HTML 文件、" +
                        "设备授权和全部设置。适合「这一轮统计完、下一轮重新开始」的场景。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                SoftButton(
                    text = "清除本次数据",
                    color = colors.danger,
                    onClick = { if (!busy) confirmClear = true }
                )
            }
        }

        item(key = "note") {
            SectionCard {
                SectionTitle(title = "说明", subtitle = "关于隐私与准确性")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "应用名与包名按域名特征库推断：能确定归属的显示具体应用，" +
                        "共用 CDN（如 qq.com、snssdk.com、alicdn.com）会显示为对应平台服务，避免误标成某一个应用。" +
                        "记录只包含域名解析，看不到网页内容、HTTPS 路径或账号信息。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清除本次数据？") },
            text = {
                Text("当前的设备列表、流量统计与访问记录都会被清空；已导出的 HTML 文件与设备授权不受影响。")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    result = null
                    lastHtml = null
                    controller.clearReportData()
                    Toast.makeText(context, "已清除本次数据，下一轮统计重新开始", Toast.LENGTH_SHORT).show()
                }) { Text("清除", color = colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            }
        )
    }
}

/**
 * HTML 报告预览（1.3.3 三级页）。
 *
 * 用 WebView 直接渲染导出内容，只读、禁用 JS，避免报告里的访客可控字符串执行脚本。
 */
@Composable
private fun HtmlPreviewPage(html: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "报告预览", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "只读 · 数据来自本机导出文件",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            if (html.isBlank()) {
                Text(
                    text = "报告内容为空，请返回后重新导出",
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.domStorageEnabled = false
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                        }
                    },
                    onRelease = { web -> web.destroy() }
                )
            }
        }
    }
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
                SectionTitle(title = "本次更新", subtitle = "v1.4 在 1.3.5 基础上专做修复、优化、流畅与稳定")
                Spacer(modifier = Modifier.height(10.dp))
                UpdateLine("门户服务不再无限开线程：改成固定 8 个工作线程加 32 个排队位，被扫描器或抓包工具连点也不会堆出上百个线程拖慢整机；端口被占时不再漏 socket")
                UpdateLine("DNS 转发放到后台执行：已放行设备的上游解析不再堵住接收循环，一条慢查询只影响它自己；上游 socket 复用、失败自动回落门户应答，设备不会因为上游抖动解析不到")
                UpdateLine("设备状态缓存改成不可分割的一份：消除「时间戳与内容不配套」的竞态，设备离开后基线计数一并回收，长时间开着不会越攒越占内存")
                UpdateLine("界面不再被无意义的刷新叫醒：每轮状态内容没变就不写状态，门户未启动时采样间隔放宽到 3.5 秒，空转少一次 su 调用")
                UpdateLine("旧记录兼容：升级前导出的报告只存了文件引用，「上次导出的报告」不再显示一长串 content:// 地址，而是按引用反查可读文件名")
                UpdateLine("顺带清理了重复变量与挤在一行的注释和函数，代码更难出问题")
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

        item(key = "history") {
            SectionCard {
                SectionTitle(title = "版本历史", subtitle = "逐条追加，旧版本记录不合并、不删除")
                Spacer(modifier = Modifier.height(8.dp))
                VersionHistoryRow("v1.4", "线程池与队列有界不再无限开线程、DNS 异步转发不堵接收循环、状态缓存去竞态与基线回收、内容不变不写状态、空转降频、旧导出记录标签反查")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3.5", "导出全程兜底不再带崩应用、报告可用其他应用打开、报告文件名中文化与本机/统计起点标注")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3.4", "清除数据真正归零、本机设备防误删、本机地址缓存、导出页统计起点与更清晰的报告入口")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3.3", "应用与包名识别修正、本机热点标识、导出页清除数据与 HTML 应用内预览")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3.2", "应用库扩到 330 个、门户 PC 版与电脑名识别、安全中心与实时刷新设置")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3.1", "访问记录收口到设备详情、应用名与包名识别、HTML 数据导出、转义与线程加固")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3", "设备详情与访问记录、免认证模式、DNS 与门户自检升级、桌面小组件")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.2.3", "动画双层挂起、速率读数淡入上滑、导航轻点不瞬移、通知按 KB 取整")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.2.2", "动画按页挂起、图表定高与空态网格、连点防抖、分段越界修复")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.2.1", "dock 惯性、分段弹性落位、图表三层动画")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.2", "重做三页与访客门户、自绘流量图、青碧色系主题")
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
                UsageStep("5", "长按桌面空白处 → 添加小组件 →「域启热点门户」，运行状态与速率会常驻桌面。")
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
private fun VersionHistoryRow(version: String, note: String) {
    Row(modifier = Modifier.padding(vertical = 5.dp)) {
        Text(
            text = version,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(64.dp)
        )
        Text(
            text = note,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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