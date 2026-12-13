package com.yuqi.portal.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import com.yuqi.portal.ui.components.PanelHeader
import com.yuqi.portal.ui.components.PageHeader
import com.yuqi.portal.ui.components.SignalPanel
import com.yuqi.portal.ui.components.PrimaryAction
import com.yuqi.portal.ui.components.SectionCard
import com.yuqi.portal.ui.components.UpdateCard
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

private const val GITHUB_URL = "https://github.com/H-9W/Data"
private const val GITHUB_REPO = "H-9W/Data"

// ---------------- 关于 ----------------

@Composable
internal fun AboutPage(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val colors = statusColors()

    fun openRepo() {
        runCatching { uriHandler.openUri(GITHUB_URL) }
            .onFailure { Toast.makeText(context, "没有可用的浏览器打开链接", Toast.LENGTH_SHORT).show() }
    }

    SubPage(title = "关于", subtitle = "版本说明与使用指引", onBack = onBack) {
        item(key = "about") {
            SignalPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(
                        icon = Icons.Filled.Star,
                        tint = Color(0xFF62E2C6),
                        size = 44.dp,
                        iconSize = 22.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "域启热点门户",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color(0xFFEDF6F3)
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} · 墨玉编号格栅",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9FC0B7)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row {
                    AboutStat("版本通道", "GitHub", Modifier.weight(1f))
                    AboutStat("界面", "墨玉格栅", Modifier.weight(1f))
                    AboutStat("构建", "v${BuildConfig.VERSION_NAME}", Modifier.weight(1f))
                }
            }
        }

        item(key = "update") {
            SectionCard {
                SectionTitle(
                    title = "本次更新",
                    subtitle = "v1.6.1 修掉 1.6 的三个小毛病，没有新功能"
                )
                Spacer(modifier = Modifier.height(10.dp))
                UpdateLine("「最近访问」的时间会自己走：以前面板显示的是打开那一刻算出来的「刚刚」，放着不动就一直停在「刚刚」；现在面板留在屏幕上时每 30 秒重算一次，滚出屏幕就停")
                UpdateLine("强制浅色 / 深色时状态栏与导航栏图标更可靠地翻色：改成直接用 Activity 拿窗口，不再从视图上下文里转换 Activity，避免转换失败后静默什么都不做")
                UpdateLine("相对时间的文案挪到 util/TimeAgo 并补了单测，四条分界（刚刚 / 分钟 / 小时 / 日期时间）和「时间戳跑到未来」都钉住了，以后改阈值不会悄悄改坏文案")
                UpdateLine("门户页版本号同步到 1.6.1，接口与数据口径均未改动")
            }
        }

        item(key = "update-check") {
            UpdateCard()
        }

        item(key = "repo") {
            SectionCard {
                SectionTitle(title = "开源地址", subtitle = "源码、版本记录与安装包都在 Releases")
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkSurface()) 0.14f else 0.07f))
                        .clickable { openRepo() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = GitHubMark,
                            contentDescription = "打开 GitHub 仓库",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = GITHUB_REPO,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = GITHUB_URL,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = com.yuqi.portal.ui.components.ExternalLinkMark,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        item(key = "history") {
            SectionCard {
                SectionTitle(title = "版本历史", subtitle = "逐条追加，旧版本记录不合并、不删除")
                Spacer(modifier = Modifier.height(8.dp))
                VersionHistoryRow("v1.6.1", "修正版：最近访问面板的相对时间每 30 秒自动重算（面板可见时），系统栏图标翻色改用 Activity 取窗口，相对时间文案抽到 util/TimeAgo 并补 5 例单测")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.6", "外观与主题：跟随系统 / 浅色 / 深色三种模式，写盘持久化并即时切换；实时页新增「最近访问」面板，按应用名、域名、设备与相对时间列出最近六条访问")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.5.6", "细节打磨：指标格补 1dp 描边与卡片对齐，流量趋势新增下载/上传的峰值与均值读数，关于页构建字段改取 BuildConfig 版本号")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.5.5", "全面重构：设计系统重写（深松绿主色、深墨信号板、收紧的圆角阶梯、等宽编号页头），实时/权限/设置三页与二级页全部重排版，底部导航改为横排胶囊并加入抓握条")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.5.4", "下载内核可测化：抽出 DownloadEngine（不依赖 Android API），用本地 HTTP 端点单测覆盖整包下载、206 续传、忽略 Range 退回整包、404 失败保留临时文件与进度单调；Lint 9 warning → 0")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.5.3", "在线更新再加固：下载支持 HTTP Range 断点续传（失败保留临时文件、重试接着下）、续传时摘要连续计算、拉起安装器前校验包名与签名、下载前预检缓存空间、失败提示带已下载进度")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.5.2", "在线更新加固：自动检查 2 小时节流、下载后校验 GitHub sha256 摘要、进度条平滑过渡、只保留最新安装包、失败文案与重试细化")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.5.1", "应用内在线更新：对比 GitHub Releases、自动提示、应用内下载并直接安装、安装包复用与未知来源权限引导；版本数字逐段比较、跳过草稿与预发布；新增 Json 解析与更新逻辑单测")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.5", "密码改 PBKDF2 加盐并自动升级旧哈希、关闭备份与换机迁移、门户补 CSP 与防嵌套头、申请放行限流、后台协程与轮询统一兜底、闪退写进运行日志、设置页拆成三个文件、Lint 全清零、单测 83 条")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.4", "线程池与队列有界不再无限开线程、DNS 异步转发不堵接收循环、状态缓存去竞态与基线回收、内容不变不写状态、空转降频、旧导出记录标签反查")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3.5", "导出全程兜底不再带崩应用、报告可用其他应用打开、报告文件名中文化与本机/统计起点标注")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3.4", "清除数据真正归零、本机设备防误删、本机地址缓存、导出页统计起点与更清晰的报告入口")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3.3", "应用与包名识别修正、本机热点标识、导出页清除数据与 HTML 应用内预览")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3.2", "应用库扩到 330 个、门户 PC 版与电脑名识别、安全中心与实时刷新设置")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3.1", "访问记录收口到设备详情、应用名与包名识别、HTML 数据导出、转义与线程加固")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.3", "设备详情与访问记录、免认证模式、DNS 与门户自检升级、桌面小组件")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.2.3", "动画双层挂起、速率读数淡入上滑、导航轻点不瞬移、通知按 KB 取整")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.2.2", "动画按页挂起、图表定高与空态网格、连点防抖、分段越界修复")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.2.1", "dock 惯性、分段弹性落位、图表三层动画")
                HairlineDivider(modifier = Modifier.padding(vertical = 2.dp))
                VersionHistoryRow("v1.2", "重做三页与访客门户、自绘流量图、青碧色系主题")
            }
        }
        item(key = "usage") {
            SectionCard {
                SectionTitle(title = "使用指引")
                Spacer(modifier = Modifier.height(10.dp))
                UsageHeading("快速开始")
                UsageStep("1", "选择激活方式：Root 授权一次，或用 Shizuku 以 shell 身份读取。")
                UsageStep("2", "打开系统「个人热点」，等待实时页显示接口与网关。")
                UsageStep("3", "点击「启动门户」，看到「门户运行中」即表示就绪。")
                UsageStep("4", "把门户地址或热点名告诉访客，对方连接后自动弹出认证页。")
                UsageStep("5", "长按桌面空白处 → 添加小组件 →「域启热点门户」，运行状态与速率会常驻桌面。")
                Spacer(modifier = Modifier.height(12.dp))
                UsageHeading("访客连不上或不弹认证页")
                UsageBullet("确认实时页「门户自检」全部为绿。")
                UsageBullet("让对方关闭「私有 DNS」与 VPN，再断开重连热点。")
                UsageBullet("仍不弹窗时，让对方在浏览器手动打开门户地址。")
                UsageBullet("提示「无法连接该网络」多半是上游本身没有网络。")
                Spacer(modifier = Modifier.height(12.dp))
                UsageHeading("注意事项")
                UsageBullet("无 root 时门户仍可访问，但自动弹窗、拦截与流量统计受限。")
                UsageBullet("系统清理后台会导致门户停止，建议允许本应用后台运行。")
                UsageBullet("iPhone / iPad 只能识别到设备族，Android 会显示原厂机型名称。")
            }
        }

        item(key = "footer") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Caption("域启热点门户 · 仅限已授权的访客使用")
            }
        }
    }
}

@Composable
private fun VersionHistoryRow(version: String, note: String) {
    Row(modifier = Modifier.padding(vertical = 5.dp)) {
        Text(
            text = version,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(64.dp)
        )
        Text(
            text = note,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
@Composable
private fun UpdateLine(text: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun UsageHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

@Composable
private fun UsageStep(index: String, text: String) {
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
private fun UsageBullet(text: String) {
    Row(modifier = Modifier.padding(vertical = 3.dp)) {
        Text(
            text = "·",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(12.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 深墨面板里的小字段：上小字标签、下大一点的值。 */
@Composable
private fun AboutStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF7FA79C)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = Color(0xFFEDF6F3)
        )
    }
}

