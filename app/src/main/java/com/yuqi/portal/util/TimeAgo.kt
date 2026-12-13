package com.yuqi.portal.util

/**
 * 相对时间文案（1.6.1 从 DashboardScreen 里提出来，便于单测）。
 *
 * 规则保持 1.6 的样子：一分钟内「刚刚」，一小时内按分钟，一天内按小时，
 * 再久就直接给日期时间——实时页那一列窄，先说「多久之前」，具体时刻留给详情页。
 *
 * 时间戳可能因为设备对时、事件乱序而跑到「现在」之后，这种算作刚刚，不显示负分钟。
 */
object TimeAgo {

    private const val MINUTE = 60_000L
    private const val HOUR = 3_600_000L
    private const val DAY = 86_400_000L

    fun format(at: Long, now: Long): String {
        val delta = (now - at).coerceAtLeast(0L)
        return when {
            delta < MINUTE -> "刚刚"
            delta < HOUR -> "${delta / MINUTE} 分钟前"
            delta < DAY -> "${delta / HOUR} 小时前"
            else -> Formatters.dateTime(at)
        }
    }
}
