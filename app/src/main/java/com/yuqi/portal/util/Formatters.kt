package com.yuqi.portal.util

import java.text.SimpleDateFormat
import java.util.Locale

object Formatters {

    /**
     * 时间格式器按线程缓存：SimpleDateFormat 构造会解析 pattern 与 locale 数据，
     * 原先设备卡片每 2 秒为每台设备新建一次，是列表刷新时的一笔隐性主线程开销。
     */
    private val timeFormat = threadLocal("HH:mm:ss")
    private val dateTimeFormat = threadLocal("MM-dd HH:mm:ss")
    private val fullDateTimeFormat = threadLocal("yyyy-MM-dd HH:mm:ss")

    private fun threadLocal(pattern: String) = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat(pattern, Locale.US)
    }

    fun bytes(v: Long): String {
        val value = if (v < 0) 0 else v
        return when {
            value < 1024 -> "$value B"
            value < 1024L * 1024 -> "${oneDecimal(value, 1024L)} KB"
            value < 1024L * 1024 * 1024 -> "${oneDecimal(value, 1024L * 1024)} MB"
            else -> "${oneDecimal(value, 1024L * 1024 * 1024)} GB"
        }
    }

    fun rate(v: Long): String = "${bytes(v)}/s"

    /**
     * 手写一位小数：避免 String.format 在每帧被调用（图表坐标轴、速率、累计流量都在热路径上）。
     */
    private fun oneDecimal(value: Long, unit: Long): String {
        val tenths = (value * 10 + unit / 2) / unit
        return "${tenths / 10}.${tenths % 10}"
    }

    /** 时分秒，用于日志。 */
    fun time(ts: Long): String = timeFormat.get()!!.format(ts)

    /** 月-日 时:分:秒，设备接入时间等场景使用。 */
    fun dateTime(ts: Long): String = dateTimeFormat.get()!!.format(ts)

    /** 完整日期时间，用于需要年份的诊断信息。 */
    fun fullDateTime(ts: Long): String = fullDateTimeFormat.get()!!.format(ts)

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
