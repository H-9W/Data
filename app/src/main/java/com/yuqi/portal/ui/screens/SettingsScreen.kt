package com.yuqi.portal.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuqi.portal.BuildConfig
import com.yuqi.portal.core.UiState
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.statusColors

private const val GITHUB_URL = "https://github.com/H-9W/Data"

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
    modifier: Modifier = Modifier
) {
    val colors = statusColors()
    val uriHandler = LocalUriHandler.current
    var showPasswordDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showStopConfirm by remember { mutableStateOf(false) }

    var ifaceText by remember { mutableStateOf(state.overrideIface) }
    var gatewayText by remember { mutableStateOf(state.overrideGateway) }
    LaunchedEffect(state.overrideIface) { ifaceText = state.overrideIface }
    LaunchedEffect(state.overrideGateway) { gatewayText = state.overrideGateway }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "当前版本",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(label = BuildConfig.VERSION_NAME, color = colors.ok)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "本次更新",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                UpdateLine("在线设备为 0 时，速率曲线归零，不再残留浮动")
                UpdateLine("门户页面升级：打开更快、小屏与键盘适配更好")
                UpdateLine("设置页新增 GitHub 仓库入口，可直接查看源码与更新")
                UpdateLine("启动门户提速：先开放门户，再后台应用拦截规则")
                UpdateLine("设备卡片支持两行名称，长机型名不再被截断")
                UpdateLine("内置机型库覆盖 Android 10–17，显示小米/红米/一加等原厂名称")
            }
        }

        item {
            SectionCard {
                Text(
                    text = "开源地址",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "门户源码、版本记录与最新安装包都在 GitHub 上。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { runCatching { uriHandler.openUri(GITHUB_URL) } }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "H-9W/Data",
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
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "打开 GitHub 仓库",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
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
                        "访客输入统一密码即可上网。"
                    } else {
                        "访客提交申请后，需在本页设备列表中放行。"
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
                        state.dnsReady -> "运行中：已放行设备的 DNS 会自动绕过引导，不影响正常上网。"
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
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "清空所有授权",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showClearConfirm = true }) {
                        Text(text = "清空", color = colors.danger)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "停止门户并恢复网络",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showStopConfirm = true }) {
                        Text(text = "停止", color = colors.warn)
                    }
                }
            }
        }

        item {
            SectionCard {
                Text(
                    text = "使用说明",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                UsageLine("1", "需在 Magisk / KernelSU 中授予本应用 root 权限。")
                UsageLine("2", "在系统设置中手动开启个人热点，门户会读取热点接口与网关。")
                UsageLine("3", "访客连接热点后系统会自动弹出认证页；未弹出时可让对方手动打开仪表盘上的门户地址。")
                UsageLine("4", "不弹认证页排查：确认 root → 仪表盘「门户自检」→ 让对方关闭私有 DNS / VPN 后重连。")
                UsageLine("5", "无 root 时自动弹窗与拦截不可用，设备统计也可能不完整。")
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
                    Spacer(modifier = Modifier.weight(1f))
                    StatusPill(
                        label = if (state.running) "运行中" else "已停止",
                        color = if (state.running) colors.ok else colors.neutral
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                val recent = state.logs.takeLast(20)
                if (recent.isEmpty()) {
                    Text(
                        text = "暂无日志",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = recent.joinToString("\n"),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
private fun UsageLine(index: String, text: String) {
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
