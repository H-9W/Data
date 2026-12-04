package com.yuqi.portal.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {

    fun bytes(v: Long): String {
        val value = if (v < 0) 0 else v
        return when {
            value < 1024 -> "$value B"
            value < 1024L * 1024 -> String.format(Locale.US, "%.1f KB", value / 1024.0)
            value < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", value / (1024.0 * 1024))
            else -> String.format(Locale.US, "%.1f GB", value / (1024.0 * 1024 * 1024))
        }
    }

    fun rate(v: Long): String = "${bytes(v)}/s"

    /** 时分秒，用于日志。 */
    fun time(ts: Long): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ts))

    /** 月-日 时:分:秒，设备接入时间等场景使用。 */
    fun dateTime(ts: Long): String =
        SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date(ts))

    /** 完整日期时间，用于需要年份的诊断信息。 */
    fun fullDateTime(ts: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ts))

    /** 时长：不足 1 分钟显示「1 分钟内」，其余按分/时/天递进。 */
    fun duration(ms: Long): String {
        val seconds = (ms.coerceAtLeast(0L)) / 1000
        return when {
            seconds < 60 -> "不足 1 分钟"
            seconds < 3600 -> "${seconds / 60} 分钟"
            seconds < 86400 -> {
                val hours = seconds / 3600
                val minutes = (seconds % 3600) / 60
                if (minutes == 0L) "$hours 小时" else "$hours 小时 $minutes 分"
            }
            else -> {
                val days = seconds / 86400
                val hours = (seconds % 86400) / 3600
                if (hours == 0L) "$days 天" else "$days 天 $hours 小时"
            }
        }
    }

    fun maskMac(mac: String): String =
        if (mac.length <= 5) mac else mac.take(5) + "…"
}
