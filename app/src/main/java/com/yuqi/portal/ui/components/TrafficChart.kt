package com.yuqi.portal.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.yuqi.portal.util.Formatters
import kotlin.math.max

/**
 * 总速率折线图：下载青绿、上传琥珀，含网格与面积渐变，最多渲染 60 个点。
 */
@Composable
fun TrafficChart(
    down: List<Long>,
    up: List<Long>,
    modifier: Modifier = Modifier
) {
    val (downColor, upColor) = chartColors()
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)

    androidx.compose.foundation.layout.Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChartLegend("下载", downColor, down.lastOrNull() ?: 0L)
            ChartLegend("上传", upColor, up.lastOrNull() ?: 0L)
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (down.isEmpty() && up.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "暂无流量数据",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 7.dp.toPx()))
                val cols = 4
                for (i in 0..cols) {
                    val x = size.width * i / cols
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f, pathEffect = dash)
                }
                for (i in 0..3) {
                    val y = size.height * i / 3f
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f, pathEffect = dash)
                }

                // 以峰值的 1.15 倍作为上限，避免曲线长期贴顶
                val peak = max(1024L, maxOf(down.maxOrNull() ?: 0L, up.maxOrNull() ?: 0L))
                val maxValue = peak * 1.15f

                drawSeries(down, downColor, maxValue)
                drawSeries(up, upColor, maxValue)
            }
        }
    }
}

private fun DrawScope.drawSeries(values: List<Long>, color: Color, maxValue: Float) {
    if (values.size < 2) return
    val stepX = size.width / (values.size - 1)
    val usableHeight = size.height * 0.92f
    val points = values.mapIndexed { index, value ->
        val ratio = (value / maxValue).coerceIn(0f, 1f)
        Offset(index * stepX, size.height - ratio * usableHeight)
    }

    val line = smoothPath(points)

    // 面积渐变
    val area = Path().apply {
        addPath(line)
        lineTo(points.last().x, size.height)
        lineTo(points.first().x, size.height)
        close()
    }
    drawPath(
        path = area,
        brush = Brush.verticalGradient(
            colors = listOf(color.copy(alpha = 0.34f), color.copy(alpha = 0.05f), color.copy(alpha = 0f)),
            startY = 0f,
            endY = size.height
        )
    )

    // 外层光晕 + 主线
    drawPath(
        path = line,
        color = color.copy(alpha = 0.18f),
        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = line,
        color = color,
        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 末端高亮圆点
    val last = points.last()
    drawCircle(color = color.copy(alpha = 0.22f), radius = 7.dp.toPx(), center = last)
    drawCircle(color = color, radius = 3.5.dp.toPx(), center = last)
}

/** Catmull-Rom 转三次贝塞尔，得到平滑曲线。 */
internal fun smoothPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points.first().x, points.first().y)
    if (points.size == 1) return path
    for (i in 0 until points.size - 1) {
        val p0 = points[if (i > 0) i - 1 else i]
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = points[if (i + 2 < points.size) i + 2 else i + 1]
        val c1 = Offset(p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f)
        val c2 = Offset(p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f)
        path.cubicTo(c1.x, c1.y, c2.x, c2.y, p2.x, p2.y)
    }
    return path
}

@Composable
private fun ChartLegend(label: String, color: Color, current: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color = color, shape = CircleShape)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = Formatters.rate(current),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = color
        )
    }
}
