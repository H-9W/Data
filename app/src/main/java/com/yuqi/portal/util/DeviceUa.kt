package com.yuqi.portal.util

import java.util.Locale

/**
 * 1.5：从 [com.yuqi.portal.core.PortalController] 里抽出来的 UA 解析。
 *
 * 原来这段逻辑挤在控制器伴随对象的 50 行里，既不好测也不属于「编排」职责。
 * 抽成纯函数后可以直接被单测覆盖，控制器只保留一层兼容转发。
 */
object DeviceUa {

    private val LANGUAGE_TAG = Regex("^[a-z]{2}(-[A-Z]{2})?$")

    private val GENERIC_MODELS = setOf(
        "K", "U", "W", "WV", "MOBILE", "TABLET", "LINUX", "ANDROID",
        "BUILD", "WV", "SAFARI", "CHROME", "VERSION"
    )

    private val IPHONE = Regex("\\biPhone\\b", RegexOption.IGNORE_CASE)
    private val IPAD = Regex("\\biPad\\b", RegexOption.IGNORE_CASE)
    private val IPOD = Regex("\\biPod\\b", RegexOption.IGNORE_CASE)
    private val ANDROID_PARENS = Regex("\\(([^)]*Android[^)]*)\\)", RegexOption.IGNORE_CASE)
    private val BUILD_SUFFIX = Regex("\\s+Build/.*$")

    /**
     * Android 一般能拿到型号（如 `2410DPN6CC` / `OnePlus PLK110` / `PHK110`）；
     * 位号越靠后越可能是型号，含数字的片段优先级最高。
     * iOS 的 Safari UA 不含具体机型，只能识别到 iPhone / iPad 这一级。
     */
    fun parseModel(userAgent: String): String? {
        val ua = userAgent
        if (IPHONE.containsMatchIn(ua)) return "iPhone"
        if (IPAD.containsMatchIn(ua)) return "iPad"
        if (IPOD.containsMatchIn(ua)) return "iPod"

        val android = ANDROID_PARENS.find(ua)?.groupValues?.get(1)
        if (android != null) {
            val cleaned = android.split(';')
                .map { it.replace(BUILD_SUFFIX, "").trim() }
                .filter { it.isNotEmpty() }
            val androidIdx = cleaned.indexOfFirst { it.startsWith("Android", ignoreCase = true) }
            val candidates = (if (androidIdx >= 0) cleaned.drop(androidIdx + 1) else cleaned)
                .filter { token ->
                    !LANGUAGE_TAG.matches(token) &&
                        token.uppercase(Locale.US) !in GENERIC_MODELS &&
                        !token.startsWith("wv", ignoreCase = true) &&
                        token.any { it.isLetterOrDigit() }
                }
            val best = candidates.maxByOrNull { token ->
                var score = 0
                if (token.any { it.isDigit() }) score += 10
                if (token.any { it.code in 0x4E00..0x9FFF }) score += 6
                if (token.length in 4..24) score += 3
                score
            } ?: return null
            return best.take(MAX_MODEL_LENGTH)
        }

        if (ua.contains("Windows NT", ignoreCase = true)) return "Windows PC"
        // iPadOS 13+ 的 Safari 会伪装成 Macintosh，带 Mobile 标记才判定为 iPad
        if (ua.contains("Macintosh", ignoreCase = true)) {
            return if (ua.contains("Mobile/", ignoreCase = true)) "iPad" else "Mac"
        }
        if (ua.contains("Linux", ignoreCase = true)) return "Linux PC"
        return null
    }

    private const val MAX_MODEL_LENGTH = 32
}
