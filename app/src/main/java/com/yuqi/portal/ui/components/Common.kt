package com.yuqi.portal.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlin.math.abs
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuqi.portal.ui.theme.isDarkSurface
import com.yuqi.portal.ui.theme.monoFamily
import com.yuqi.portal.ui.theme.tabNum

/** 状态配色，深色模式下用更亮的同色系保证可读性。 */
data class StatusColors(
    val ok: Color,
    val warn: Color,
    val danger: Color,
    val neutral: Color
)

@Composable
fun statusColors(): StatusColors {
    val scheme = MaterialTheme.colorScheme
    return if (isDarkSurface()) {
        StatusColors(
            ok = Color(0xFF45D9A0),
            warn = Color(0xFFF2B457),
            danger = Color(0xFFFF7A6B),
            neutral = scheme.onSurfaceVariant
        )
    } else {
        StatusColors(
            ok = Color(0xFF12805C),
            warn = Color(0xFF9A6413),
            danger = Color(0xFFC0392B),
            neutral = scheme.onSurfaceVariant
        )
    }
}

/** 图表配色：下载青碧、上传琥珀。 */
@Composable
fun chartColors(): Pair<Color, Color> {
    val down = MaterialTheme.colorScheme.primary
    val up = if (isDarkSurface()) Color(0xFFF3B562) else Color(0xFFC2761A)
    return down to up
}

/**
 * 页面标题区（1.5.5 版）。
 *
 * 结构从「大标题 + 说明」改成「索引行 + 标题 + 说明」：
 * 索引行由等宽编号（01 / 02 / 03）+ 细横线 + 小字标签组成，页名收小一档，
 * 整屏的视觉重心交给内容面板，标题只负责定位。
 */
@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    index: String? = null,
    kicker: String? = null,
    trailing: @Composable (RowScope.() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (index != null) {
                    Text(
                        text = index,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = monoFamily,
                            letterSpacing = 1.5.sp
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                if (!kicker.isNullOrBlank()) {
                    Text(
                        text = kicker,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (trailing != null) {
                Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 统一卡片：大圆角 + 1px 发丝描边、零阴影。
 * 不用 shadowElevation 既符合新设计的分层方式，也省掉每帧的阴影绘制。
 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDarkSurface()) 0.55f else 0.85f))
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

/** 卡片内的小标题行（1.5.5）：左侧一条竖线做锚点，标题 + 可选说明 / 右侧操作。 */
@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable (RowScope.() -> Unit)? = null
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
        )
        Spacer(modifier = Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

/** 圆角状态标签：默认带小圆点，状态一眼可辨。 */
@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    dot: Boolean = true
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = if (isDarkSurface()) 0.18f else 0.12f),
        contentColor = color
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dot) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/** 圆角图标砖：设置项、指标块的统一图形语言。 */
@Composable
fun IconTile(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.34f))
            .background(tint.copy(alpha = if (isDarkSurface()) 0.20f else 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/** 指标块：小标签 + 等宽数字 + 可选单位。 */
@Composable
fun StatBlock(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    unit: String? = null,
    valueStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.headlineSmall
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = valueStyle.copy(fontFeatureSettings = tabNum),
                fontWeight = FontWeight.SemiBold,
                color = valueColor,
                maxLines = 1
            )
            if (unit != null) {
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

/** 兼容旧调用：上方标签、下方数值的一列。 */
@Composable
fun MetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start
) {
    Column(modifier = modifier, horizontalAlignment = horizontalAlignment) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = tabNum),
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}

/** 设置项：图标砖 + 标题/说明 + 右侧值或箭头。 */
@Composable
fun SettingRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 2.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon = icon, tint = iconTint)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (value != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(6.dp))
            trailing()
        } else if (onClick != null) {
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = "›",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            )
        }
    }
}

/** 分段选择器：胶囊底槽 + 滑块，替代一排 FilterChip。 */
@Composable
fun SegmentedPill(
    options: List<String>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val spacing = 4.dp
    val pad = 4.dp
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var dragPosition by remember { mutableFloatStateOf(-1f) }
    // 选项数量会变（如并行会话 4 段 ↔ 2 段）：滑块目标必须夹在合法格子里，
    // 否则 Animatable 会带着旧索引跑到轨道外面，出现滑块错位或回弹
    val maxIndex = (options.size - 1).coerceAtLeast(0)
    // 选中变化时滑块弹性落位：松手后不是硬跳，而是一小段带阻尼的滑行
    val settledPos = remember { Animatable(selectedIndex.coerceIn(0, maxIndex).toFloat()) }
    LaunchedEffect(selectedIndex, maxIndex) {
        settledPos.animateTo(
            targetValue = selectedIndex.coerceIn(0, maxIndex).toFloat(),
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
        )
        // 选项变少时把残留的拖动位置一并清掉，滑块不会被夹在已经消失的格子上
        if (dragPosition > maxIndex) dragPosition = -1f
    }

    val glassShape = RoundedCornerShape(999.dp)
    val latestSelected by rememberUpdatedState(selectedIndex)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(glassShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, Color.White.copy(alpha = 0.55f), glassShape)
            .padding(pad)
    ) {
        val count = options.size
        val itemWidth = (maxWidth - spacing * (count - 1)) / count
        val stepPx = with(LocalDensity.current) { (itemWidth + spacing).toPx() }
        val itemWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
        // 手指位置换算成“第几个格”：算的是滑块中心跟手，所以要减掉半个格子
        fun positionOf(x: Float): Float =
            ((x - itemWidthPx / 2f) / stepPx).coerceIn(0f, (count - 1).toFloat())
        val settled = selectedIndex.coerceIn(0, count - 1)
        // 拖动中按手指位置算，松手后回到真实选中值
        val shownIndex = if (dragPosition < 0f) settled else dragPosition.roundToInt().coerceIn(0, count - 1)

        Box(
            modifier = Modifier
                .offset {
                    val pos = if (dragPosition < 0f) settledPos.value.coerceIn(0f, maxIndex.toFloat()) else dragPosition
                    IntOffset((pos * stepPx).roundToInt(), 0)
                }
                .width(itemWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(999.dp))
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(spacing)
        ) {
            options.forEachIndexed { index, label ->
                val active = index == shownIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        // 手势层：按下就把这一下“抢过来”，外层的分页就不会把它当成翻页；
        // 点一下就选中，按住横拖时滑块跟着手指走，松手落位。
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(count, stepPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        var dragging = false
                        val startX = down.position.x
                        var lastX = startX
                        var lastBucket = positionOf(startX).roundToInt()
                        dragPosition = positionOf(startX)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            lastX = change.position.x
                            if (!dragging && abs(lastX - startX) > viewConfiguration.touchSlop) {
                                dragging = true
                            }
                            if (dragging) {
                                val pos = positionOf(lastX)
                                dragPosition = pos
                                // 每跨过一格给一次轻微触感
                                val bucket = pos.roundToInt()
                                if (bucket != lastBucket) {
                                    lastBucket = bucket
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                change.consume()
                            }
                        }
                        if (dragging) {
                            val target = dragPosition.roundToInt().coerceIn(0, count - 1)
                            // 先把滑块对准落点再交回状态，避免松手瞬间弹回旧位置
                            scope.launch {
                                settledPos.snapTo(target.toFloat())
                                dragPosition = -1f
                            }
                            if (target != latestSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelect(target)
                            }
                        } else {
                            dragPosition = -1f
                            val target = positionOf(startX).roundToInt().coerceIn(0, count - 1)
                            if (target != latestSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelect(target)
                        }
                    }
                }
        )
    }
}

/** 主操作按钮：大圆角、可禁用，带按压反馈（indication 交给 Surface 的 clickable）。 */
@Composable
fun PrimaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    container: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = Color.White,
    enabled: Boolean = true
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(22.dp),
        color = if (enabled) container else container.copy(alpha = 0.35f),
        contentColor = contentColor,
        onClick = onClick,
        enabled = enabled
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(text = text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** 次级按钮：描边胶囊。 */
@Composable
fun SoftButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true
) {
    Surface(
        modifier = modifier.heightIn(min = 38.dp),
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = if (isDarkSurface()) 0.16f else 0.10f),
        contentColor = color,
        onClick = onClick,
        enabled = enabled
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun HairlineDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDarkSurface()) 0.55f else 0.8f)
    )
}

/** 空态：图形 + 标题 + 说明，替代一句干巴巴的灰色文字。 */
@Composable
fun EmptyHint(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        IconTile(icon = icon, tint = tint, size = 52.dp, iconSize = 26.dp)
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/** 骨架块：首帧占位，避免数据到达时整页高度跳动。 */
@Composable
fun SkeletonBlock(
    height: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDarkSurface()) 0.55f else 0.9f))
    )
}

/** 极简进度条（不用不定长动画，只在数值变化时平滑一次）。 */
@Composable
fun ThinProgress(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    track: Color = MaterialTheme.colorScheme.surfaceVariant
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(360),
        label = "thinProgress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(track)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(color)
        )
    }
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.2.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * 1.5.5 的「信号板」：一块深墨底的面板，浅色模式下也是深色。
 *
 * 整屏只有这一块深色，用来放最需要一眼看到的状态；其余内容退成浅色格栅，
 * 视线进来先落在状态上，而不是落在标题或卡片边框上。
 */
@Composable
fun SignalPanel(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.large,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = isDarkSurface()
    val panelColor = if (dark) Color(0xFF16241F) else Color(0xFF10201C)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(panelColor, if (dark) Color(0xFF111B18) else Color(0xFF0A1512))
                )
            )
            .padding(18.dp),
        content = content
    )
}

/**
 * 编号面板头：01 / 02 这种索引 + 标题 + 说明，右侧可放状态或按钮。
 * 面板之间靠这套索引形成顺序感，页面不再是一堆并列卡片。
 */
@Composable
fun PanelHeader(
    index: String,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable (RowScope.() -> Unit)? = null
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            text = index,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = monoFamily,
                letterSpacing = 1.sp
            ),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Caption(subtitle)
            }
        }
        if (trailing != null) Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}

/** 指标格：标签在上、等宽数值在下，左下角可带一句脚注。 */
@Composable
fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    footnote: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDarkSurface()) 0.55f else 0.75f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDarkSurface()) 0.45f else 0.55f),
                MaterialTheme.shapes.medium
            )
            .padding(horizontal = 13.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = tabNum),
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1
            )
            if (unit != null) {
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
        if (footnote != null) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = footnote,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/** 自检项芯片：一个小圆点 + 名称 + 值，两列排布。 */
@Composable
fun CheckChip(
    label: String,
    value: String,
    ok: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = statusColors()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDarkSurface()) 0.5f else 0.7f))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (ok) colors.ok else colors.warn)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = if (ok) MaterialTheme.colorScheme.onSurface else colors.warn,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 字标头像：设备名首字 + 稳定配色，替代通用小人图标。 */
@Composable
fun Monogram(name: String, online: Boolean, modifier: Modifier = Modifier, size: Dp = 42.dp) {
    val palette = listOf(
        Color(0xFF0B6B5B), Color(0xFF3E6B8C), Color(0xFF7A5B8E),
        Color(0xFF8A5A2B), Color(0xFF2F6B4A), Color(0xFF6B5B2B)
    )
    val seed = (name.hashCode().let { if (it < 0) -it else it }) % palette.size
    val tint = palette[seed]
    val letter = name.trim().take(1).ifBlank { "?" }.uppercase()
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(
                if (online) tint.copy(alpha = if (isDarkSurface()) 0.35f else 0.16f)
                else MaterialTheme.colorScheme.surfaceVariant
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (online) tint else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

