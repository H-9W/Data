package com.yuqi.portal.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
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
 */
@Composable
fun MiniTrafficChart(
    down: List<Long>,
    up: List<Long>,
    modifier: Modifier = Modifier
) {
    val (downColor, upColor) = chartColors()
    Canvas(modifier = modifier.fillMaxWidth().height(40.dp)) {
        val peak = maxOf(1024L, down.maxOrNull() ?: 0L, up.maxOrNull() ?: 0L)
        val maxValue = peak * 1.1f
        drawMiniSeries(down, downColor, maxValue)
        drawMiniSeries(up, upColor, maxValue)
    }
}

private fun DrawScope.drawMiniSeries(values: List<Long>, color: Color, maxValue: Float) {
    if (values.size < 2) return
    val stepX = size.width / (values.size - 1)
    val usableHeight = size.height * 0.86f
    val points = values.mapIndexed { index, value ->
        val ratio = (value / maxValue).coerceIn(0f, 1f)
        Offset(index * stepX, size.height - ratio * usableHeight)
    }

    val line = smoothPath(points)

    val area = Path().apply {
        addPath(line)
        lineTo(points.last().x, size.height)
        lineTo(points.first().x, size.height)
        close()
    }
    drawPath(
        path = area,
        brush = Brush.verticalGradient(
            colors = listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f)),
            startY = 0f,
            endY = size.height
        )
    )

    drawPath(
        path = line,
        color = color.copy(alpha = 0.20f),
        style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = line,
        color = color,
        style = Stroke(
            width = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
    drawCircle(color = color, radius = 2.dp.toPx(), center = points.last())
}
