package com.yuqi.portal

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.yuqi.portal.ui.theme.isDarkSurface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.yuqi.portal.core.PortalController
import com.yuqi.portal.service.PortalService
import com.yuqi.portal.ui.components.PrimaryAction
import com.yuqi.portal.ui.components.SoftButton
import com.yuqi.portal.ui.components.UpdatePrompt
import com.yuqi.portal.ui.components.statusColors
import com.yuqi.portal.ui.screens.DashboardScreen
import com.yuqi.portal.ui.screens.DevicesScreen
import com.yuqi.portal.ui.screens.SettingsScreen
import com.yuqi.portal.update.UpdateManager
import com.yuqi.portal.ui.theme.YuqiPortalTheme
import com.yuqi.portal.ui.theme.isDarkSurface
import com.yuqi.portal.ui.theme.yuqiBackgroundBrush

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // init() 内部全部是 IO 线程任务：主线程只做一次对象获取，首帧不被任何 su / dumpsys 阻塞
        PortalController.get(this).init()
        // 1.5.1：启动后异步问一次 GitHub Releases，失败静默（不打扰正在用热点的人）
        UpdateManager.check(this, auto = true)
        val activity = this
        setContent {
            // 1.6：外观模式由用户决定，根主题只订阅这一条轻量流，采样不会带着整棵树重组
            val themeMode by PortalController.get(this).themeMode.collectAsStateWithLifecycle()
            val dark = themeMode.isDark(isSystemInDarkTheme())
            // 强制浅色 / 深色时系统栏图标要跟着翻色，否则深色界面顶上一排黑色图标会看不见。
            // 1.6.1：直接用 Activity 拿 window，不再从 LocalView.context 里 as? Activity——
            // 那里可能套着 ContextWrapper，转换失败就会静默什么都不做。
            val rootView = LocalView.current
            SideEffect {
                val controller = WindowCompat.getInsetsController(activity.window, rootView)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
            YuqiPortalTheme(darkTheme = dark) {
                PortalApp(controller = PortalController.get(this))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        PortalController.get(this).setUiVisible(true)
    }

    override fun onPause() {
        PortalController.get(this).setUiVisible(false)
        super.onPause()
    }
}

private enum class PortalTab(val label: String, val icon: ImageVector) {
    Live("实时", Icons.Filled.Home),
    Access("权限", Icons.Filled.List),
    Settings("设置", Icons.Filled.Settings)
}

@Composable
private fun PortalApp(controller: PortalController) {
    val context = LocalContext.current
    // 只订阅轻量事件与角标：每 2 秒的采样不会让根布局重组
    val events by controller.events.collectAsStateWithLifecycle()
    val badge by controller.pendingBadge.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val tabs = PortalTab.entries
    // 分页容器：三页横向排列，左右滑动即可切换，底部导航的选中块跟随手指移动
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    // 连续点导航时只认最后一次：先把上一段翻页动画取消，避免多次点击排成一队互相拉扯
    var navJob by remember { mutableStateOf<Job?>(null) }
    // 应用退到后台时同样挂起图表动画，不在看不见的地方继续吃帧
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val animationsAllowed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(events.message) {
        val message = events.message ?: return@LaunchedEffect
        controller.dismissMessage()
        snackbarHostState.showSnackbar(message)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(yuqiBackgroundBrush())
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                PortalDock(
                    pagerState = pagerState,
                    pendingBadge = badge,
                    onSelect = { index ->
                        navJob?.cancel()
                        navJob = scope.launch {
                            pagerState.animateScrollToPage(
                                index,
                                animationSpec = tween(300, easing = FastOutSlowInEasing)
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            // 分页常驻：三页都保持组合状态，滑动时直接就是画好的页面，不需要现场构建。
            // 左右滑动与点击底部导航是同一套状态，所以两种操作都能用、且互相同步。
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                beyondViewportPageCount = tabs.size - 1,
                pageSpacing = 0.dp,
                // 一次手势最多翻一页：轻扫不会一下甩过两页，落点更稳
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    pagerSnapDistance = PagerSnapDistance.atMost(1)
                )
            ) { index ->
                // 每页单独成层：滑动时只是平移已渲染好的图层，不必每帧重新记录整页绘制指令
                Box(modifier = Modifier.fillMaxSize().graphicsLayer()) {
                    when (tabs[index]) {
                        PortalTab.Live -> DashboardScreen(
                            controller = controller,
                            onStart = { PortalService.start(context) },
                            onStop = { PortalService.stop(context) },
                            // 只有实时页在前台、且应用在前台时才跑图表动画
                            active = animationsAllowed && pagerState.currentPage == index
                        )

                        PortalTab.Access -> DevicesScreen(
                            controller = controller,
                            onClearOffline = controller::clearOfflineDevices
                        )

                        PortalTab.Settings -> SettingsScreen(controller = controller)
                    }
                }
            }
        }

        events.newDevice?.let { alert ->
            NewDeviceDialog(
                title = alert.title,
                summary = alert.summary.ifBlank { "未知设备" },
                ip = alert.ip,
                onAllow = {
                    controller.approve(alert.mac)
                    controller.dismissNewDevice()
                },
                onReject = {
                    controller.reject(alert.mac)
                    controller.dismissNewDevice()
                },
                onLater = controller::dismissNewDevice
            )
        }

        // 1.5.1：自动检查到新版本时，在任何页面都能就地提示、下载、安装
        UpdatePrompt()
    }
}

/**
 * 悬浮式底部导航。
 *
 * 选中块是一块独立的滑块，其横向位移直接由分页的滚动偏移算出（走 graphicsLayer 的绘制阶段，
 * 拖动过程中不做重组），因此手指滑动页面时，底部高亮会同步跟着走——这就是「滑动按键」的观感。
 */
@Composable
private fun PortalDock(
    pagerState: PagerState,
    pendingBadge: Int,
    onSelect: (Int) -> Unit
) {
    val spacing = 6.dp
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var dockDrag by remember { mutableFloatStateOf(-1f) }
    // 手势回调在 pointerInput 里长期存活，直接读 pagerState.currentPage 会拿到旧值；
    // 用 rememberUpdatedState 保证每次落位判断用的都是当前真实页
    val currentPage by rememberUpdatedState(pagerState.currentPage)
    val iconRowHeight = 52.dp
    val iconRowShape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // 抓握条：提示这条导航本身可以按住横滑，也给悬浮块一个落点
            Box(
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .size(width = 34.dp, height = 3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f))
            )
            val glassShape = RoundedCornerShape(26.dp)
            val dark = isDarkSurface()
            val glass = MaterialTheme.colorScheme.surface
            // 悬浮玻璃：半透明材质 + 柔和高光边，没有粗黑投影
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(glassShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                glass.copy(alpha = if (dark) 0.74f else 0.94f),
                                glass.copy(alpha = if (dark) 0.48f else 0.72f)
                            )
                        )
                    )
                    .border(
                        1.dp,
                        Color.White.copy(alpha = if (dark) 0.16f else 0.85f),
                        glassShape
                    )
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                ) {
                    val itemWidth = (maxWidth - spacing * (PortalTab.entries.size - 1)) / PortalTab.entries.size
                    val stepPx = with(LocalDensity.current) { (itemWidth + spacing).toPx() }

                    val itemWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
                    Box(
                        modifier = Modifier
                            .offset {
                                // 位置在摆放阶段算，不参与重组：拖动时每帧只挪这一小块
                                val page = if (dockDrag >= 0f) dockDrag
                                else pagerState.currentPage + pagerState.currentPageOffsetFraction
                                IntOffset((page * stepPx).roundToInt(), 0)
                            }
                            .width(itemWidth)
                            .height(iconRowHeight)
                            .clip(iconRowShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkSurface()) 0.40f else 0.26f),
                                        MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkSurface()) 0.22f else 0.14f)
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkSurface()) 0.35f else 0.30f),
                                iconRowShape
                            )
                    )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    PortalTab.entries.forEachIndexed { index, tab ->
                        DockItem(
                            tab = tab,
                            selected = index == pagerState.currentPage,
                            badge = if (tab == PortalTab.Access) pendingBadge else 0,
                            onClick = { onSelect(index) }
                        )
                    }
                }

                // 整条导航都能按住横滑：选中块跟着手指走，松手落到最近一页
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .pointerInput(PortalTab.entries.size, stepPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                val count = PortalTab.entries.size
                                fun positionOf(x: Float): Float =
                                    ((x - itemWidthPx / 2f) / stepPx).coerceIn(0f, (count - 1).toFloat())
                                val tracker = VelocityTracker()
                                val startX = down.position.x
                                var lastX = startX
                                var dragging = false
                                // 跨过一格就给一次轻微触感，横滑时手上有“咔哒”的段落感
                                var lastBucket = positionOf(startX).roundToInt()
                                // 轻点不挪高亮：只有真正拖动时才让选中块跟手，点按保持原位再动画落位
                                tracker.addPosition(down.uptimeMillis, down.position)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    lastX = change.position.x
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    if (!dragging && abs(lastX - startX) > viewConfiguration.touchSlop) dragging = true
                                    if (dragging) {
                                        val pos = positionOf(lastX)
                                        dockDrag = pos
                                        val bucket = pos.roundToInt()
                                        if (bucket != lastBucket) {
                                            lastBucket = bucket
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        change.consume()
                                    }
                                }
                                val base = (if (dragging) dockDrag else positionOf(startX)).roundToInt()
                                // 快速一挥（约 300dp/s 以上）直接多走一格，慢拖仍按落点就近吸附
                                val vx = if (dragging) tracker.calculateVelocity().x else 0f
                                val flingStep = when {
                                    vx > 900f -> 1
                                    vx < -900f -> -1
                                    else -> 0
                                }
                                val target = (base + flingStep).coerceIn(0, count - 1)
                                if (target != currentPage) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                dockDrag = -1f
                                // 和点按走同一条入口：先取消上一段翻页动画，横滑与连点不会互相抢
                                onSelect(target)
                            }
                        }
                )
            }
            }
        }
    }
}

@Composable
private fun RowScope.DockItem(
    tab: PortalTab,
    selected: Boolean,
    badge: Int,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
        animationSpec = tween(200),
        label = "dockItemTint"
    )
    Box(
        modifier = Modifier
            .weight(1f)
            .height(52.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
                if (badge > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(start = 11.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                            .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    )
                }
            }
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = tab.label,
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.2.sp, fontSize = 12.sp),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = tint
            )
        }
    }
}

/** 新设备提示：大圆角弹层，设备名与 IP 分层展示。 */
@Composable
private fun NewDeviceDialog(
    title: String,
    summary: String,
    ip: String,
    onAllow: () -> Unit,
    onReject: () -> Unit,
    onLater: () -> Unit
) {
    val colors = statusColors()
    Dialog(onDismissRequest = onLater) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.warn.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = colors.warn,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "IP  $ip",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(18.dp))
                PrimaryAction(text = "允许上网", onClick = onAllow)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SoftButton(
                        text = "拒绝",
                        onClick = onReject,
                        modifier = Modifier.weight(1f),
                        color = colors.danger
                    )
                    SoftButton(
                        text = "稍后",
                        onClick = onLater,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}





