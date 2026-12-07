package com.yuqi.portal.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = JadePrimary,
    onPrimary = JadeOnPrimary,
    primaryContainer = JadeContainer,
    onPrimaryContainer = JadeOnContainer,
    secondary = SlateSecondary,
    onSecondary = SlateOnSecondary,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceMuted,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF9FBFA),
    surfaceContainer = Color(0xFFF4F7F5),
    surfaceContainerHigh = Color(0xFFEEF2F0),
    surfaceContainerHighest = Color(0xFFE8EDEB),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = DangerLight,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = JadePrimaryDark,
    onPrimary = JadeOnPrimaryDark,
    primaryContainer = JadeContainerDark,
    onPrimaryContainer = JadeOnContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = SlateOnSecondaryDark,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceMuted,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF060A09),
    surfaceContainerLow = Color(0xFF0E1513),
    surfaceContainer = Color(0xFF121A18),
    surfaceContainerHigh = Color(0xFF172220),
    surfaceContainerHighest = Color(0xFF1D2926),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DangerDark,
    onError = Color(0xFF3A0A05)
)

/**
 * 1.5.5 的圆角阶梯整体收紧一档：面板 22、卡片 18、砖块 14，
 * 让界面从「大圆角气泡」转向「有边界的格栅」；胶囊仍保留 999 用于标签与导航。
 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(9.dp),
    small = RoundedCornerShape(13.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun YuqiPortalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}

@Composable
fun isDarkSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.35f

/**
 * 页面背景：纯平底色，不再做任何渐变压暗。
 * 层次交给「深墨信号板 + 浅色格栅」本身，背景只负责安静。
 */
@Composable
fun yuqiBackgroundBrush(): Brush {
    val tone = if (isDarkSurface()) DarkBackground else LightBackground
    return Brush.verticalGradient(listOf(tone, tone))
}
