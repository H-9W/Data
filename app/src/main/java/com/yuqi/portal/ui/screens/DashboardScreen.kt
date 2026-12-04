package com.yuqi.portal.ui.screens

import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yuqi.portal.core.ActivationMode
import com.yuqi.portal.core.UiState
import com.yuqi.portal.ui.components.MetricColumn
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.TrafficMpChart
import com.yuqi.portal.ui.components.chartColors
import com.yuqi.portal.ui.components.statusColors
import com.yuqi.portal.util.Formatters

@Composable
fun DashboardScreen(
    state: UiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRefresh: () -> Unit,
    onDiagnose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = statusColors()
    val (downColor, upColor) = chartColors()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        label = if (state.firewallCapable) "${state.activationMode.label} 已授权" else "受限模式",
                        color = if (state.firewallCapable) colors.ok else colors.warn
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    val hotspot = state.hotspot
                    if (hotspot != null) {
                        Text(
                            text = "${hotspot.interfaceName} · ${hotspot.gatewayIp}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "未检测到热点",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.danger
                        )
                    }
                }
                if (state.hotspot == null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    AlertBanner(
                        text = "请先在系统设置中开启个人热点",
                        color = colors.danger
                    )
                } else if (!state.firewallCapable || !state.iptablesReady) {
                    Spacer(modifier = Modifier.height(10.dp))
                    AlertBanner(
                        text = if (state.activationMode == ActivationMode.SHIZUKU) {
                            "Shizuku 模式：设备与门户正常，iptables 拦截不可用（需要 root）"
                        } else {
                            "受限模式：自动弹窗与拦截不可用，访客可手动访问门户地址"
                        },
                        color = colors.warn
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !state.scanning,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = if (state.scanning) "检测中…" else "重新检测热点")
                }
            }
        }

        item {
            val allOk = state.hotspot != null && state.firewallCapable && state.portalListening &&
                state.redirectMode != "none" && state.firewallInstalled &&
                (!state.dnsHijack || state.dnsReady)
            val hint = when {
                state.hotspot == null -> "未检测到热点：请先在系统设置中开启个人热点"
                state.activationMode == ActivationMode.SHIZUKU ->
                    "Shizuku 模式用 shell 身份读取设备，不需要 root；iptables 写入需要 root，因此不会拦截未认证设备"
                !state.firewallCapable -> "未授权 root：自动弹窗与拦截不可用，访客可手动访问门户地址"
                !state.portalListening -> "门户服务未运行：请在下方重新启动门户"
                state.redirectMode == "none" -> "80 端口劫持未生效：请检查 root 与 iptables nat 支持"
                state.dnsHijack && !state.dnsReady -> "DNS 引导未启用：上游无网络时可能不弹认证页"
                else -> "自检通过；若访客仍不弹窗，让其手动打开门户地址，或关闭「私有 DNS」后重试"
            }
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "门户自检",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    StatusPill(
                        label = if (allOk) "就绪" else "需检查",
                        color = if (allOk) colors.ok else colors.warn
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                CheckRow(
                    label = "热点",
                    value = state.hotspot?.let { "${it.interfaceName} · ${it.gatewayIp}" } ?: "未检测到",
                    ok = state.hotspot != null
                )
                CheckRow(
                    label = "HTTP 门户",
                    value = if (state.portalListening) "0.0.0.0:${state.port}" else "未运行",
                    ok = state.portalListening
                )
                CheckRow(
                    label = "80 端口劫持",
                    value = when (state.redirectMode) {
                        "REDIRECT" -> "REDIRECT 已生效"
                        "DNAT" -> "DNAT 已生效"
                        else -> "未生效"
                    },
                    ok = state.redirectMode != "none"
                )
                CheckRow(
                    label = "准入规则",
                    value = if (state.firewallInstalled) "已安装" else "未安装",
                    ok = state.firewallInstalled
                )
                if (state.dnsHijack) {
                    CheckRow(
                        label = "DNS 引导",
                        value = if (state.dnsReady) "已启用" else "未启用",
                        ok = state.dnsReady
                    )
                }
                CheckRow(
                    label = "检测方式",
                    value = state.detectionSource.ifBlank { "—" },
                    ok = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (allOk) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        colors.warn
                    }
                )
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = onDiagnose,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    Text(text = "一键诊断（写入日志）")
                }
            }
        }

        item {
            SectionCard {
                Text(
                    text = "在线设备",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${state.onlineCount}",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "台",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    StatusPill(
                        label = if (state.running) "门户运行中" else "门户已停止",
                        color = if (state.running) colors.ok else colors.neutral
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    MetricColumn(
                        label = "下载速率",
                        value = Formatters.rate(state.totalDownBps),
                        modifier = Modifier.weight(1f),
                        valueColor = downColor
                    )
                    MetricColumn(
                        label = "上传速率",
                        value = Formatters.rate(state.totalUpBps),
                        modifier = Modifier.weight(1f),
                        valueColor = upColor
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    MetricColumn(
                        label = "累计下载",
                        value = Formatters.bytes(state.totalDownBytes),
                        modifier = Modifier.weight(1f)
                    )
                    MetricColumn(
                        label = "累计上传",
                        value = Formatters.bytes(state.totalUpBytes),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                TrafficMpChart(
                    // 在线设备为 0（或门户已停止）时强制归零，避免残留历史曲线继续「浮动」
                    down = if (state.onlineCount == 0 || !state.running) state.downHistory.map { 0L } else state.downHistory,
                    up = if (state.onlineCount == 0 || !state.running) state.upHistory.map { 0L } else state.upHistory,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            val running = state.running
            val starting = state.starting
            Button(
                onClick = { if (running) onStop() else onStart() },
                enabled = !starting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (running) colors.danger else MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = when {
                        starting -> Icons.Filled.Refresh
                        running -> Icons.Filled.Close
                        else -> Icons.Filled.PlayArrow
                    },
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        starting -> "正在启动…"
                        running -> "停止门户"
                        else -> "启动门户"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        item {
            SectionCard {
                Text(
                    text = "门户地址",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = state.portalUrl.ifBlank { "开启热点后自动生成" },
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.portalUrl.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(state.portalUrl))
                        toast(context, "门户地址已复制")
                    },
                    enabled = state.portalUrl.isNotBlank(),
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(text = "复制地址")
                }
            }
        }
    }
}

@Composable
private fun CheckRow(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
            // 接口名、网关、候选列表都可能较长，允许换行，避免内容被省略号截断
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AlertBanner(text: String, color: Color) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = color.copy(alpha = 0.12f),
        contentColor = color,
        border = BorderStroke(1.dp, color.copy(alpha = 0.25f))
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
