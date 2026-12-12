package com.yuqi.portal.core

/**
 * 外观模式（1.6）。
 *
 * 之前主题完全跟着系统走，热点常驻的场景下（夜里放床头、白天放前台）经常要来回改系统设置。
 * 这里给应用自己一份持久化的选择：跟随系统 / 始终浅色 / 始终深色，切换后立即生效、下次冷启动仍然生效。
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    val label: String
        get() = when (this) {
            SYSTEM -> "跟随系统"
            LIGHT -> "浅色"
            DARK -> "深色"
        }

    /** 在 [systemDark] 为系统当前是否深色的前提下，这个模式下应该用深色还是浅色。 */
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun parse(raw: String?): ThemeMode = runCatching {
            valueOf((raw ?: return@runCatching SYSTEM).trim().uppercase())
        }.getOrDefault(SYSTEM)

        /** 按顺序单选，界面用下标定位。 */
        val ordered: List<ThemeMode> = listOf(SYSTEM, LIGHT, DARK)
    }
}
