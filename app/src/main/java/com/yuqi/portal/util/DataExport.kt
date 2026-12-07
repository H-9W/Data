package com.yuqi.portal.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.yuqi.portal.BuildConfig
import com.yuqi.portal.core.DeviceSnapshot
import com.yuqi.portal.core.UiState
import com.yuqi.portal.monitor.ActivityEntry
import com.yuqi.portal.session.SessionStatus
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 数据导出（1.3.1 新增）：把设备流量与访问记录写成一份自带样式的 HTML。
 *
 * 为什么是 HTML：访客设备、域名、次数都是表格数据，HTML 在手机浏览器里直接可读，
 * 也能一键分享/打印，不需要额外的 Excel 依赖。
 *
 * 安全约定：
 * - 所有动态文本（设备名、域名、型号）都做 HTML 转义，避免把访客可控的字符串当标签执行；
 * - 只导出域名与推断的应用名，不包含网页内容、HTTPS 路径或任何账号信息。
 */
object DataExport {

    /** uri 用于 Android 10+ 的 MediaStore 引用；filePath 用于更低版本的私有目录文件，1.3.3 预览用。 */
    data class Result(
        val ok: Boolean,
        val location: String,
        val uri: Uri? = null,
        val filePath: String? = null,
        /** 1.3.5：报告字节数，导出完成卡里直接显示大小。 */
        val bytes: Long = 0L
    )

    private val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    private val humanTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun buildHtml(state: UiState, activityOf: (DeviceSnapshot) -> List<ActivityEntry>): String {
        val now = System.currentTimeMillis()
        val totalUp = state.devices.sumOf { it.totalUp }
        val totalDown = state.devices.sumOf { it.totalDown }
        val builder = StringBuilder(8 * 1024)

        builder.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">")
        builder.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        builder.append("<title>域启热点门户 · 数据报告</title>")
        builder.append(
            """
            <style>
            :root{color-scheme:light dark}
            *{box-sizing:border-box}
            body{margin:0;padding:24px 16px 48px;font-family:-apple-system,"Segoe UI","PingFang SC","Microsoft YaHei",sans-serif;
                 background:#f5f7f6;color:#16211f;line-height:1.6}
            .wrap{max-width:960px;margin:0 auto}
            h1{font-size:22px;margin:0 0 4px}
            .sub{color:#6b7a76;font-size:13px;margin-bottom:18px}
            .grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(140px,1fr));gap:10px;margin:16px 0}
            .stat{background:#fff;border:1px solid #e3ebe8;border-radius:14px;padding:12px 14px}
            .stat b{display:block;font-size:20px;font-variant-numeric:tabular-nums}
            .stat span{color:#6b7a76;font-size:12px}
            .card{background:#fff;border:1px solid #e3ebe8;border-radius:16px;padding:16px;margin:14px 0}
            .card h2{font-size:16px;margin:0 0 6px}
            .meta{color:#6b7a76;font-size:12px;margin-bottom:10px}
            table{width:100%;border-collapse:collapse;font-size:13px}
            th,td{text-align:left;padding:7px 8px;border-bottom:1px solid #eef3f1;vertical-align:top}
            th{color:#6b7a76;font-weight:600;font-size:12px}
            td.num{font-variant-numeric:tabular-nums;white-space:nowrap}
            .mono{font-family:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace;font-size:12px;color:#3f4f4b}
            .pill{display:inline-block;padding:1px 8px;border-radius:999px;font-size:11px;background:#e8f6f1;color:#0f766e}
            .pill.off{background:#f1f3f2;color:#6b7a76}
            .pill.host{background:#fff4e5;color:#92400e}
            .empty{color:#6b7a76;font-size:13px;padding:8px 0}
            .note{color:#6b7a76;font-size:12px;margin-top:18px}
            @media (prefers-color-scheme:dark){
              body{background:#0e1513;color:#e7f2ee}
              .stat,.card{background:#151f1c;border-color:#243330}
              th,td{border-color:#22302c}
              .sub,.meta,.note,.empty,th,.stat span{color:#93a5a0}
              .pill{background:#123a33;color:#7fe3d0}
              .pill.off{background:#1c2723;color:#93a5a0}
              .pill.host{background:#3a2a12;color:#f0c48a}
              .mono{color:#b7c9c4}
            }
            </style>
            """.trimIndent()
        )
        builder.append("</head><body><div class=\"wrap\">")
        builder.append("<h1>域启热点门户 · 数据报告</h1>")
        builder.append("<div class=\"sub\">生成于 ${humanTime.format(Date(now))} · 版本 ${BuildConfig.VERSION_NAME}</div>")

        builder.append("<div class=\"grid\">")
        stat(builder, "设备", "${state.devices.size} 台")
        stat(builder, "在线", "${state.onlineCount} 台")
        stat(builder, "已放行", "${state.devices.count { it.status == SessionStatus.APPROVED }} 台")
        stat(builder, "下载合计", Formatters.bytes(totalDown))
        stat(builder, "上传合计", Formatters.bytes(totalUp))
        stat(builder, "访问记录", "${state.activityTotal} 条")
        builder.append("</div>")

        builder.append("<div class=\"card\">")
        builder.append("<h2>门户状态</h2>")
        builder.append("<div class=\"meta\">")
        builder.append(if (state.running) "运行中" else "已停止")
        state.hotspot?.let {
            builder.append(" · 热点 ${esc(it.interfaceName)} · 网关 ${esc(it.gatewayIp)}")
        }
        builder.append(" · 门户端口 ${state.port}")
        builder.append(" · 访问记录").append(if (state.activityLog) "已开启" else "已关闭")
        // 1.3.5：报告里也标出统计起点，拿到报告的人知道这份数据从什么时候开始算
        if (state.statsSince > 0) {
            builder.append(" · 统计起点 ").append(humanTime.format(Date(state.statsSince)))
        }
        builder.append("</div>")
        builder.append("</div>")

        if (state.devices.isEmpty()) {
            builder.append("<div class=\"card\"><div class=\"empty\">当前没有设备记录。访客连接热点并通过门户后，这里会出现设备与流量明细。</div></div>")
        } else {
            for (device in state.devices) {
                appendDevice(builder, device, activityOf(device), device.ip.isNotBlank() && device.ip in state.selfIps)
            }
        }

        builder.append("<div class=\"note\">应用名称为按域名特征库推断，可能与实际应用不完全一致；只记录域名解析，不包含网页内容与 HTTPS 路径。")
        builder.append("本报告由本机生成，未上传到任何服务器。</div>")
        builder.append("</div></body></html>")
        return builder.toString()
    }

    private fun appendDevice(
        builder: StringBuilder,
        device: DeviceSnapshot,
        entries: List<ActivityEntry>,
        isSelf: Boolean = false
    ) {
        builder.append("<div class=\"card\">")
        builder.append("<h2>${esc(device.name.ifBlank { device.ip })}")
        // 1.3.5：本机也连在同一个小热点上时，报告里明确标出来，避免把本机流量当成访客流量
        if (isSelf) builder.append(" <span class=\"pill host\">本机</span>")
        builder.append("</h2>")
        builder.append("<div class=\"meta\">")
        builder.append(esc(device.model.ifBlank { "未知机型" })).append(" · ")
        builder.append(esc(device.ip)).append(" · ")
        builder.append(esc(device.mac)).append(" · ")
        builder.append(
            when {
                !device.online -> "<span class=\"pill off\">离线</span>"
                device.status == SessionStatus.APPROVED -> "<span class=\"pill\">已放行</span>"
                device.status == SessionStatus.REJECTED -> "<span class=\"pill off\">已拒绝</span>"
                else -> "<span class=\"pill off\">待处理</span>"
            }
        )
        builder.append("</div>")

        builder.append("<div class=\"grid\">")
        stat(builder, "下载", Formatters.bytes(device.totalDown))
        stat(builder, "上传", Formatters.bytes(device.totalUp))
        stat(builder, "合计", Formatters.bytes(device.totalUp + device.totalDown))
        stat(builder, "接入时间", if (device.firstSeen > 0) humanTime.format(Date(device.firstSeen)) else "—")
        builder.append("</div>")

        if (entries.isEmpty()) {
            builder.append("<div class=\"empty\">没有该设备的访问记录（可能未开启记录，或访客只用了不触发 DNS 的本地应用）。</div>")
        } else {
            builder.append("<table><thead><tr><th>应用</th><th>包名</th><th>域名</th><th>次数</th><th>最近</th></tr></thead><tbody>")
            entries.take(60).forEach { entry ->
                val app = AppResolver.resolve(entry.host)
                builder.append("<tr>")
                builder.append("<td>").append(esc(app?.name ?: "未识别应用")).append("</td>")
                builder.append("<td class=\"mono\">").append(esc(app?.packageName ?: "—")).append("</td>")
                builder.append("<td class=\"mono\">").append(esc(entry.host)).append("</td>")
                builder.append("<td class=\"num\">").append(entry.count).append("</td>")
                builder.append("<td class=\"num\">").append(humanTime.format(Date(entry.lastAt))).append("</td>")
                builder.append("</tr>")
            }
            builder.append("</tbody></table>")
            if (entries.size > 60) {
                builder.append("<div class=\"empty\">只列出最近 60 个域名，共 ${entries.size} 个。</div>")
            }
        }
        builder.append("</div>")
    }

    private fun stat(builder: StringBuilder, label: String, value: String) {
        builder.append("<div class=\"stat\"><b>").append(esc(value)).append("</b><span>")
        builder.append(esc(label)).append("</span></div>")
    }

    /** 写入「下载/域启」，Android 10 以下退到应用私有目录。 */
    fun save(context: Context, html: String): Result {
        val name = "域启报告-${stamp.format(Date())}.html"
        val payload = html.toByteArray(Charsets.UTF_8)
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/html")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/域启")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return Result(false, "系统没有返回可写位置")
                resolver.openOutputStream(uri)?.use { output ->
                    output.write(payload)
                } ?: run {
                    resolver.delete(uri, null, null)
                    return Result(false, "无法写入下载目录")
                }
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                Result(true, "下载/域启/$name", uri, bytes = payload.size.toLong())
            } else {
                val dir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
                val file = File(dir, name)
                file.writeBytes(payload)
                Result(true, file.absolutePath, filePath = file.absolutePath, bytes = payload.size.toLong())
            }
        }.getOrElse { error ->
            Result(false, error.message ?: "导出失败")
        }
    }

    /**
     * 1.4：老版本只存了文件引用、没存「给人看的位置」，导出页就会露出一长串
     * `content://media/external/downloads/3276`。标签缺失时按引用反查一次可读文件名。
     */
    fun labelFor(context: Context, ref: String): String {
        if (ref.isBlank()) return ref
        return runCatching {
            if (ref.startsWith("content://")) {
                val uri = ref.toUri()
                val columns = arrayOf(
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.RELATIVE_PATH
                )
                context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val name = runCatching { cursor.getString(0) }.getOrNull()
                    val folder = runCatching { cursor.getString(1) }.getOrNull()
                    if (name.isNullOrBlank()) null else folderLabel(folder) + name
                } ?: ref
            } else {
                File(ref).name.ifBlank { ref }
            }
        }.getOrDefault(ref)
    }

    /** MediaStore 存的相对路径是 `Download/域启/`，界面上换成中文「下载/域启/」。 */
    private fun folderLabel(relative: String?): String {
        val cleaned = relative.orEmpty().trim('/')
        if (cleaned.isEmpty()) return ""
        val parts = cleaned.split('/').toMutableList()
        if (parts.firstOrNull().equals(Environment.DIRECTORY_DOWNLOADS, ignoreCase = true)) {
            parts[0] = "下载"
        }
        return parts.joinToString("/") + "/"
    }

    /**
     * 1.3.5：把导出结果转成「用其他应用打开」的 Intent。
     * 10+ 直接用 MediaStore 的 content:// 地址；更低版本走 FileProvider 临时授权。
     */
    fun viewIntent(context: Context, saved: Result): Intent? {
        val uri = saved.uri ?: saved.filePath?.let { path ->
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.files", File(path))
            }.getOrNull()
        } ?: return null
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "text/html")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun esc(value: String): String = buildString(value.length + 8) {
        for (c in value) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }
}
