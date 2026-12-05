package com.yuqi.portal.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.max

/**
 * 设备卡片内的迷你双线流量图。
 *
 * 1.2.1 起把归一化坐标按数据缓存，并把原来两层描边（发光 + 主线）收成一层：
 * 列表里每台设备一张图，采样刷新时省下的开销会按设备数量放大。
 */
@Composable
fun MiniTrafficChart(
    down: List<Long>,
    up: List<Long>,
    modifier: Modifier = Modifier
) {
    val (downColor, upColor) = chartColors()
    val peak = remember(down, up) {
        max(1024L, (down.maxOrNull() ?: 0L).coerceAtLeast(up.maxOrNull() ?: 0L))
    }
    val downNorm = remember(down, peak) { normalizeMini(down, peak) }
    val upNorm = remember(up, peak) { normalizeMini(up, peak) }

    Canvas(modifier = modifier.fillMaxWidth().height(40.dp)) {
        drawMiniSeries(downNorm, downColor)
        drawMiniSeries(upNorm, upColor)
    }
}

/** 归一化到 0..1，y 已经反过来（1 表示贴近顶部）。 */
private fun normalizeMini(values: List<Long>, peak: Long): FloatArray {
    if (values.size < 2) return FloatArray(0)
    val out = FloatArray(values.size * 2)
    val stepX = 1f / (values.size - 1)
    for (i in values.indices) {
        out[i * 2] = i * stepX
        out[i * 2 + 1] = (values[i].toFloat() / peak.toFloat()).coerceIn(0f, 1f)
    }
    return out
}

private fun DrawScope.drawMiniSeries(norm: FloatArray, color: Color) {
    if (norm.size < 4) return
    val usable = size.height * 0.86f
    val points = ArrayList<Offset>(norm.size / 2)
    for (i in norm.indices step 2) {
        points.add(Offset(norm[i] * size.width, size.height - norm[i + 1] * usable))
    }

    val line = Path()
    line.moveTo(points[0].x, points[0].y)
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
            colors = listOf(color.copy(alpha = 0.20f), color.copy(alpha = 0f)),
            startY = 0f,
            endY = size.height
        )
    )
    drawPath(
        path = line,
        color = color,
        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawCircle(color = color, radius = 2.dp.toPx(), center = points.last())
}
