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
    surfaceContainerLow = Color(0xFFFAFCFB),
    surfaceContainer = Color(0xFFF7F9F8),
    surfaceContainerHigh = Color(0xFFF2F6F5),
    surfaceContainerHighest = Color(0xFFEDF2F1),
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
    surfaceContainerLowest = Color(0xFF080D0C),
    surfaceContainerLow = Color(0xFF111816),
    surfaceContainer = Color(0xFF151C1A),
    surfaceContainerHigh = Color(0xFF1A2321),
    surfaceContainerHighest = Color(0xFF202927),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DangerDark,
    onError = Color(0xFF3A0A05)
)

/** 卡片用的统一圆角：比 Material3 默认更圆，接近系统级「大圆角方块」的语言。 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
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
 * 页面背景：整车只有一种底色，顶部不再做渐变压暗。
 * 之前顶部那层渐变在实际屏幕上会被看成一条“压在内容上的阴影”，去掉后整页是干净的平底色，
 * 同时也省掉一次全屏渐变绘制。
 */
@Composable
fun yuqiBackgroundBrush(): Brush =
    Brush.verticalGradient(listOf(if (isDarkSurface()) DarkBackground else LightBackground,
        if (isDarkSurface()) DarkBackground else LightBackground))
