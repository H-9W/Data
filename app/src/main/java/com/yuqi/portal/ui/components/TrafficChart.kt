package com.yuqi.portal.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuqi.portal.ui.theme.tabNum
import com.yuqi.portal.util.Formatters
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 纯 Compose 绘制的双线流量图。
 *
 * 1.2.1 起用它替代 MPAndroidChart，1.2 之后又补了三层动画，但都刻意做得很轻：
 *
 * - 入场：曲线按 x 比例裁切生长，网格同步淡入，只在首次显示时跑一次（620ms）；
 * - 采样：每 2 秒一次新数据，只把「最后一个点」从底部弹到目标高度（460ms），不重算整条曲线；
 * - 末端：脉冲光点放在独立的 22dp 小画布里，主曲线的静态绘制不会被它逐帧重绘，不影响翻页流畅度。
 *
 * 归一化控制点按数据缓存，数据不变就完全不重算；文字交给 Compose Text 定位，Canvas 里不做文本测量。
 */
@Composable
fun TrafficChart(
    down: List<Long>,
    up: List<Long>,
    modifier: Modifier = Modifier,
    height: Dp = 168.dp,
    // 只在所在页面可见时运行动画：切到别的页后呼吸点与弹入完全停掉，不再逐帧重绘
    active: Boolean = true
) {
    val (downColor, upColor) = chartColors()
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val empty = down.size < 2 && up.size < 2

    val peak = remember(down, up) {
        max(1024L, (down.maxOrNull() ?: 0L).coerceAtLeast(up.maxOrNull() ?: 0L))
    }
    val downNorm = remember(down, peak) { normalize(down, peak) }
    val upNorm = remember(up, peak) { normalize(up, peak) }

    // 入场生长：只在第一次出现时跑一次，之后不再重复
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(durationMillis = 620, easing = FastOutSlowInEasing)) }

    // 新采样：末端点从底部弹到目标位置，避免曲线「一帧跳一格」的生硬感
    val tipLift = remember { Animatable(1f) }
    val latestActive by rememberUpdatedState(active)
    LaunchedEffect(down.lastOrNull(), up.lastOrNull(), down.size) {
        // 页面不可见时直接落到稳定态：不启动动画，也就不会在后台逐帧重绘
        if (!latestActive) {
            tipLift.snapTo(1f)
            return@LaunchedEffect
        }
        tipLift.snapTo(0f)
        tipLift.animateTo(1f, tween(durationMillis = 460, easing = FastOutSlowInEasing))
    }

    // 末端的呼吸光点：独立小画布，动画只重绘这一小块；不可见时连动画都不创建
    val pulsePhase: Float = if (active && !empty) {
        val pulse = rememberInfiniteTransition(label = "trafficPulse")
        val phase by pulse.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1700, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "trafficPulsePhase"
        )
        phase
    } else {
        // 1f 表示脉冲扩散结束：只留一个静止的实心点，不产生任何动画帧
        1f
    }
    var chartSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            // 高度恒定：没数据时只把文字居中，卡片不会突然缩一截再弹回来
            .height(height)
    ) {
        if (empty) {
            // 空态也把网格画出来，卡片是一个「空图表」而不是一大块白
            Canvas(modifier = Modifier.fillMaxSize()) {
                val top = 2.dp.toPx()
                val bottom = size.height - 1.dp.toPx()
                for (i in 0..2) {
                    val y = top + (bottom - top) * i / 2f
                    drawLine(
                        color = gridColor.copy(alpha = gridColor.alpha * 0.75f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }
            }
            Text(
                text = "暂无流量数据",
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelMedium,
                color = labelColor
            )
            return@Box
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "峰值 ${Formatters.rate(peak)}",
                style = TextStyle(fontSize = 10.sp, fontFeatureSettings = tabNum, color = labelColor)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { chartSize = it }
                ) {
                    val top = 2.dp.toPx()
                    val bottom = size.height - 1.dp.toPx()
                    val usable = bottom - top
                    val reveal = grow.value

                    for (i in 0..2) {
                        val y = top + usable * i / 2f
                        drawLine(
                            color = gridColor.copy(alpha = gridColor.alpha * reveal),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 0.8.dp.toPx()
                        )
                    }

                    // 只画已经“生长”出来的那一段，曲线像从左往右被描出来
                    clipRect(right = size.width * reveal) {
                        drawSeries(downNorm, downColor, top, usable, tipLift.value)
                        drawSeries(upNorm, upColor, top, usable, tipLift.value)
                    }

                    // 生长过程中，笔尖带一个柔和的光晕
                    if (reveal < 0.999f) {
                        val x = size.width * reveal
                        val y = yAt(downNorm, reveal, top, usable)
                            ?: yAt(upNorm, reveal, top, usable)
                        if (y != null) {
                            drawCircle(
                                color = downColor.copy(alpha = 0.16f),
                                radius = 7.dp.toPx(),
                                center = Offset(x, y)
                            )
                            drawCircle(
                                color = downColor,
                                radius = 2.4.dp.toPx(),
                                center = Offset(x, y)
                            )
                        }
                    }
                }

                TipPulse(
                    chartSize = chartSize,
                    lastNorm = downNorm,
                    tipLift = tipLift.value,
                    color = downColor,
                    phase = pulsePhase
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "−2 分", style = TextStyle(fontSize = 10.sp, color = labelColor))
                Text(text = "现在", style = TextStyle(fontSize = 10.sp, color = labelColor))
            }
        }
    }
}

/** 末端呼吸光点：单独一层，不参与主曲线重绘。 */
@Composable
private fun TipPulse(
    chartSize: IntSize,
    lastNorm: FloatArray,
    tipLift: Float,
    color: Color,
    phase: Float
) {
    if (chartSize.width <= 0 || chartSize.height <= 0 || lastNorm.size < 2) return
    val density = LocalDensity.current
    val boxDp = 22.dp
    val boxPx = with(density) { boxDp.toPx() }
    val topPx = with(density) { 2.dp.toPx() }
    val bottomPx = chartSize.height - with(density) { 1.dp.toPx() }
    val usable = bottomPx - topPx
    val targetY = topPx + usable * (1f - lastNorm[lastNorm.size - 1])
    // 与主曲线最后一个点一致的弹入位移，落点重合
    val lastY = (chartSize.height + (targetY - chartSize.height) * tipLift)
        .coerceIn(topPx, bottomPx)
    val xPx = chartSize.width - with(density) { 3.dp.toPx() }

    Canvas(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (xPx - boxPx).roundToInt(),
                    y = (lastY - boxPx / 2f).roundToInt()
                )
            }
            .size(boxDp)
    ) {
        val center = Offset(size.width - 0.5f, size.height / 2f)
        drawCircle(
            color = color.copy(alpha = 0.34f * (1f - phase)),
            radius = (2.2f + 7f * phase).dp.toPx(),
            center = center
        )
        drawCircle(color = color.copy(alpha = 0.92f), radius = 2.2.dp.toPx(), center = center)
    }
}

/** 归一化：x 为 0..1 的索引比例，y 为 0..1 的数值比例（1 表示峰值）。 */
private fun normalize(values: List<Long>, peak: Long): FloatArray {
    if (values.size < 2) return FloatArray(0)
    val out = FloatArray(values.size * 2)
    val stepX = 1f / (values.size - 1)
    for (i in values.indices) {
        out[i * 2] = i * stepX
        out[i * 2 + 1] = (values[i].toFloat() / peak.toFloat()).coerceIn(0f, 1f)
    }
    return out
}

/** 按 x 比例取曲线上的 y（用于生长时的笔尖光晕）。 */
private fun DrawScope.yAt(norm: FloatArray, fraction: Float, top: Float, usable: Float): Float? {
    if (norm.size < 4) return null
    val x = fraction.coerceIn(0f, 1f)
    var prevX = norm[0]
    var prevY = norm[1]
    for (i in 2 until norm.size step 2) {
        val nextX = norm[i]
        if (x <= nextX) {
            val span = (nextX - prevX).takeIf { it > 0f } ?: return null
            val t = ((x - prevX) / span).coerceIn(0f, 1f)
            val value = prevY + (norm[i + 1] - prevY) * t
            return top + usable * (1f - value.coerceIn(0f, 1f))
        }
        prevX = nextX
        prevY = norm[i + 1]
    }
    return top + usable * (1f - norm[norm.size - 1])
}

private fun DrawScope.drawSeries(
    norm: FloatArray,
    color: Color,
    top: Float,
    usable: Float,
    tipBlend: Float
) {
    if (norm.size < 4) return
    val points = ArrayList<Offset>(norm.size / 2)
    for (i in norm.indices step 2) {
        points.add(Offset(norm[i] * size.width, top + usable * (1f - norm[i + 1])))
    }
    // 新采样点从底部弹入：只改最后一个点，曲线其余部分完全不动
    if (tipBlend < 1f) {
        val target = points[points.size - 1]
        points[points.size - 1] = Offset(target.x, size.height + (target.y - size.height) * tipBlend)
    }

    val line = Path()
    line.moveTo(points[0].x, points[0].y)
    // 二次贝塞尔：比 Catmull-Rom 少一轮控制点计算，平滑度足够
    for (i in 0 until points.size - 1) {
        val p1 = points[i]
        val p2 = points[i + 1]
        line.quadraticTo(p1.x, p1.y, (p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
    }
    line.lineTo(points.last().x, points.last().y)

    val area = Path().apply {
        addPath(line)
        lineTo(points.last().x, size.height)
        lineTo(points[0].x, size.height)
        close()
    }
    drawPath(
        path = area,
        brush = Brush.verticalGradient(
            colors = listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f)),
            startY = top,
            endY = size.height
        )
    )
    // 一笔柔和的外发光，让曲线有一点玻璃质感（静态绘制，不影响动画开销）
    drawPath(
        path = line,
        color = color.copy(alpha = 0.16f),
        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = line,
        color = color,
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawCircle(color = color, radius = 2.4.dp.toPx(), center = points.last())
}
