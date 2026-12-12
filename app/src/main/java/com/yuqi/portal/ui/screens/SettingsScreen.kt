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
import com.yuqi.portal.core.ThemeMode
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.ui.components.Caption
import com.yuqi.portal.ui.components.GitHubMark
import com.yuqi.portal.ui.components.HairlineDivider
import com.yuqi.portal.ui.components.IconTile
import com.yuqi.portal.ui.components.PageHeader
import com.yuqi.portal.ui.components.PanelHeader
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.material3.Surface
import androidx.compose.ui.text.style.TextOverflow
import com.yuqi.portal.ui.components.PrimaryAction
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.SectionTitle
import com.yuqi.portal.ui.components.SegmentedPill
import com.yuqi.portal.ui.components.SettingRow
import com.yuqi.portal.ui.components.SoftButton
import com.yuqi.portal.ui.components.StatBlock
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.ThemeMark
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

private enum class SettingsRoute { HOME, ACTIVATION, AUTH, SECURITY, NETWORK, APPEARANCE, MAINTENANCE, LOGS, EXPORT, EXPORT_PREVIEW, ABOUT }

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
 * 设置：入口页 + 六个二级页（激活与权限、认证与密码、安全中心、热点与网关、外观与主题、导出数据、运行日志、维护与重置、关于与更新）。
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

                    SettingsRoute.APPEARANCE -> AppearancePage(
                        view = view,
                        onThemeMode = controller::setThemeMode,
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
    val authHint = when (view.authMode) {
        AuthMode.PASSWORD -> "共享密码，访客输入即可上网"
        AuthMode.APPROVAL -> "管理员审批后放行"
        AuthMode.OPEN -> "免认证，连上即上网"
    }
    val netHint = view.hotspot?.let { "${it.interfaceName} · ${it.gatewayIp}" } ?: "自动检测接口与网关"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            PageHeader(
                title = "设置",
                index = "03",
                kicker = "偏好与维护",
                subtitle = "激活方式、准入规则与运行维护都收在这里"
            ) {
                StatusPill(label = "v${BuildConfig.VERSION_NAME}", color = colors.ok)
            }
        }

        item(key = "snapshot") {
            SectionCard(padding = 16.dp) {
                PanelHeader(index = "01", title = "当前配置", subtitle = "改完立即生效，不需要重启应用")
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

        item(key = "tiles-1") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsTile(
                    icon = Icons.Filled.Lock,
                    tint = MaterialTheme.colorScheme.primary,
                    title = "激活与权限",
                    hint = view.shellStatus,
                    badge = if (view.shellReady) "就绪" else "未就绪",
                    badgeColor = if (view.shellReady) colors.ok else colors.warn,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpen(SettingsRoute.ACTIVATION) }
                )
                SettingsTile(
                    icon = Icons.Filled.Person,
                    tint = colors.warn,
                    title = "认证与密码",
                    hint = authHint,
                    badge = when (view.authMode) {
                        AuthMode.PASSWORD -> "密码"
                        AuthMode.APPROVAL -> "审批"
                        AuthMode.OPEN -> "开放"
                    },
                    badgeColor = colors.warn,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpen(SettingsRoute.AUTH) }
                )
            }
        }

        item(key = "tiles-2") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsTile(
                    icon = Icons.Filled.Lock,
                    tint = colors.ok,
                    title = "安全中心",
                    hint = "安全评分、权限状态与刷新节奏",
                    badge = if (view.authMode == AuthMode.OPEN || !view.hasCustomPassword) "待加固" else "已加固",
                    badgeColor = if (view.authMode == AuthMode.OPEN || !view.hasCustomPassword) colors.warn else colors.ok,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpen(SettingsRoute.SECURITY) }
                )
                SettingsTile(
                    icon = Icons.Filled.Settings,
                    tint = MaterialTheme.colorScheme.primary,
                    title = "热点与网关",
                    hint = netHint,
                    badge = if (view.dnsReady) "DNS 就绪" else "DNS 待启",
                    badgeColor = if (view.dnsReady) colors.ok else colors.neutral,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpen(SettingsRoute.NETWORK) }
                )
            }
        }

        item(key = "tiles-3") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsTile(
                    icon = ThemeMark,
                    tint = MaterialTheme.colorScheme.primary,
                    title = "外观与主题",
                    hint = "跟随系统，或固定浅色 / 深色",
                    badge = view.themeMode.label,
                    badgeColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpen(SettingsRoute.APPEARANCE) }
                )
                SettingsTile(
                    icon = Icons.Filled.Share,
                    tint = MaterialTheme.colorScheme.primary,
                    title = "导出数据",
                    hint = "HTML 报告、应用内预览与清除本次数据",
                    badge = "HTML",
                    badgeColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpen(SettingsRoute.EXPORT) }
                )
            }
        }

        item(key = "tiles-4") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsTile(
                    icon = Icons.AutoMirrored.Filled.List,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "运行日志",
                    hint = "完整记录保存在这里，可筛选与复制",
                    badge = "${view.logCount} 条",
                    badgeColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpen(SettingsRoute.LOGS) }
                )
                SettingsTile(
                    icon = Icons.Filled.Build,
                    tint = colors.warn,
                    title = "维护与重置",
                    hint = "重建规则、重置统计、清空授权、停止门户",
                    badge = "谨慎",
                    badgeColor = colors.warn,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpen(SettingsRoute.MAINTENANCE) }
                )
            }
        }

        item(key = "tiles-5") {
            // 关于单独占一整行：版本与更新入口比其它设置的点击频率低，横排放得下更多说明
            SettingsTile(
                icon = Icons.Filled.Info,
                tint = MaterialTheme.colorScheme.primary,
                title = "关于与更新",
                hint = "版本说明、开源地址、在线更新与使用指引",
                badge = "v${BuildConfig.VERSION_NAME}",
                badgeColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpen(SettingsRoute.ABOUT) }
            )
        }

        item(key = "footnote") {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                Text(
                    text = "域启热点门户 · 热点认证门户、设备管理与访问控制",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "设置只影响本应用与它下发的规则，不改系统网络配置",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
    }
}

/**
 * 设置入口砖：图标砖 + 标题 + 一句说明 + 右上角状态字。
 * 两列排布，扫一眼就能定位到要改的那一块，比长列表少一次滑动。
 */
@Composable
private fun SettingsTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDarkSurface()) 0.55f else 0.85f)
        ),
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(icon = icon, tint = tint, size = 36.dp, iconSize = 18.dp)
                Spacer(modifier = Modifier.weight(1f))
                if (badge != null) {
                    StatusPill(label = badge, color = badgeColor, dot = false)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.1.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------------- 二级页容器 ----------------

@Composable
internal fun SubPage(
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
internal fun InfoRow(label: String, value: String, ok: Boolean) {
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


// ---------------- 外观与主题（1.6） ----------------

/**
 * 外观：跟随系统 / 浅色 / 深色。
 *
 * 这项设置不经过任何重启：选择写盘的同时写进 UiState，根布局订阅的 themeMode 流一变，
 * 整棵界面就在下一帧换色；右下的两个小样张用固定色值画，未选中时也能看清另一种明暗长什么样。
 */
@Composable
private fun AppearancePage(
    view: SettingsView,
    onThemeMode: (ThemeMode) -> Unit,
    onBack: () -> Unit
) {
    val modes = ThemeMode.ordered
    SubPage(title = "外观与主题", subtitle = "跟随系统，或固定一种明暗", onBack = onBack) {
        item(key = "mode") {
            SectionCard {
                SectionTitle(
                    title = "显示模式",
                    subtitle = "切换立即生效，下次打开应用仍然保持",
                    trailing = { StatusPill(label = view.themeMode.label, color = MaterialTheme.colorScheme.primary) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                SegmentedPill(
                    options = modes.map { it.label },
                    selectedIndex = modes.indexOf(view.themeMode).coerceAtLeast(0),
                    onSelect = { index -> onThemeMode(modes[index.coerceIn(0, modes.lastIndex)]) }
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThemePreview(title = "浅色", dark = false, active = !isDarkSurface(), modifier = Modifier.weight(1f))
                    ThemePreview(title = "深色", dark = true, active = isDarkSurface(), modifier = Modifier.weight(1f))
                }
            }
        }

        item(key = "note") {
            SectionCard {
                SectionTitle(title = "说明", subtitle = "关于谁跟谁走")
                Spacer(modifier = Modifier.height(10.dp))
                Caption("选择「跟随系统」时，系统切换深色模式，应用会自动跟着换。")
                Spacer(modifier = Modifier.height(6.dp))
                Caption("「浅色 / 深色」只影响本应用自身的界面，不改系统设置，也不影响桌面小组件之外的其他应用。")
                Spacer(modifier = Modifier.height(6.dp))
                Caption("访客打开的门户页面跟随访客自己的系统亮度，与这里的选择无关。")
            }
        }

        item(key = "footer") {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
                Text(
                    text = "深墨信号板在任何模式下都保持深色，它是这一版界面的锚点",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 明暗小样张：固定色值，不跟随当前主题，用来对比两种观感。 */
@Composable
private fun ThemePreview(
    title: String,
    dark: Boolean,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (dark) Color(0xFF0D1412) else Color(0xFFF3F5F3)
    val card = if (dark) Color(0xFF1B2724) else Color(0xFFFFFFFF)
    val line = if (dark) Color(0xFF2A3733) else Color(0xFFE2E9E6)
    val ink = if (dark) Color(0xFFE7EFEC) else Color(0xFF10201C)
    val muted = if (dark) Color(0xFF8FA8A1) else Color(0xFF6A7B76)
    val accent = if (dark) Color(0xFF62E2C6) else Color(0xFF0B6B5B)
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(bg)
            .border(
                if (active) 1.5.dp else 1.dp,
                if (active) accent else line,
                MaterialTheme.shapes.medium
            )
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(text = title, style = MaterialTheme.typography.labelSmall, color = muted)
        }
        Spacer(modifier = Modifier.height(7.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (dark) Color(0xFF10201C) else Color(0xFF10201C))
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                Box(modifier = Modifier.fillMaxWidth(0.5f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFDCEBE6)))
                Spacer(modifier = Modifier.height(4.dp))
                Box(modifier = Modifier.fillMaxWidth(0.75f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF7FA79C)))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(card)
                .border(1.dp, line, RoundedCornerShape(8.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(2.dp)).background(accent.copy(alpha = 0.6f)))
                Spacer(modifier = Modifier.width(6.dp))
                Box(modifier = Modifier.fillMaxWidth(0.6f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(ink.copy(alpha = 0.45f)))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (dark) "墨底亮字" else "浅底深字",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp),
            color = muted
        )
    }
}