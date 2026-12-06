package com.yuqi.portal.util

/**
 * 浏览器 UA → 客户端系统 / 浏览器 / 设备类型（1.3.2）。
 *
 * 门户页与设备列表用它回答「这台电脑是什么」：
 * PC 端只能从 UA 拿到系统与浏览器（Windows / macOS / Linux / ChromeOS + Edge / Chrome / Safari…），
 * 真正的计算机名由 [PcNameResolver] 通过 NetBIOS 名称查询另外获取。
 */
object ClientProfile {

    data class Profile(
        val os: String,
        val browser: String,
        val category: String
    ) {
        val isPc: Boolean get() = category == "电脑"

        /** 例：`Windows 电脑 · Edge`、`iPhone · Safari`。 */
        val label: String
            get() = when {
                os.isBlank() -> browser
                browser.isBlank() -> os
                os.contains(browser, ignoreCase = true) -> os
                else -> "$os · $browser"
            }
    }

    fun parse(userAgent: String?): Profile {
        val ua = userAgent.orEmpty()
        if (ua.isBlank()) return Profile("", "", "未知")
        val os = parseOs(ua)
        val browser = parseBrowser(ua)
        val category = when {
            os.startsWith("iPhone") || os.startsWith("Android") -> "手机"
            os.startsWith("iPad") -> "平板"
            os == "Mac" || os.startsWith("Windows") || os.startsWith("Linux") || os == "ChromeOS" -> "电脑"
            else -> "未知"
        }
        return Profile(os, browser, category)
    }

    private fun parseOs(ua: String): String {
        if (Regex("\\biPhone\\b", RegexOption.IGNORE_CASE).containsMatchIn(ua)) return "iPhone"
        if (Regex("\\biPad\\b", RegexOption.IGNORE_CASE).containsMatchIn(ua)) return "iPad"
        if (ua.contains("CrOS", ignoreCase = true)) return "ChromeOS"
        AndroidVersion.find(ua)?.let { return "Android ${it.groupValues[1]} 手机" }
        if (ua.contains("Android", ignoreCase = true)) return "Android 手机"
        if (ua.contains("Windows NT", ignoreCase = true)) return "Windows 电脑"
        if (ua.contains("Macintosh", ignoreCase = true)) return "Mac"
        if (ua.contains("Linux", ignoreCase = true)) return "Linux 电脑"
        return ""
    }

    private fun parseBrowser(ua: String): String {
        if (ua.contains("MicroMessenger", ignoreCase = true)) return "微信"
        if (ua.contains("MQQBrowser", ignoreCase = true)) return "QQ 浏览器"
        if (ua.contains("UCBrowser", ignoreCase = true) || ua.contains("UCWEB", ignoreCase = true)) return "UC 浏览器"
        if (ua.contains("MiuiBrowser", ignoreCase = true)) return "小米浏览器"
        if (ua.contains("HuaweiBrowser", ignoreCase = true)) return "华为浏览器"
        if (ua.contains("SamsungBrowser", ignoreCase = true)) return "三星浏览器"
        if (ua.contains("Edg", ignoreCase = true)) return "Edge"
        if (ua.contains("OPR", ignoreCase = true) || ua.contains("Opera", ignoreCase = true)) return "Opera"
        if (ua.contains("Firefox", ignoreCase = true) || ua.contains("FxiOS", ignoreCase = true)) return "Firefox"
        if (ua.contains("CriOS", ignoreCase = true)) return "Chrome"
        if (ua.contains("Chrome", ignoreCase = true)) return "Chrome"
        if (ua.contains("Safari", ignoreCase = true)) return "Safari"
        return "浏览器"
    }

    /** 设备列表里的一行描述，例如 `Windows 电脑 · Edge`。 */
    fun displayLabel(userAgent: String?): String = parse(userAgent).label

    private val AndroidVersion = Regex("Android\\s+([0-9]{1,2}(?:\\.[0-9])?)", RegexOption.IGNORE_CASE)

    /** 供设置页展示的 UA 摘要。 */
    fun summarize(userAgent: String?): String {
        val p = parse(userAgent)
        return listOf(p.category, p.os, p.browser)
            .filter { it.isNotBlank() && it != "未知" }
            .joinToString(" · ")
            .ifBlank { "未上报" }
    }
}
