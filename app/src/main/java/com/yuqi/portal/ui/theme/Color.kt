package com.yuqi.portal.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 1.5.5 设计语言：墨玉（Ink Jade）。
 *
 * 与前几版最大的不同不在色相，而在「明暗关系」：
 * 信息面板用一块高对比的深墨底（浅色模式下也是深色），其余容器退成近乎纸白，
 * 界面因此有了明确的「一张深色信号板 + 若干浅色格栅」的层次，不再是一整片灰白卡片平铺。
 */

// ---- 浅色 ----
val JadePrimary = Color(0xFF0B6B5B)
val JadeOnPrimary = Color(0xFFF3FEFB)
val JadeContainer = Color(0xFFCDEFE6)
val JadeOnContainer = Color(0xFF04302A)

val SlateSecondary = Color(0xFF44605A)
val SlateOnSecondary = Color(0xFFFFFFFF)

val LightBackground = Color(0xFFF3F5F3)
val LightSurface = Color(0xFFFDFEFD)
val LightSurfaceMuted = Color(0xFFEBEFED)
val LightOnSurface = Color(0xFF101614)
val LightOnSurfaceVariant = Color(0xFF586661)
val LightOutline = Color(0xFF84938E)
val LightOutlineVariant = Color(0xFFDDE4E1)

// ---- 深色 ----
val JadePrimaryDark = Color(0xFF62E2C6)
val JadeOnPrimaryDark = Color(0xFF00261F)
val JadeContainerDark = Color(0xFF0A4B3F)
val JadeOnContainerDark = Color(0xFFBDF4E6)

val SlateSecondaryDark = Color(0xFFB3C7C1)
val SlateOnSecondaryDark = Color(0xFF162A25)

val DarkBackground = Color(0xFF080D0C)
val DarkSurface = Color(0xFF111917)
val DarkSurfaceMuted = Color(0xFF1A2422)
val DarkOnSurface = Color(0xFFE9EEEC)
val DarkOnSurfaceVariant = Color(0xFF9FAEA9)
val DarkOutline = Color(0xFF68766F)
val DarkOutlineVariant = Color(0xFF273330)

// ---- 语义色 ----
val OkLight = Color(0xFF0E7A57)
val OkDark = Color(0xFF4BDBA5)
val WarnLight = Color(0xFF94610F)
val WarnDark = Color(0xFFF3B65C)
val DangerLight = Color(0xFFBC3B2C)
val DangerDark = Color(0xFFFF8071)
val UploadLight = Color(0xFFB8720F)
val UploadDark = Color(0xFFF5BC6E)

/** 浅色模式下那块深墨信号板的固定底色，深色模式下改用更亮一点的墨绿。 */
val InkPanelLight = Color(0xFF10201C)
val InkPanelDark = Color(0xFF16241F)
