package com.yuqi.portal.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yuqi.portal.core.DeviceSnapshot
import com.yuqi.portal.core.UiState
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.session.SessionStatus
import com.yuqi.portal.ui.components.MetricColumn
import com.yuqi.portal.ui.components.MiniTrafficChart
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.StatusColors
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.chartColors
import com.yuqi.portal.ui.components.statusColors
import com.yuqi.portal.util.Formatters

private enum class DeviceFilter(val label: String) {
    ALL("全部"),
    ONLINE("在线"),
    PENDING("待审批"),
    APPROVED("已放行")
}

@Composable
fun DevicesScreen(
    state: UiState,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onDisconnect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onClearOffline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = statusColors()
    var renaming by remember { mutableStateOf<DeviceSnapshot?>(null) }
    var removing by remember { mutableStateOf<DeviceSnapshot?>(null) }
    var filter by remember { mutableStateOf(DeviceFilter.ALL) }

    val allDevices = remember(state.devices) {
        state.devices.sortedWith(
            compareByDescending<DeviceSnapshot> { it.online }
                .thenBy { statusRank(it.status) }
                .thenBy { it.name }
        )
    }
    val devices = remember(allDevices, filter) {
        when (filter) {
            DeviceFilter.ALL -> allDevices
            DeviceFilter.ONLINE -> allDevices.filter { it.online }
            DeviceFilter.PENDING -> allDevices.filter { it.status == SessionStatus.PENDING }
            DeviceFilter.APPROVED -> allDevices.filter { it.status == SessionStatus.APPROVED }
        }
    }
    val offlineCount = remember(allDevices) { allDevices.count { !it.online } }
    val now = System.currentTimeMillis()

    renaming?.let { device ->
        RenameDeviceDialog(
            device = device,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                onRename(device.mac, name)
                renaming = null
            }
        )
    }

    removing?.let { device ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(text = "移除该设备？") },
            text = {
                Text(
                    text = "${device.name.ifBlank { device.ip }} 将从列表中移除，同时撤销它的上网授权。" +
                        "设备下次重新打开门户并认证时会再次出现。",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemove(device.mac)
                        removing = null
                    }
                ) {
                    Text(text = "移除", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) {
                    Text(text = "取消")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.authMode == AuthMode.PASSWORD) {
                                "设备 ${allDevices.size} · 在线 ${state.onlineCount} · 密码模式登录即放行"
                            } else {
                                "设备 ${allDevices.size} · 在线 ${state.onlineCount} · 待审批 ${state.pendingCount}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (state.running) {
                                "门户运行中，列表每 2 秒刷新一次"
                            } else {
                                "门户已停止，仅展示当前识别到的设备"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (offlineCount > 0) {
                        TextButton(onClick = onClearOffline) {
                            Text(text = "清理离线", color = colors.warn)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeviceFilter.entries.forEach { option ->
                        FilterChip(
                            selected = filter == option,
                            onClick = { filter = option },
                            label = {
                                Text(
                                    text = when (option) {
                                        DeviceFilter.ALL -> "${option.label} ${allDevices.size}"
                                        DeviceFilter.ONLINE -> "${option.label} ${allDevices.count { it.online }}"
                                        DeviceFilter.PENDING -> {
                                            val label = if (state.authMode == AuthMode.PASSWORD) "待登录" else option.label
                                            "$label ${allDevices.count { it.status == SessionStatus.PENDING }}"
                                        }
                                        DeviceFilter.APPROVED -> "${option.label} ${allDevices.count { it.status == SessionStatus.APPROVED }}"
                                    }
                                )
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "设备名按「访客昵称 · 设备型号」显示，例如「小明 · iPhone」；昵称由访客在门户填写。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (devices.isEmpty()) {
            item {
                SectionCard {
                    Text(
                        text = if (allDevices.isEmpty()) "暂无设备连接" else "当前筛选下没有设备",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (allDevices.isEmpty()) {
                            if (!state.shellReady) {
                                "当前激活方式未就绪（${state.shellStatus}），只能靠门户请求发现设备。" +
                                    "请到设置页完成授权后重试。"
                            } else {
                                "访客连接热点并打开门户后会自动出现在这里；若一直不出现，请到仪表盘查看「门户自检」，" +
                                    "或让对方手动打开门户地址。"
                            }
                        } else {
                            "切换到「全部」可以查看其它设备。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(devices, key = { it.mac }) { device ->
            DeviceCard(
                device = device,
                now = now,
                colors = colors,
                passwordMode = state.authMode == AuthMode.PASSWORD,
                onApprove = onApprove,
                onReject = onReject,
                onDisconnect = onDisconnect,
                onRemove = { removing = device },
                onRename = { renaming = device }
            )
        }
    }
}

@Composable
private fun DeviceCard(
    device: DeviceSnapshot,
    now: Long,
    colors: StatusColors,
    passwordMode: Boolean,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onDisconnect: (String) -> Unit,
    onRemove: () -> Unit,
    onRename: () -> Unit
) {
    val (downColor, upColor) = chartColors()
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

    SectionCard(modifier = Modifier.alpha(if (device.online) 1f else 0.65f)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${device.ip} · ${Formatters.maskMac(device.mac)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(label = statusLabel, color = statusColor)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onRename, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "重命名设备",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "移除设备",
                    tint = colors.danger
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = accessTime,
            style = MaterialTheme.typography.labelMedium,
            color = if (device.online) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            MetricColumn(
                label = "↓ 下载",
                value = Formatters.rate(device.downBps),
                modifier = Modifier.weight(1f),
                valueColor = downColor
            )
            MetricColumn(
                label = "↑ 上传",
                value = Formatters.rate(device.upBps),
                modifier = Modifier.weight(1f),
                valueColor = upColor
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "累计 ↓ ${Formatters.bytes(device.totalDown)} · ↑ ${Formatters.bytes(device.totalUp)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        MiniTrafficChart(down = device.downHistory, up = device.upHistory)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (device.status) {
                SessionStatus.PENDING -> {
                    // 共享密码模式由访客自己登录放行，管理端不再提供「允许/拒绝」
                    if (!passwordMode) {
                        ApproveButton(onClick = { onApprove(device.mac) }, color = colors.ok)
                        RejectButton(onClick = { onReject(device.mac) }, color = colors.danger)
                    }
                }

                SessionStatus.APPROVED -> {
                    OutlinedButton(
                        onClick = { onDisconnect(device.mac) },
                        modifier = Modifier.height(38.dp),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.warn),
                        border = BorderStroke(1.dp, colors.warn.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text(text = "断开", fontWeight = FontWeight.SemiBold)
                    }
                }

                SessionStatus.REJECTED -> {
                    ApproveButton(onClick = { onApprove(device.mac) }, color = colors.ok)
                }

                else -> {
                    ApproveButton(onClick = { onApprove(device.mac) }, color = colors.ok)
                    RejectButton(onClick = { onReject(device.mac) }, color = colors.danger)
                }
            }
            RemoveButton(onClick = onRemove, color = colors.danger)
        }
    }
}

@Composable
private fun ApproveButton(onClick: () -> Unit, color: Color) {
    Button(
        onClick = onClick,
        modifier = Modifier.height(38.dp),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(text = "允许", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RejectButton(onClick: () -> Unit, color: Color) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.height(38.dp),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(text = "拒绝", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RemoveButton(onClick: () -> Unit, color: Color) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.height(38.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Delete,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = color
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = "移除", color = color, fontWeight = FontWeight.Medium)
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
        title = { Text(text = "自定义名称") },
        text = {
            Column {
                Text(
                    text = "为 ${device.ip} 设置自定义名称（昵称），留空则显示访客填写的内容或默认名称。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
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
            TextButton(onClick = { onConfirm(text.trim()) }) {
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
