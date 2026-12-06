package com.yuqi.portal.ui.screens

import android.content.Context
import android.widget.Toast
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuqi.portal.core.ActivationMode
import com.yuqi.portal.core.PortalController
import com.yuqi.portal.core.UiState
import com.yuqi.portal.ui.components.HairlineDivider
import com.yuqi.portal.ui.components.PageHeader
import com.yuqi.portal.ui.components.PrimaryAction
import com.yuqi.portal.ui.components.RingGauge
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.SectionTitle
import com.yuqi.portal.ui.components.SoftButton
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.TrafficChart
import com.yuqi.portal.ui.components.chartColors
import com.yuqi.portal.ui.components.statusColors
import com.yuqi.portal.ui.theme.isDarkSurface
import com.yuqi.portal.ui.theme.tabNum
import com.yuqi.portal.util.Formatters

/**
 * 「实时」页：一屏看清运行状态、在线设备、速率与自检结果。
 *
 * 结构上刻意拆成若干只吃「窄参数」的小组件：状态没变的卡片不会跟着重组，
 * 图表也只在数据指纹变化时刷新。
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            PageHeader(
                title = "实时",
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

        item(key = "hero") { HeroCard(state = state) }

        item(key = "chart") { TrafficCard(state = state, active = active) }

        item(key = "visits") { RecentVisitsCard(state = state) }

        item(key = "check") {
            SelfCheckCard(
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
                container = if (state.running) statusColors().danger else MaterialTheme.colorScheme.primary,
                enabled = !state.starting,
                onClick = { if (state.running) onStop() else onStart() }
            )
        }

        item(key = "address") { PortalAddressCard(url = state.portalUrl) }
    }
}

/** 顶部主卡：渐变底、环形在线占比、上下行实时速率。 */
@Composable
private fun HeroCard(state: UiState) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val deep = lerp(primary, Color(0xFF00211C), if (isDarkSurface()) 0.55f else 0.30f)
    val brush = remember(primary, deep) {
        Brush.linearGradient(listOf(primary, deep))
    }
    val onHero = if (isDarkSurface()) Color(0xFF05231D) else Color.White
    val softOnHero = onHero.copy(alpha = 0.72f)
    val ratio = if (state.deviceCount > 0) {
        state.onlineCount.toFloat() / state.deviceCount.toFloat()
    } else {
        0f
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(brush)
                .padding(20.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.running) "门户运行中" else "门户未启动",
                            style = MaterialTheme.typography.titleLarge,
                            color = onHero
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.hotspot?.let { "${it.interfaceName} · ${it.gatewayIp}" }
                                ?: if (state.scanning) "正在检测热点…" else "未检测到热点",
                            style = MaterialTheme.typography.labelMedium,
                            color = softOnHero
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            RateText(label = "下载", value = Formatters.rate(state.totalDownBps), onHero = onHero, soft = softOnHero)
                            Spacer(modifier = Modifier.width(18.dp))
                            RateText(label = "上传", value = Formatters.rate(state.totalUpBps), onHero = onHero, soft = softOnHero)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    RingGauge(
                        progress = if (state.running) ratio else 0f,
                        size = 92.dp,
                        color = onHero,
                        trackColor = onHero.copy(alpha = 0.22f)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${state.onlineCount}",
                                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = tabNum),
                                color = onHero
                            )
                            Text(
                                text = "台在线",
                                style = MaterialTheme.typography.labelSmall,
                                color = softOnHero
                            )
                        }
                    }
                }

                if (state.hotspot == null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HeroBanner(
                        text = "请先在系统设置中开启个人热点，门户才能被访客访问",
                        color = onHero
                    )
                } else if (!state.firewallCapable) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HeroBanner(
                        text = if (state.activationMode == ActivationMode.SHIZUKU) {
                            "Shizuku 方式：门户与设备列表可用，iptables 拦截需要 Root"
                        } else {
                            "受限模式：自动弹窗与准入拦截不可用，访客可手动打开门户地址"
                        },
                        color = onHero
                    )
                }

                if (state.scanning && state.lastSampleAt == 0L) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "正在读取热点与设备状态…",
                        style = MaterialTheme.typography.labelSmall,
                        color = softOnHero
                    )
                }
            }
        }
    }
}

@Composable
private fun RateText(label: String, value: String, onHero: Color, soft: Color) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = soft)
        Spacer(modifier = Modifier.height(2.dp))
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
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = tabNum),
                fontWeight = FontWeight.SemiBold,
                color = onHero,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeroBanner(text: String, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = color.copy(alpha = 0.92f)
            )
        }
    }
}

/** 最近访问卡（1.3 新增）：谁在什么时候解析了哪个域名，点开设备详情可看全量。 */
@Composable
private fun RecentVisitsCard(state: UiState) {
    val names = remember(state.devices) {
        buildMap {
            for (device in state.devices) {
                if (device.mac.isNotBlank()) put(device.mac, device.name)
                if (device.ip.isNotBlank()) put("ip:${device.ip}", device.name)
            }
        }
    }
    SectionCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                SectionTitle(title = "最近访问", subtitle = "访客解析过的域名 · 仅域名，不含网页内容")
            }
            StatusPill(
                label = if (state.activityLog) "记录中" else "已关闭",
                color = if (state.activityLog) statusColors().ok else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (state.recentVisits.isEmpty()) {
            Text(
                text = if (state.activityLog) {
                    "还没有记录：访客打开网页或应用时，域名解析会出现在这里"
                } else {
                    "访问记录已关闭，可在「设置 · 认证与上网密码」里打开"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            state.recentVisits.forEachIndexed { index, visit ->
                if (index > 0) HairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = visit.host,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = tabNum),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = names[visit.key]?.ifBlank { "访客" } ?: "访客",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = Formatters.time(visit.at),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = tabNum),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TrafficCard(state: UiState, active: Boolean) {
    val (downColor, upColor) = chartColors()
    val empty = state.onlineCount == 0 || !state.running
    // 只在「在线且运行」时展示曲线，避免停止后残留的历史曲线还在浮动
    val down = if (empty) remember(state.downHistory.size) { state.downHistory.map { 0L } } else state.downHistory
    val up = if (empty) remember(state.upHistory.size) { state.upHistory.map { 0L } } else state.upHistory

    SectionCard(padding = 16.dp) {
        SectionTitle(title = "流量趋势", subtitle = "最近 2 分钟 · 每 2 秒采样")
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            LegendDot(color = downColor, label = "下载", value = Formatters.rate(state.totalDownBps))
            LegendDot(color = upColor, label = "上传", value = Formatters.rate(state.totalUpBps))
            Spacer(modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 运行中给一个与曲线同色的小圆点，暂停时变灰，状态一眼可辨
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.running) downColor
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        )
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (state.running) "实时" else "已暂停",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        TrafficChart(down = down, up = up, modifier = Modifier.fillMaxWidth(), active = active)
        Spacer(modifier = Modifier.height(4.dp))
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
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = tabNum),
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

/** 自检卡：六个关键环节 + 一行结论 + 重新检测 / 一键诊断。 */
@Composable
private fun SelfCheckCard(state: UiState, onDiagnose: () -> Unit, onRefresh: () -> Unit) {
    val colors = statusColors()
    val allOk = state.hotspot != null && state.firewallCapable && state.portalListening &&
        state.redirectMode != "none" && state.firewallInstalled &&
        (!state.dnsHijack || state.dnsReady) && state.portalProbeOk
    val hint = when {
        state.hotspot == null -> "未检测到热点：请先在系统设置中开启个人热点"
        state.activationMode == ActivationMode.SHIZUKU ->
            "Shizuku 用 shell 身份读取设备，不需要 root；iptables 写入需要 root，因此不拦截未认证设备"
        !state.firewallCapable -> "未授权 root：自动弹窗与拦截不可用，访客可手动访问门户地址"
        !state.portalListening -> "门户服务未运行：请点击下方按钮重新启动门户"
        state.portalListening && !state.portalProbeOk -> "门户端口在监听但本机请求无响应：可能被系统限制或端口被别的进程占住"
        state.redirectMode == "none" -> "80 端口劫持未生效：请检查 root 与 iptables nat 支持"
        state.dnsHijack && !state.dnsReady -> "DNS 引导未启用：上游无网络时可能不弹认证页"
        else -> "自检通过；若访客仍不弹窗，让其手动打开门户地址，或关闭「私有 DNS」后重试"
    }

    SectionCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "门户自检", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (allOk) "全部环节就绪" else "有环节需要处理",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(label = if (allOk) "就绪" else "需检查", color = if (allOk) colors.ok else colors.warn)
        }

        Spacer(modifier = Modifier.height(12.dp))
        CheckRow("热点", state.hotspot?.let { "${it.interfaceName} · ${it.gatewayIp}" } ?: "未检测到", state.hotspot != null)
        CheckRow("HTTP 门户", if (state.portalListening) "0.0.0.0:${state.port}" else "未运行", state.portalListening)
        CheckRow(
            "门户响应",
            when {
                !state.portalListening -> "未运行"
                state.portalProbeOk -> "GET /portal 成功 · ${state.portalProbeMs}ms"
                else -> "探测暂无响应"
            },
            state.portalListening && state.portalProbeOk
        )
        CheckRow(
            "80 端口劫持",
            when (state.redirectMode) {
                "REDIRECT" -> "REDIRECT 已生效"
                "DNAT" -> "DNAT 已生效"
                else -> "未生效"
            },
            state.redirectMode != "none"
        )
        CheckRow("准入规则", if (state.firewallInstalled) "已安装" else "未安装", state.firewallInstalled)
        if (state.dnsHijack) {
            CheckRow(
                "DNS 应答",
                when {
                    !state.dnsReady -> "未启用"
                    state.dnsProbeOk -> "A 查询成功 · ${state.dnsProbeMs}ms"
                    else -> "探测暂无应答"
                },
                state.dnsReady && state.dnsProbeOk
            )
        }
        CheckRow("检测方式", state.detectionSource.ifBlank { "—" }, true)

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.labelSmall,
            color = if (allOk) MaterialTheme.colorScheme.onSurfaceVariant else colors.warn
        )
        Spacer(modifier = Modifier.height(10.dp))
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

@Composable
private fun CheckRow(label: String, value: String, ok: Boolean) {
    val colors = statusColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (ok) colors.ok else colors.warn)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = if (ok) MaterialTheme.colorScheme.onSurface else colors.warn
        )
    }
}

/** 门户地址卡：等宽地址 + 复制，弱化成一个安静的入口。 */
@Composable
private fun PortalAddressCard(url: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    SectionCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "门户地址",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(5.dp))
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
