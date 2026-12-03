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

    fun time(ts: Long): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ts))

    fun maskMac(mac: String): String =
        if (mac.length <= 5) mac else mac.take(5) + "…"
}
