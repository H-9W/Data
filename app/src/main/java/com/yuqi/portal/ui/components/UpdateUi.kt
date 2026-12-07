package com.yuqi.portal.ui.components

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuqi.portal.BuildConfig
import com.yuqi.portal.update.UpdateManager
import com.yuqi.portal.update.UpdateRelease
import com.yuqi.portal.update.UpdateState
import java.util.Locale

/**
 * 1.5.1：在线更新界面。
 *
 * - [UpdateCard] 放在「关于」页里，随时能看到当前状态、手动检查/下载/安装；
 * - [UpdatePrompt] 挂在根布局上，自动检查发现新版本时弹一次，用户点「稍后」就不再重复。
 * 两者共用 [startInstall]，安装前先确认系统允许「安装未知应用」。
 */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val state by UpdateManager.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = statusColors()

    SectionCard(modifier) {
        SectionTitle(title = "在线更新", subtitle = "对比 GitHub 最新版本，应用内下载后直接安装")
        Spacer(Modifier.height(10.dp))
        when (val current = state) {
            UpdateState.Idle -> {
                Caption("当前版本 v${BuildConfig.VERSION_NAME}，可随时检查是否有新版本")
                Spacer(Modifier.height(10.dp))
                SoftButton(text = "检查更新", onClick = { UpdateManager.check(context) })
            }

            UpdateState.Checking -> Row {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Caption("正在读取 GitHub Releases…")
            }

            is UpdateState.UpToDate -> {
                Caption("已是最新版本 v${BuildConfig.VERSION_NAME}")
                Spacer(Modifier.height(10.dp))
                SoftButton(text = "重新检查", onClick = { UpdateManager.check(context) })
            }

            is UpdateState.Available -> {
                Text(
                    text = "发现新版本 v${current.release.version}",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ok
                )
                NotesBlock(current.release)
                Spacer(Modifier.height(10.dp))
                Row {
                    PrimaryAction(
                        text = "立即更新",
                        onClick = { UpdateManager.download(context, current.release) },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    SoftButton(text = "稍后", onClick = { UpdateManager.dismiss() })
                }
            }

            is UpdateState.Downloading -> {
                Text(
                    text = "正在下载 v${current.release.version}",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(8.dp))
                val smooth by animateFloatAsState(
                    targetValue = if (current.progress >= 0) current.progress / 100f else 0f,
                    animationSpec = tween(280),
                    label = "update-progress"
                )
                LinearProgressIndicator(
                    progress = { smooth },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Caption(downloadText(current))
            }

            is UpdateState.Ready -> {
                Text(
                    text = "v${current.release.version} 已下载完成",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ok
                )
                Caption(formatSize(current.size) + installHint(context))
                Spacer(Modifier.height(10.dp))
                Row {
                    PrimaryAction(
                        text = if (UpdateManager.canInstall(context)) "立即安装" else "去允许安装",
                        onClick = { startInstall(context) },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    SoftButton(
                        text = "重新下载",
                        onClick = { UpdateManager.download(context, current.release, restart = true) }
                    )
                }
            }

            is UpdateState.Failed -> {
                Text(
                    text = current.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.danger
                )
                Spacer(Modifier.height(10.dp))
                SoftButton(text = "重试", onClick = { UpdateManager.retry(context) })
            }
        }
    }
}

/** 自动检查发现新版本时的一次性提示。 */
@Composable
fun UpdatePrompt() {
    val state by UpdateManager.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = statusColors()
    // 用户点过「稍后 / 后台下载」的版本号：同一版本不再自动弹
    var muted by remember { mutableStateOf<String?>(null) }

    val release: UpdateRelease? = when (val current = state) {
        is UpdateState.Available -> current.release
        is UpdateState.Downloading -> current.release
        is UpdateState.Ready -> current.release
        is UpdateState.Failed -> current.release
        else -> null
    }
    if (release == null || release.version == muted) return

    when (val current = state) {
        is UpdateState.Available -> AlertDialog(
            onDismissRequest = { muted = release.version },
            title = { Text("发现新版本 v${release.version}") },
            text = {
                Column {
                    ReleaseNotes(release)
                    Spacer(Modifier.height(8.dp))
                    Caption("下载与安装都在应用内完成，不跳浏览器")
                }
            },
            confirmButton = {
                TextButton(onClick = { UpdateManager.download(context, release) }) { Text("立即更新") }
            },
            dismissButton = {
                TextButton(onClick = { muted = release.version }) { Text("稍后") }
            }
        )

        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = { muted = release.version },
            title = { Text("正在下载 v${release.version}") },
            text = {
                Column {
                    val smooth by animateFloatAsState(
                        targetValue = if (current.progress >= 0) current.progress / 100f else 0f,
                        animationSpec = tween(280),
                        label = "update-dialog-progress"
                    )
                    LinearProgressIndicator(
                        progress = { smooth },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Caption(downloadText(current))
                }
            },
            confirmButton = {
                TextButton(onClick = { muted = release.version }) { Text("后台下载") }
            }
        )

        is UpdateState.Ready -> AlertDialog(
            onDismissRequest = { muted = release.version },
            title = { Text("v${release.version} 已下载") },
            text = {
                Column {
                    Caption("安装包 ${formatSize(current.size)} 已下载完成" + installHint(context))
                }
            },
            confirmButton = {
                TextButton(onClick = { startInstall(context) }) {
                    Text(if (UpdateManager.canInstall(context)) "立即安装" else "去允许安装")
                }
            },
            dismissButton = {
                TextButton(onClick = { muted = release.version }) { Text("稍后") }
            }
        )

        is UpdateState.Failed -> AlertDialog(
            onDismissRequest = { muted = release.version },
            title = { Text("更新失败") },
            text = { Text(current.message, color = colors.danger) },
            confirmButton = {
                TextButton(onClick = { UpdateManager.retry(context) }) { Text("重试") }
            },
            dismissButton = {
                TextButton(onClick = { muted = release.version }) { Text("关闭") }
            }
        )

        else -> Unit
    }
}

/** 安装动作：未允许「安装未知应用」时先跳设置，回来再点一次即可。 */
internal fun startInstall(context: Context) {
    if (!UpdateManager.canInstall(context)) {
        UpdateManager.openInstallPermission(context)
        return
    }
    UpdateManager.install(context)
}

@Composable
private fun NotesBlock(release: UpdateRelease) {
    if (release.notes.isBlank()) return
    Spacer(Modifier.height(6.dp))
    ReleaseNotes(release)
}

@Composable
private fun ReleaseNotes(release: UpdateRelease) {
    val lines = release.notes.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != "---" }
        .take(4)
        .toList()
    Column {
        lines.forEach { line ->
            Text(
                text = line.removePrefix("- ").removePrefix("* ").let { "· $it" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
        if (release.notes.lineSequence().count() > 4) {
            Caption("更多说明见 GitHub Releases")
        }
    }
}

private fun downloadText(state: UpdateState.Downloading): String {
    val percent = if (state.progress >= 0) "${state.progress}%" else ""
    val size = if (state.total > 0) {
        "${formatSize(state.bytes)} / ${formatSize(state.total)}"
    } else {
        formatSize(state.bytes)
    }
    return listOf("正在下载", percent, size).filter { it.isNotBlank() }.joinToString(" · ")
}

private fun installHint(context: Context): String =
    if (UpdateManager.canInstall(context)) "" else "，请先允许「安装未知应用」"

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
    return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}
