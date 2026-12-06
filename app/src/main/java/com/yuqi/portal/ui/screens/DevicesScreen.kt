package com.yuqi.portal.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import com.yuqi.portal.ui.components.SectionTitle
import com.yuqi.portal.ui.components.SettingRow
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuqi.portal.core.DeviceSnapshot
import com.yuqi.portal.core.PortalController
import com.yuqi.portal.core.UiState
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.session.SessionStatus
import com.yuqi.portal.ui.components.EmptyHint
import com.yuqi.portal.ui.components.HairlineDivider
import com.yuqi.portal.ui.components.MiniTrafficChart
import com.yuqi.portal.ui.components.PageHeader
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.SegmentedPill
import com.yuqi.portal.ui.components.SoftButton
import com.yuqi.portal.ui.components.StatBlock
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.StatusColors
import com.yuqi.portal.ui.components.chartColors
import com.yuqi.portal.ui.components.statusColors
import com.yuqi.portal.ui.theme.isDarkSurface
import com.yuqi.portal.ui.theme.tabNum
import com.yuqi.portal.util.AppResolver
import com.yuqi.portal.util.Formatters

private enum class DeviceFilter(val label: String) {
    ALL("全部"),
    ONLINE("在线"),
    PENDING("待处理"),
    APPROVED("已放行")
}

/**
 * 「权限」页：访客准入的统一入口。
 *
 * 待处理设备排在最前并用主色描边强调；卡片只吃 [DeviceSnapshot]，
 * 未发生变化的设备不会跟着每秒的采样一起重组。
 */
@Composable
fun DevicesScreen(
    controller: PortalController,
    onClearOffline: () -> Unit
) {
    val state by controller.uiState.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<DeviceSnapshot?>(null) }
    var removing by remember { mutableStateOf<DeviceSnapshot?>(null) }
    var filterIndex by remember { mutableIntStateOf(0) }
    val passwordMode = state.authMode == AuthMode.PASSWORD

    val allDevices = remember(state.devices) {
        state.devices.sortedWith(
            compareByDescending<DeviceSnapshot> { it.status == SessionStatus.PENDING }
                .thenByDescending { it.online }
                .thenBy { statusRank(it.status) }
                .thenBy { it.name }
        )
    }
    val filters = remember(passwordMode) {
        DeviceFilter.entries.map { if (it == DeviceFilter.PENDING && passwordMode) "待登录" else it.label }
    }
    val devices = remember(allDevices, filterIndex) {
        when (DeviceFilter.entries[filterIndex]) {
            DeviceFilter.ALL -> allDevices
            DeviceFilter.ONLINE -> allDevices.filter { it.online }
            DeviceFilter.PENDING -> allDevices.filter {
                it.status == SessionStatus.PENDING || (passwordMode && it.online && it.status == null)
            }
            DeviceFilter.APPROVED -> allDevices.filter { it.status == SessionStatus.APPROVED }
        }
    }
    val pending = remember(allDevices) { allDevices.count { it.status == SessionStatus.PENDING } }
    val approved = remember(allDevices) { allDevices.count { it.status == SessionStatus.APPROVED } }
    val offlineCount = remember(allDevices) { allDevices.count { !it.online } }
    // 只按「分钟」变化：在线时长本来以分钟展示，这样卡片不会因为每 2 秒重新取时间而全部重组
    val nowMinute = System.currentTimeMillis() / 60_000L

    // 设备详情是二级页：点某台设备滑进去，返回键 / 返回手势退回列表。
    // 用 AnimatedContent 而不是再套一层 HorizontalPager：主界面本来就是横向分页，
    // 嵌套分页会跟主页手势抢方向，这里改成整页平移，冲突为零。
    var selectedMac by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = selectedMac != null) { selectedMac = null }
    renaming?.let { device ->
        RenameDeviceDialog(
            device = device,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                controller.renameDevice(device.mac, name)
                renaming = null
            }
        )
    }

    removing?.let { device ->
        AlertDialog(
            onDismissRequest = { removing = null },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(text = "移除该设备？") },
            text = {
                Text(
                    text = "${device.name.ifBlank { device.ip }} 将从列表中移除，同时撤销它的上网授权。" +
                        "设备下次打开门户并认证时会再次出现。",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    controller.removeDevice(device.mac)
                    removing = null
                }) {
                    Text(text = "移除", color = statusColors().danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) { Text(text = "取消") }
            }
        )
    }

    AnimatedContent(
        targetState = selectedMac,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally(tween(260)) { it } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(260)) { -it / 4 } + fadeOut(tween(180)))
            } else {
                (slideInHorizontally(tween(260)) { -it / 4 } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(260)) { it } + fadeOut(tween(180)))
            }
        },
        label = "device-detail"
    ) { mac ->
        val selected = allDevices.firstOrNull { it.mac == mac }
        if (mac != null) {
            DeviceDetailPage(
                controller = controller,
                device = selected,
                nowMinute = nowMinute,
                onBack = { selectedMac = null }
            )
            return@AnimatedContent
        }
        LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            PageHeader(title = "权限", subtitle = "访客准入、在线状态与流量明细") {
                if (pending > 0) {
                    StatusPill(label = "$pending 待处理", color = statusColors().warn)
                }
            }
        }

        item(key = "summary") {
            SummaryCard(
                total = allDevices.size,
                online = state.onlineCount,
                pending = pending,
                approved = approved,
                running = state.running,
                passwordMode = passwordMode,
                filters = filters,
                filterIndex = filterIndex,
                onFilter = { filterIndex = it },
                offlineCount = offlineCount,
                onClearOffline = onClearOffline
            )
        }

        if (devices.isEmpty()) {
            item(key = "empty") {
                SectionCard {
                    EmptyHint(
                        icon = Icons.Filled.Person,
                        title = if (allDevices.isEmpty()) "暂无设备连接" else "当前筛选下没有设备",
                        description = if (allDevices.isEmpty()) {
                            if (!state.shellReady) {
                                "当前激活方式未就绪（${state.shellStatus}），只能依靠门户请求发现设备。" +
                                    "请到「设置 · 激活与权限」完成授权后重试。"
                            } else {
                                "访客连接热点并打开门户后会自动出现在这里；" +
                                    "若一直不出现，请到实时页查看「门户自检」。"
                            }
                        } else {
                            "切换到「全部」即可查看其它设备。"
                        }
                    )
                }
            }
        }

        items(devices, key = { it.mac }) { device ->
            // 设备上下线时整张卡片淡入淡出、顺次挪位，列表不会“闪一下”
            Box(modifier = Modifier.animateItem()) {
                // 点卡片进详情：内部按钮（允许/拒绝等）会先吃掉点击，互不影响
                Column(modifier = Modifier.clickable { selectedMac = device.mac }) {
                    DeviceCard(
                        device = device,
                        nowMinute = nowMinute,
                        passwordMode = passwordMode,
                        isSelf = device.ip.isNotBlank() && device.ip in state.selfIps,
                        onApprove = controller::approve,
                        onReject = controller::reject,
                        onDisconnect = controller::disconnect,
                        onRemove = { removing = device },
                        onRename = { renaming = device }
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun SummaryCard(
    total: Int,
    online: Int,
    pending: Int,
    approved: Int,
    running: Boolean,
    passwordMode: Boolean,
    filters: List<String>,
    filterIndex: Int,
    onFilter: (Int) -> Unit,
    offlineCount: Int,
    onClearOffline: () -> Unit
) {
    val colors = statusColors()
    SectionCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatBlock(label = "在线", value = "$online", modifier = Modifier.weight(1f), valueColor = colors.ok)
            StatBlock(
                label = if (passwordMode) "待登录" else "待处理",
                value = "$pending",
                modifier = Modifier.weight(1f),
                valueColor = if (pending > 0) colors.warn else MaterialTheme.colorScheme.onSurface
            )
            StatBlock(label = "已放行", value = "$approved", modifier = Modifier.weight(1f))
            StatBlock(label = "设备", value = "$total", modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))
        SegmentedPill(
            options = filters,
            selectedIndex = filterIndex,
            onSelect = onFilter
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    running && passwordMode -> "密码模式：访客登录成功即放行，列表每 2 秒刷新"
                    running -> "审批模式：新设备需在这里放行后才能上网"
                    else -> "门户已停止，仅展示当前识别到的设备"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (offlineCount > 0) {
                SoftButton(
                    text = "清理离线 $offlineCount",
                    onClick = onClearOffline,
                    color = colors.warn
                )
            }
        }
    }
}

@Composable
private fun DeviceCard(
    device: DeviceSnapshot,
    nowMinute: Long,
    passwordMode: Boolean,
    isSelf: Boolean,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onDisconnect: (String) -> Unit,
    onRemove: () -> Unit,
    onRename: () -> Unit
) {
    val colors = statusColors()
    val (downColor, upColor) = chartColors()
    val pendingRow = device.status == SessionStatus.PENDING && !passwordMode
    val statusColor = when {
        !device.online -> colors.neutral
        device.status == SessionStatus.APPROVED -> colors.ok
        device.status == SessionStatus.PENDING -> colors.warn
        device.status == SessionStatus.REJECTED -> colors.danger
        else -> colors.neutral
    }
    val statusLabel = when {
        !device.online -> "离线"
        device.status == SessionStatus.APPROVED -> "已放行"
        device.status == SessionStatus.PENDING -> if (passwordMode) "待登录" else "待审批"
        device.status == SessionStatus.REJECTED -> "已拒绝"
        else -> "未登录"
    }
    val now = nowMinute * 60_000L
    val accessTime = when {
        device.online && device.onlineSince > 0 ->
            "接入 ${Formatters.dateTime(device.onlineSince)} · 已在线 ${Formatters.duration(now - device.onlineSince)}"
        device.lastSeen > 0 -> "最后在线 ${Formatters.dateTime(device.lastSeen)}"
        device.firstSeen > 0 -> "首次发现 ${Formatters.dateTime(device.firstSeen)}"
        else -> "接入时间未知"
    }
    val displayTitle = if (isSelf) {
        "本设备 · " + device.name.ifBlank { device.ip }
    } else if (device.model.isNotBlank() && device.model != device.name) {
        "${device.name} · ${device.model}"
    } else {
        device.name.ifBlank { "未知设备" }
    }
    val avatarColor = if (device.online) statusColor else colors.neutral
    val initial = remember(displayTitle) {
        displayTitle.trim().firstOrNull()?.uppercase() ?: "?"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (device.online) 1f else 0.66f),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (pendingRow) colors.warn.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDarkSurface()) 0.55f else 0.85f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(avatarColor.copy(alpha = if (isDarkSurface()) 0.22f else 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = avatarColor
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${device.ip} · ${Formatters.maskMac(device.mac)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (isSelf) {
                    StatusPill(label = "本机", color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                StatusPill(label = statusLabel, color = statusColor)
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = accessTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                StatBlock(
                    label = "下载",
                    value = Formatters.rate(device.downBps),
                    modifier = Modifier.weight(1f),
                    valueColor = downColor,
                    valueStyle = MaterialTheme.typography.titleMedium
                )
                StatBlock(
                    label = "上传",
                    value = Formatters.rate(device.upBps),
                    modifier = Modifier.weight(1f),
                    valueColor = upColor,
                    valueStyle = MaterialTheme.typography.titleMedium
                )
                StatBlock(
                    label = "累计流量",
                    value = Formatters.bytes(device.totalDown + device.totalUp),
                    modifier = Modifier.weight(1.2f),
                    valueStyle = MaterialTheme.typography.titleMedium
                )
            }

            if (device.online && device.downHistory.size > 1) {
                Spacer(modifier = Modifier.height(8.dp))
                MiniTrafficChart(down = device.downHistory, up = device.upHistory)
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 本机自己：断开 / 移除都会打断自己的网络，这里只保留改名，其余入口不显示
                if (isSelf) {
                    Text(
                        text = "本机设备 · 已跳过断开与移除",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    when (device.status) {
                    SessionStatus.PENDING -> {
                        // 共享密码模式由访客自己登录放行，管理端不再提供「允许 / 拒绝」
                        if (!passwordMode) {
                            SoftButton(
                                text = "允许",
                                onClick = { onApprove(device.mac) },
                                modifier = Modifier.weight(1f),
                                color = colors.ok
                            )
                            SoftButton(
                                text = "拒绝",
                                onClick = { onReject(device.mac) },
                                modifier = Modifier.weight(1f),
                                color = colors.danger
                            )
                        } else {
                            Text(
                                text = "等待访客在门户输入密码",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    SessionStatus.APPROVED -> {
                        SoftButton(
                            text = "断开连接",
                            onClick = { onDisconnect(device.mac) },
                            modifier = Modifier.weight(1f),
                            color = colors.warn
                        )
                    }

                    SessionStatus.REJECTED -> {
                        SoftButton(
                            text = "改为允许",
                            onClick = { onApprove(device.mac) },
                            modifier = Modifier.weight(1f),
                            color = colors.ok
                        )
                    }

                    else -> {
                        SoftButton(
                            text = "允许",
                            onClick = { onApprove(device.mac) },
                            modifier = Modifier.weight(1f),
                            color = colors.ok
                        )
                        SoftButton(
                            text = "拒绝",
                            onClick = { onReject(device.mac) },
                            modifier = Modifier.weight(1f),
                            color = colors.danger
                        )
                    }
                    }
                }
                IconAction(
                    icon = Icons.Filled.Edit,
                    description = "重命名",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onRename
                )
                if (!isSelf) {
                    IconAction(
                        icon = Icons.Filled.Delete,
                        description = "移除",
                        tint = colors.danger,
                        onClick = onRemove
                    )
                }
            }
        }
    }
}

/** 小圆形图标按钮，避免 Material 默认 48dp 的触摸目标把卡片撑高。 */
@Composable
private fun IconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDarkSurface()) 0.6f else 0.9f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun statusRank(status: SessionStatus?): Int = when (status) {
    SessionStatus.PENDING -> 0
    SessionStatus.APPROVED -> 1
    SessionStatus.REJECTED -> 2
    null -> 3
}

@Composable
private fun RenameDeviceDialog(
    device: DeviceSnapshot,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(device.mac) {
        mutableStateOf(if (device.name.startsWith("设备-")) "" else device.name)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(text = "自定义名称") },
        text = {
            Column {
                Text(
                    text = "为 ${device.ip} 设置显示名称，留空则使用访客填写的昵称或默认名称。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 24) text = it },
                    singleLine = true,
                    label = { Text(text = "自定义名称") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim()) }) { Text(text = "保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = "取消") }
        }
    )
}

/**
 * 设备详情（1.3 新增的二级页）。
 *
 * 进来先看「用了多少流量」，再看「连上之后解析了哪些域名」，
 * 底部保留允许 / 拒绝 / 断开 / 重命名 / 移除这些原有操作。
 */
@Composable
private fun DeviceDetailPage(
    controller: PortalController,
    device: DeviceSnapshot?,
    nowMinute: Long,
    onBack: () -> Unit
) {
    val colors = statusColors()
    if (device == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = "设备已离线或已移除", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                SoftButton(text = "返回列表", onClick = onBack, color = MaterialTheme.colorScheme.primary)
            }
        }
        return
    }

    val state by controller.uiState.collectAsStateWithLifecycle()
    val isSelf = device.ip.isNotBlank() && device.ip in state.selfIps
    val entries = remember(device.mac, device.ip, state.activityVersion, state.activityLog) {
        controller.activityFor(device)
    }
    val appCount = remember(entries) {
        entries.map { AppResolver.resolve(it.host)?.name ?: "未识别应用" }.distinct().size
    }
    val (downColor, upColor) = chartColors()
    val onlineMinutes = if (device.online && device.onlineSince > 0) {
        ((nowMinute * 60_000L) - device.onlineSince).coerceAtLeast(0L) / 60_000L
    } else {
        0L
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "head") {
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
                    Text(
                        text = if (isSelf) "本设备 · " + device.name.ifBlank { device.ip } else device.name.ifBlank { device.ip },
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOf(device.model, device.ip).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isSelf) {
                    StatusPill(label = "本机", color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                StatusPill(
                    label = when {
                        !device.online -> "离线"
                        device.status == SessionStatus.APPROVED -> "已放行"
                        device.status == SessionStatus.REJECTED -> "已拒绝"
                        else -> "待处理"
                    },
                    color = when {
                        !device.online -> colors.neutral
                        device.status == SessionStatus.APPROVED -> colors.ok
                        device.status == SessionStatus.REJECTED -> colors.danger
                        else -> colors.warn
                    }
                )
            }
        }

        if (isSelf) {
            item(key = "self-tip") {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "这是本机（本设备）",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "本机既开启了热点，又连上了这个热点，所以它也出现在访客列表里；" +
                                    "它的流量会同时计入本机统计，请勿当作陌生设备断开。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item(key = "traffic") {
            SectionCard(padding = 16.dp) {
                SectionTitle(title = "流量用量", subtitle = "本次会话累计 · 每 2 秒采样")
                Spacer(modifier = Modifier.height(12.dp))
                Row {
                    StatBlock(
                        label = "下载",
                        value = Formatters.bytes(device.totalDown),
                        modifier = Modifier.weight(1f),
                        valueColor = downColor
                    )
                    StatBlock(
                        label = "上传",
                        value = Formatters.bytes(device.totalUp),
                        modifier = Modifier.weight(1f),
                        valueColor = upColor
                    )
                    StatBlock(
                        label = "合计",
                        value = Formatters.bytes(device.totalUp + device.totalDown),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                MiniTrafficChart(
                    down = device.downHistory,
                    up = device.upHistory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                HairlineDivider()
                DetailRow("实时速率", "↓ ${Formatters.rate(device.downBps)} · ↑ ${Formatters.rate(device.upBps)}")
                DetailRow("在线时长", if (device.online) "${onlineMinutes} 分钟" else "已离线")
                DetailRow("接入时间", if (device.firstSeen > 0) Formatters.dateTime(device.firstSeen) else "—")
                DetailRow("最后在线", if (device.lastSeen > 0) Formatters.dateTime(device.lastSeen) else "—")
                DetailRow("MAC", device.mac)
            }
        }

        item(key = "activity") {
            SectionCard(padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionTitle(
                            title = "访问记录",
                            subtitle = if (state.activityLog) {
                                "共 ${entries.size} 个域名 · ${appCount} 个应用 · 来自 DNS 解析"
                            } else {
                                "访问记录已在设置里关闭"
                            }
                        )
                    }
                    StatusPill(
                        label = if (state.activityLog) "记录中" else "已关闭",
                        color = if (state.activityLog) colors.ok else colors.neutral
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "应用与包名按域名推断；多个应用共用的 CDN 域名会显示为对应平台服务（如腾讯 / 字节跳动），不会硬指成某一个应用。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (entries.isEmpty()) {
                    Text(
                        text = if (state.activityLog) {
                            "还没有记录。访客打开网页或应用时，域名解析会出现在这里；" +
                                "只记录域名，看不到具体页面内容。"
                        } else {
                            "去「设置 · 认证与上网密码 · 访客访问记录」打开后即可记录。"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    entries.take(40).forEachIndexed { index, entry ->
                        if (index > 0) HairlineDivider()
                        val app = remember(entry.host) { AppResolver.resolve(entry.host) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = app?.name ?: "未识别应用",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    if (app != null) {
                                        StatusPill(label = "推断", color = colors.warn)
                                    }
                                }
                                Text(
                                    text = entry.host,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${app?.packageName ?: "—"} · 最近 ${Formatters.time(entry.lastAt)} · ${entry.count} 次",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = tabNum),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (entries.size > 40) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "只展示最近 40 个域名，共 ${entries.size} 个",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "actions") {
            SectionCard {
                if (device.status != SessionStatus.APPROVED) {
                    SettingRow(
                        icon = Icons.Filled.CheckCircle,
                        iconTint = colors.ok,
                        title = "允许上网",
                        subtitle = "放行该设备并写入授权名单",
                        onClick = { controller.approve(device.mac) }
                    )
                    HairlineDivider()
                }
                if (device.status == SessionStatus.APPROVED) {
                    SettingRow(
                        icon = Icons.Filled.Warning,
                        iconTint = colors.warn,
                        title = "撤销放行",
                        subtitle = "立即切断该设备的外网访问",
                        onClick = { controller.reject(device.mac) }
                    )
                    HairlineDivider()
                }
                if (device.online) {
                    SettingRow(
                        icon = Icons.Filled.Refresh,
                        iconTint = colors.neutral,
                        title = "断开连接",
                        subtitle = "让该设备回到待审批状态",
                        onClick = { controller.disconnect(device.mac) }
                    )
                    HairlineDivider()
                }
                SettingRow(
                    icon = Icons.Filled.Edit,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "重命名",
                    subtitle = "只改显示名称，按 MAC 记住",
                    onClick = { controller.renameDevice(device.mac, device.name) }
                )
                HairlineDivider()
                SettingRow(
                    icon = Icons.Filled.Delete,
                    iconTint = colors.danger,
                    title = "从列表移除",
                    subtitle = "同时撤销授权，下次认证会重新出现",
                    onClick = { controller.removeDevice(device.mac) }
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = tabNum),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}