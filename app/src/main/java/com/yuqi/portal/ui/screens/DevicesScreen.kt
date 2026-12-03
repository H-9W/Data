package com.yuqi.portal.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.yuqi.portal.session.SessionStatus
import com.yuqi.portal.ui.components.MetricColumn
import com.yuqi.portal.ui.components.MiniTrafficChart
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.StatusColors
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.chartColors
import com.yuqi.portal.ui.components.statusColors
import com.yuqi.portal.util.Formatters

@Composable
fun DevicesScreen(
    state: UiState,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onDisconnect: (String) -> Unit,
    onRename: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = statusColors()
    var renaming by remember { mutableStateOf<DeviceSnapshot?>(null) }
    val devices = remember(state.devices) {
        state.devices.sortedWith(
            compareByDescending<DeviceSnapshot> { it.online }
                .thenBy { statusRank(it.status) }
                .thenBy { it.name }
        )
    }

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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "在线 ${state.onlineCount} · 待审批 ${state.pendingCount}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = if (state.running) "监测中" else "门户已停止",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Text(
                text = "同时显示访客昵称与设备型号：昵称来自门户填写或管理员命名，型号由浏览器 UA 识别；热点本身不提供主机名。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (devices.isEmpty()) {
            item {
                SectionCard {
                    Text(
                        text = "暂无设备连接",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "访客连接热点并打开门户后，会显示在这里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(devices, key = { it.mac }) { device ->
            DeviceCard(
                device = device,
                colors = colors,
                onApprove = onApprove,
                onReject = onReject,
                onDisconnect = onDisconnect,
                onRename = { renaming = device }
            )
        }
    }
}

@Composable
private fun DeviceCard(
    device: DeviceSnapshot,
    colors: StatusColors,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onDisconnect: (String) -> Unit,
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
        device.status == SessionStatus.PENDING -> "待审批"
        device.status == SessionStatus.REJECTED -> "已拒绝"
        else -> "未登录"
    }

    SectionCard(modifier = Modifier.alpha(if (device.online) 1f else 0.65f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name.ifBlank { "未知设备" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (device.model.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "型号 ${device.model}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
            StatusPill(label = statusLabel, color = statusColor)
            IconButton(onClick = onRename, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "重命名设备",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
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

        when (device.status) {
            SessionStatus.PENDING -> ActionRow {
                ApproveButton(onClick = { onApprove(device.mac) }, color = colors.ok)
                RejectButton(onClick = { onReject(device.mac) }, color = colors.danger)
            }

            SessionStatus.APPROVED -> ActionRow {
                OutlinedButton(
                    onClick = { onDisconnect(device.mac) },
                    modifier = Modifier.height(38.dp),
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.warn),
                    border = BorderStroke(1.dp, colors.warn.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(text = "断开", fontWeight = FontWeight.SemiBold)
                }
            }

            SessionStatus.REJECTED -> ActionRow {
                ApproveButton(onClick = { onApprove(device.mac) }, color = colors.ok)
            }

            else -> ActionRow {
                ApproveButton(onClick = { onApprove(device.mac) }, color = colors.ok)
                RejectButton(onClick = { onReject(device.mac) }, color = colors.danger)
            }
        }
    }
}

@Composable
private fun ActionRow(content: @Composable () -> Unit) {
    Spacer(modifier = Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
private fun ApproveButton(onClick: () -> Unit, color: Color) {
    Button(
        onClick = onClick,
        modifier = Modifier.height(38.dp),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp)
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
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp)
    ) {
        Text(text = "拒绝", fontWeight = FontWeight.SemiBold)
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
