package com.yuqi.portal.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuqi.portal.core.ActivationMode
import com.yuqi.portal.core.PortalController
import com.yuqi.portal.core.UiState
import com.yuqi.portal.ui.components.Caption
import com.yuqi.portal.ui.components.CheckChip
import com.yuqi.portal.ui.components.HairlineDivider
import com.yuqi.portal.ui.components.MetricTile
import com.yuqi.portal.ui.components.Monogram
import com.yuqi.portal.ui.components.PageHeader
import com.yuqi.portal.ui.components.PanelHeader
import com.yuqi.portal.ui.components.PrimaryAction
import com.yuqi.portal.ui.components.RingGauge
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.SignalPanel
import com.yuqi.portal.ui.components.SoftButton
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.TrafficChart
import com.yuqi.portal.ui.components.chartColors
import com.yuqi.portal.ui.components.statusColors
import com.yuqi.portal.ui.theme.monoFamily
import com.yuqi.portal.ui.theme.tabNum
import com.yuqi.portal.util.AppResolver
import com.yuqi.portal.util.Formatters
import com.yuqi.portal.util.TimeAgo
import kotlinx.coroutines.delay

/**
 * 「实时」页（1.5.5 重排）。
 *
 * 自上而下是一条固定的阅读路径：
 * 深墨信号板（现在是什么状态）→ 四个指标格（关键数字）→ 流量趋势 →
 * 自检清单 → 主操作 → 门户地址 → 最近访问。面板编号 01–05 让顺序不必靠标题去解释。
 */
@Composable
fun DashboardScreen(
    controller: PortalController,
    onStart: () -> Unit,
    onStop: () -> Unit,
    active: Boolean = true
) {
    val state by controller.uiState.collectAsStateWithLifecycle()
    val colors = statusColors()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            PageHeader(
                title = "运行总览",
                index = "01",
                kicker = "实时监控",
                subtitle = "热点、门户与访客流量的当前状态"
            ) {
                StatusPill(
                    label = when {
                        state.starting -> "启动中"
                        state.running -> "运行中"
                        else -> "已停止"
                    },
                    color = when {
                        state.starting -> colors.warn
                        state.running -> colors.ok
                        else -> colors.neutral
                    }
                )
            }
        }

        item(key = "signal") { SignalPanelBlock(state = state) }

        if (state.selfDevice != null) {
            item(key = "self-tip") { SelfDeviceCard(ip = state.selfDevice!!.ip) }
        }

        item(key = "metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = "在线设备",
                        value = "${state.onlineCount}",
                        unit = "台",
                        footnote = "共 ${state.deviceCount} 台曾接入",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "待处理",
                        value = "${state.pendingCount}",
                        unit = "台",
                        footnote = if (state.pendingCount > 0) "等待放行" else "暂无申请",
                        tint = if (state.pendingCount > 0) colors.warn else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = "累计下行",
                        value = Formatters.bytes(state.totalDownBytes),
                        footnote = "本次统计",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "累计上行",
                        value = Formatters.bytes(state.totalUpBytes),
                        footnote = "本次统计",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item(key = "chart") { TrafficPanel(state = state, active = active) }

        item(key = "check") {
            SelfCheckPanel(
                state = state,
                onDiagnose = controller::diagnose,
                onRefresh = controller::refreshEnvironment
            )
        }

        item(key = "action") {
            PrimaryAction(
                text = when {
                    state.starting -> "正在启动…"
                    state.running -> "停止门户并恢复网络"
                    else -> "启动门户"
                },
                icon = when {
                    state.starting -> Icons.Filled.Refresh
                    state.running -> Icons.Filled.Close
                    else -> Icons.Filled.PlayArrow
                },
                container = if (state.running) colors.danger else MaterialTheme.colorScheme.primary,
                enabled = !state.starting,
                onClick = { if (state.running) onStop() else onStart() }
            )
        }

        item(key = "address") { PortalAddressPanel(url = state.portalUrl) }

        // 1.6：访问记录一直在后台聚合，但之前只有设备详情能看到；这里把最近几条直接摆到实时页
        item(key = "recent") { RecentVisitsPanel(state = state) }
    }
}

/**
 * 深墨信号板：门户状态 + 环形成功率 + 两路实时速率。
 * 这是整屏唯一一块深色区域，状态词用最大字号，其余信息都退到辅助层。
 */
@Composable
private fun SignalPanelBlock(state: UiState) {
    val onPanel = Color(0xFFE9F5F1)
    val soft = onPanel.copy(alpha = 0.62f)
    val ratio = if (state.deviceCount > 0) {
        state.onlineCount.toFloat() / state.deviceCount.toFloat()
    } else {
        0f
    }
    SignalPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "门户状态",
                    style = MaterialTheme.typography.labelSmall,
                    color = soft
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        state.starting -> "正在启动"
                        state.running -> "门户运行中"
                        else -> "门户未启动"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = onPanel,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = state.hotspot?.let { "${it.interfaceName} · ${it.gatewayIp}:${state.port}" }
                        ?: if (state.scanning) "正在检测热点…" else "未检测到热点",
                    style = MaterialTheme.typography.labelMedium,
                    color = soft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            RingGauge(
                progress = if (state.running) ratio else 0f,
                size = 78.dp,
                color = onPanel,
                trackColor = onPanel.copy(alpha = 0.16f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${state.onlineCount}",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = tabNum),
                        color = onPanel
                    )
                    Text(text = "在线", style = MaterialTheme.typography.labelSmall, color = soft)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(onPanel.copy(alpha = 0.14f)))
        Spacer(modifier = Modifier.height(14.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            RateBlock(
                label = "实时下行",
                value = Formatters.rate(state.totalDownBps),
                onPanel = onPanel,
                soft = soft,
                modifier = Modifier.weight(1f)
            )
            RateBlock(
                label = "实时上行",
                value = Formatters.rate(state.totalUpBps),
                onPanel = onPanel,
                soft = soft,
                modifier = Modifier.weight(1f)
            )
        }

        if (state.hotspot == null) {
            Spacer(modifier = Modifier.height(12.dp))
            PanelNote(
                text = "请先在系统设置中开启个人热点，门户才能被访客访问",
                color = onPanel
            )
        } else if (!state.firewallCapable) {
            Spacer(modifier = Modifier.height(12.dp))
            PanelNote(
                text = if (state.activationMode == ActivationMode.SHIZUKU) {
                    "Shizuku 方式：门户与设备列表可用，拦截未认证设备需要 Root"
                } else {
                    "受限模式：自动弹窗与准入拦截不可用，访客可手动打开门户地址"
                },
                color = onPanel
            )
        }
    }
}

@Composable
private fun RateBlock(
    label: String,
    value: String,
    onPanel: Color,
    soft: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = soft)
        Spacer(modifier = Modifier.height(4.dp))
        // 数值每 2 秒换一次：淡入 + 轻微上滑，读数不再是硬跳
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically { it / 5 }) togetherWith
                    (fadeOut(tween(120)) + slideOutVertically { -it / 5 })
            },
            contentAlignment = Alignment.BottomStart,
            label = "rateValue"
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = tabNum),
                fontWeight = FontWeight.SemiBold,
                color = onPanel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PanelNote(text: String, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 11.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = color.copy(alpha = 0.9f),
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.3.sp),
                color = color.copy(alpha = 0.9f)
            )
        }
    }
}

/**
 * 本机连接自己热点的提示。
 * 这种拓扑下本机既是 AP 又是客户端，设备列表里会多出一台“自己”，这里把它标清楚。
 */
@Composable
private fun SelfDeviceCard(ip: String) {
    SectionCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "本机也连接了这个热点",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Caption("设备列表里的 $ip 就是本设备，它的流量会同时计入热点统计")
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(label = "本设备", color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun TrafficPanel(state: UiState, active: Boolean) {
    val (downColor, upColor) = chartColors()
    val empty = state.onlineCount == 0 || !state.running
    // 只在「在线且运行」时展示曲线，避免停止后残留的历史曲线还在浮动
    val down = if (empty) remember(state.downHistory.size) { state.downHistory.map { 0L } } else state.downHistory
    val up = if (empty) remember(state.upHistory.size) { state.upHistory.map { 0L } } else state.upHistory

    SectionCard(padding = 16.dp) {
        PanelHeader(index = "02", title = "流量趋势", subtitle = "最近 2 分钟 · 每 2 秒采样") {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(
                        if (state.running) downColor
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (state.running) "实时" else "已暂停",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(color = downColor, label = "下载", value = Formatters.rate(state.totalDownBps))
            LegendDot(color = upColor, label = "上传", value = Formatters.rate(state.totalUpBps))
        }
        Spacer(modifier = Modifier.height(8.dp))
        TrafficChart(down = down, up = up, modifier = Modifier.fillMaxWidth(), active = active)
        Spacer(modifier = Modifier.height(10.dp))
        // 1.5.6：曲线下面的读数从「只有累计」补成「峰值 / 均值」，不开新面板也能看出波动幅度
        val downPeak = down.maxOrNull() ?: 0L
        val upPeak = up.maxOrNull() ?: 0L
        val downAvg = if (down.isEmpty()) 0L else down.sum() / down.size
        val upAvg = if (up.isEmpty()) 0L else up.sum() / up.size
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            TrendReadout(color = downColor, label = "下载", peak = downPeak, avg = downAvg, modifier = Modifier.weight(1f))
            TrendReadout(color = upColor, label = "上传", peak = upPeak, avg = upAvg, modifier = Modifier.weight(1f))
        }
        HairlineDivider(modifier = Modifier.padding(vertical = 9.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "累计 ↓ ${Formatters.bytes(state.totalDownBytes)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = tabNum),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "累计 ↑ ${Formatters.bytes(state.totalUpBytes)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = tabNum),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 一条曲线的峰值与均值：左侧色点定色，右侧两行等宽数字。 */
@Composable
private fun TrendReadout(
    color: Color,
    label: String,
    peak: Long,
    avg: Long,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(color.copy(alpha = 0.85f))
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = "$label 峰值 ${Formatters.rate(peak)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = tabNum),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = "均值 ${Formatters.rate(avg)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = tabNum),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = tabNum),
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

/** 自检面板：六个关键环节排成两列芯片，结论与操作放在下方。 */
@Composable
private fun SelfCheckPanel(state: UiState, onDiagnose: () -> Unit, onRefresh: () -> Unit) {
    val colors = statusColors()
    val allOk = state.hotspot != null && state.firewallCapable && state.portalListening &&
        state.redirectMode != "none" && state.firewallInstalled &&
        (!state.dnsHijack || state.dnsReady) && state.portalProbeOk
    val hint = when {
        state.hotspot == null -> "未检测到热点：请先在系统设置中开启个人热点"
        state.activationMode == ActivationMode.SHIZUKU ->
            "Shizuku 用 shell 身份读取设备，不需要 root；拦截未认证设备需要 root"
        !state.firewallCapable -> "未授权 root：自动弹窗与拦截不可用，访客可手动访问门户地址"
        !state.portalListening -> "门户服务未运行：可用下方按钮重新启动门户"
        state.portalListening && !state.portalProbeOk -> "端口在监听但本机请求无响应：可能被系统限制或端口被占用"
        state.redirectMode == "none" -> "80 端口劫持未生效：请检查 root 与 iptables nat 支持"
        state.dnsHijack && !state.dnsReady -> "DNS 引导未启用：上游无网络时可能不弹认证页"
        else -> "自检通过；若访客仍不弹窗，让其手动打开门户地址，或关闭「私有 DNS」后重试"
    }
    val hot = state.hotspot?.let { "${it.interfaceName} · ${it.gatewayIp}" } ?: "未检测到"
    val probe = when {
        !state.portalListening -> "未运行"
        state.portalProbeOk -> "成功 · ${state.portalProbeMs}ms"
        else -> "无响应"
    }
    val redirect = when (state.redirectMode) {
        "REDIRECT" -> "REDIRECT"
        "DNAT" -> "DNAT"
        else -> "未生效"
    }

    SectionCard(padding = 16.dp) {
        PanelHeader(index = "03", title = "门户自检", subtitle = if (allOk) "全部环节就绪" else "有环节需要处理") {
            StatusPill(label = if (allOk) "就绪" else "需检查", color = if (allOk) colors.ok else colors.warn)
        }

        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CheckChip("热点", hot, state.hotspot != null, Modifier.weight(1f))
                CheckChip("HTTP 门户", if (state.portalListening) "0.0.0.0:${state.port}" else "未运行", state.portalListening, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CheckChip("门户响应", probe, state.portalListening && state.portalProbeOk, Modifier.weight(1f))
                CheckChip("80 端口", redirect, state.redirectMode != "none", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CheckChip("准入规则", if (state.firewallInstalled) "已安装" else "未安装", state.firewallInstalled, Modifier.weight(1f))
                CheckChip(
                    "DNS 应答",
                    when {
                        !state.dnsHijack -> "已关闭"
                        !state.dnsReady -> "未启用"
                        state.dnsProbeOk -> "成功 · ${state.dnsProbeMs}ms"
                        else -> "无应答"
                    },
                    !state.dnsHijack || (state.dnsReady && state.dnsProbeOk),
                    Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CheckChip("检测方式", state.detectionSource.ifBlank { "—" }, true, Modifier.weight(1f))
                CheckChip("采样间隔", "${state.sampleIntervalMs / 1000} 秒", true, Modifier.weight(1f))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = if (allOk) MaterialTheme.colorScheme.onSurfaceVariant else colors.warn
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(
                text = if (state.scanning) "检测中…" else "重新检测热点",
                onClick = onRefresh,
                enabled = !state.scanning,
                color = MaterialTheme.colorScheme.primary
            )
            SoftButton(
                text = "一键诊断",
                onClick = onDiagnose,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 门户地址：等宽地址 + 复制。 */
@Composable
private fun PortalAddressPanel(url: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    SectionCard(padding = 16.dp) {
        PanelHeader(index = "04", title = "门户地址", subtitle = "访客在浏览器里打开这个地址即可认证")
        Spacer(modifier = Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = url.ifBlank { "开启热点后自动生成" },
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.SemiBold,
                    color = if (url.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            SoftButton(
                text = "复制",
                enabled = url.isNotBlank(),
                onClick = {
                    clipboard.setText(AnnotatedString(url))
                    toast(context, "门户地址已复制")
                }
            )
        }
    }
}

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}


// ---------------- 最近访问（1.6） ----------------

/**
 * 最近访问：把一直算着、但只有设备详情能看到的访问记录摆到实时页。
 *
 * 每行是「应用名 + 域名 + 哪个设备 + 多久之前」，最多六条。
 * 关闭访问记录时不假装没数据，直接说明是关着的，并提示去哪个页面打开。
 */
@Composable
private fun RecentVisitsPanel(state: UiState) {
    val colors = statusColors()
    val visits = state.recentVisits.take(6)

    SectionCard(padding = 16.dp) {
        PanelHeader(
            index = "05",
            title = "最近访问",
            subtitle = if (state.activityLog) "访客正在访问的域名 · 按时间倒序" else "访问记录已关闭"
        ) {
            StatusPill(
                label = if (state.activityLog) "${state.activityTotal} 条" else "已关闭",
                color = if (state.activityLog) colors.neutral else colors.warn,
                dot = false
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            !state.activityLog -> {
                Text(
                    text = "「认证与密码 → 访问记录」关闭后，只统计流量、不记录域名。打开后这里会显示访客去过哪里。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            visits.isEmpty() -> {
                Text(
                    text = if (state.running) {
                        "还没有解析到访客的域名。访客打开网页后，这里会按时间列出最近几条。"
                    } else {
                        "门户未运行，暂时没有新的访问记录。启动门户并让访客连上热点后即可看到。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            else -> {
                // 1.6.1：面板停留在屏幕上时每 30 秒自己走一格，避免一直显示最初的「刚刚」
                val now by produceState(System.currentTimeMillis()) {
                    while (true) {
                        delay(30_000L)
                        value = System.currentTimeMillis()
                    }
                }
                visits.forEachIndexed { index, visit ->
                    if (index > 0) {
                        HairlineDivider(modifier = Modifier.padding(vertical = 9.dp))
                    }
                    RecentVisitRow(
                        host = visit.host,
                        at = visit.at,
                        deviceName = state.devices.firstOrNull {
                            it.mac == visit.key || it.ip == visit.key
                        }?.name ?: "未知设备",
                        now = now
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentVisitRow(
    host: String,
    at: Long,
    deviceName: String,
    now: Long
) {
    // 域名 → 应用名要扫一遍规则库，按 host 记忆，采样刷新时不再重复解析
    val app = remember(host) { runCatching { AppResolver.resolve(host) }.getOrNull() }
    val appName = app?.name ?: "未识别应用"

    Row(verticalAlignment = Alignment.CenterVertically) {
        Monogram(name = appName, online = true, size = 30.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = appName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = host,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = monoFamily,
                    letterSpacing = 0.1.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = TimeAgo.format(at, now),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = tabNum),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = deviceName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

