package com.yuqi.portal.ui.screens

import android.content.Context
import android.content.Intent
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
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuqi.portal.BuildConfig
import com.yuqi.portal.core.ActivationMode
import com.yuqi.portal.core.PortalController
import com.yuqi.portal.core.SettingsView
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.ui.components.Caption
import com.yuqi.portal.ui.components.GitHubMark
import com.yuqi.portal.ui.components.HairlineDivider
import com.yuqi.portal.ui.components.IconTile
import com.yuqi.portal.ui.components.PageHeader
import com.yuqi.portal.ui.components.PrimaryAction
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.SectionTitle
import com.yuqi.portal.ui.components.SegmentedPill
import com.yuqi.portal.ui.components.SettingRow
import com.yuqi.portal.ui.components.SoftButton
import com.yuqi.portal.ui.components.StatBlock
import com.yuqi.portal.ui.components.StatusPill
import com.yuqi.portal.ui.components.statusColors
import com.yuqi.portal.ui.theme.isDarkSurface
import com.yuqi.portal.ui.theme.tabNum
import com.yuqi.portal.util.AppResolver
import com.yuqi.portal.util.DataExport
import com.yuqi.portal.util.Formatters
import kotlinx.coroutines.delay
import java.io.File

// ---------------- 导出 ----------------

/**
 * 导出数据（1.3.1 新增）。
 *
 * 只在本机生成一份 HTML：设备流量、在线状态、访问过的域名与推断应用。
 * 写入「下载/域启」，不申请存储权限（Android 10+ 走 MediaStore）。
 */
@Composable
internal fun ExportPage(
    controller: PortalController,
    onPreview: (String) -> Unit,
    onBack: () -> Unit
) {
    val state by controller.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<DataExport.Result?>(null) }
    var lastHtml by remember { mutableStateOf<String?>(null) }
    var justExported by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val colors = statusColors()

    fun previewRef(ref: String) {
        if (busy) return
        busy = true
        scope.launch {
            val html = withContext(Dispatchers.IO) {
                runCatching {
                    if (ref.startsWith("content://")) {
                        context.contentResolver.openInputStream(ref.toUri())
                            ?.bufferedReader()
                            ?.use { it.readText() }
                    } else {
                        val file = File(ref)
                        if (file.isFile) file.readText() else null
                    }
                }.getOrNull()
            }
            busy = false
            if (html.isNullOrBlank()) {
                Toast.makeText(context, "报告文件已不存在，请重新导出", Toast.LENGTH_SHORT).show()
            } else {
                onPreview(html)
            }
        }
    }

    SubPage(title = "导出数据", subtitle = "设备流量与访问记录 · HTML 报告", onBack = onBack) {
        item(key = "intro") {
            SectionCard {
                SectionTitle(title = "报告内容", subtitle = "本机生成，不上传任何服务器")
                Spacer(modifier = Modifier.height(10.dp))
                InfoRow("设备", "${state.devices.size} 台", true)
                InfoRow("访问记录", "${state.activityTotal} 条 · ${state.dnsHosts} 个域名", state.activityTotal > 0)
                InfoRow("记录开关", if (state.activityLog) "已开启" else "已关闭", state.activityLog)
                InfoRow(
                    "统计起点",
                    if (state.statsSince > 0) Formatters.dateTime(state.statsSince) else "尚未开始统计",
                    state.statsSince > 0
                )
                InfoRow("输出格式", "单文件 HTML · 自带样式", true)
            }
        }

        item(key = "action") {
            SectionCard(padding = 16.dp) {
                Text(
                    text = "导出会为每台设备写入上下行流量、在线状态与接入时间，并列出该设备访问过的域名、" +
                        "推断的应用名和包名。报告可直接用浏览器打开或转发保存。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                PrimaryAction(
                    text = if (busy) "正在生成报告…" else "导出为 HTML",
                    enabled = !busy,
                    icon = Icons.Filled.Share,
                    onClick = {
                        if (busy) return@PrimaryAction
                        busy = true
                        scope.launch {
                            // 1.3.5：生成与写入都兜住，异常只落到结果卡里提示，不让它冒泡把应用带崩
                            val outcome = withContext(Dispatchers.IO) {
                                runCatching {
                                    val html = DataExport.buildHtml(state, controller::activityFor)
                                    html to DataExport.save(context, html)
                                }.getOrElse { error ->
                                    null to DataExport.Result(
                                        false,
                                        "生成失败：${error.message ?: error.javaClass.simpleName}"
                                    )
                                }
                            }
                            val html = outcome.first
                            val saved = outcome.second
                            result = saved
                            lastHtml = if (saved.ok) html else null
                            busy = false
                            if (saved.ok && html != null) {
                                val ref = saved.uri?.toString() ?: saved.filePath
                                justExported = ref
                                controller.rememberExport(ref, saved.location)
                            }
                            Toast.makeText(
                                context,
                                if (saved.ok) "已导出到 ${saved.location}" else "导出失败：${saved.location}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                )
            }
        }

        result?.let { saved ->
            item(key = "result") {
                SectionCard {
                    SectionTitle(
                        title = if (saved.ok) "导出完成" else "导出失败",
                        subtitle = if (saved.ok) "可以直接在应用内预览，不必去文件管理器查找" else "请检查存储空间后重试"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = saved.location,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (saved.ok) colors.ok else colors.danger
                    )
                    if (saved.ok && saved.bytes > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "文件大小 ${Formatters.bytes(saved.bytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (saved.ok) {
                        Spacer(modifier = Modifier.height(12.dp))
                        PrimaryAction(
                            text = "查看 HTML 报告",
                            enabled = !busy,
                            icon = Icons.Filled.Info,
                            onClick = {
                                val html = lastHtml
                                if (html != null) {
                                    onPreview(html)
                                } else {
                                    previewRef(saved.uri?.toString() ?: saved.filePath.orEmpty())
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        // 1.3.5：导出后可以直接交给浏览器或聊天工具，不必先去文件管理器找
                        SoftButton(
                            text = "用其他应用打开",
                            color = MaterialTheme.colorScheme.primary,
                            enabled = !busy,
                            onClick = {
                                val intent = DataExport.viewIntent(context, saved)
                                if (intent == null) {
                                    Toast.makeText(context, "报告地址已失效，请重新导出", Toast.LENGTH_SHORT).show()
                                } else {
                                    val launched = runCatching { context.startActivity(intent) }.isSuccess
                                    if (!launched) {
                                        Toast.makeText(
                                            context,
                                            "没有可打开 HTML 的应用，请到「下载/域启」查看",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // 刚导出的那一份已经在上面「导出完成」卡里给了入口，这里不再重复一次
        state.lastExportRef?.takeIf { it != justExported }?.let { ref ->
            item(key = "last") {
                SectionCard {
                    SectionTitle(title = "上次导出的报告", subtitle = "保留在本机，可直接预览")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        // 1.4：老记录没有「给人看的位置」，按引用反查可读文件名，别把 content:// 露给用户
                        text = state.lastExportLabel ?: ref.let { DataExport.labelFor(context, it) },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    PrimaryAction(
                        text = "查看上次报告",
                        enabled = !busy,
                        icon = Icons.Filled.Info,
                        onClick = { previewRef(ref) }
                    )
                }
            }
        }

        item(key = "clear") {
            SectionCard {
                SectionTitle(title = "清除本次数据", subtitle = "清空后从下一次采样重新累计")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "会清空当前设备列表、上下行流量与访问记录，保留已导出的 HTML 文件、" +
                        "设备授权和全部设置。适合「这一轮统计完、下一轮重新开始」的场景。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                SoftButton(
                    text = "清除本次数据",
                    color = colors.danger,
                    onClick = { if (!busy) confirmClear = true }
                )
            }
        }

        item(key = "note") {
            SectionCard {
                SectionTitle(title = "说明", subtitle = "关于隐私与准确性")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "应用名与包名按域名特征库推断：能确定归属的显示具体应用，" +
                        "共用 CDN（如 qq.com、snssdk.com、alicdn.com）会显示为对应平台服务，避免误标成某一个应用。" +
                        "记录只包含域名解析，看不到网页内容、HTTPS 路径或账号信息。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清除本次数据？") },
            text = {
                Text("当前的设备列表、流量统计与访问记录都会被清空；已导出的 HTML 文件与设备授权不受影响。")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    result = null
                    lastHtml = null
                    controller.clearReportData()
                    Toast.makeText(context, "已清除本次数据，下一轮统计重新开始", Toast.LENGTH_SHORT).show()
                }) { Text("清除", color = colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            }
        )
    }
}

/**
 * HTML 报告预览（1.3.3 三级页）。
 *
 * 用 WebView 直接渲染导出内容，只读、禁用 JS，避免报告里的访客可控字符串执行脚本。
 */
@Composable
internal fun HtmlPreviewPage(html: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
    ) {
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
                Text(text = "报告预览", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "只读 · 数据来自本机导出文件",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            if (html.isBlank()) {
                Text(
                    text = "报告内容为空，请返回后重新导出",
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.domStorageEnabled = false
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                        }
                    },
                    onRelease = { web -> web.destroy() }
                )
            }
        }
    }
}
   