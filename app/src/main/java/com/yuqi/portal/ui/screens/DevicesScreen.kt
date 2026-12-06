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
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
                DeviceCard(
                    device = device,
                    nowMinute = nowMinute,
                    passwordMode = passwordMode,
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
    val displayTitle = if (device.model.isNotBlank() && device.model != device.name) {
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
                IconAction(
                    icon = Icons.Filled.Edit,
                    description = "重命名",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onRename
                )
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
