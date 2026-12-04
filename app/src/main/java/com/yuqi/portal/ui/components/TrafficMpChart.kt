package com.yuqi.portal.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter
import com.yuqi.portal.util.Formatters

/**
 * 基于 MPAndroidChart 的 Compose 封装：60 点上下行速率曲线。
 *
 * 只做「渲染 + 每次状态更新替换数据」，不开启手势与动画循环，
 * 保证 2 秒一次刷新时不会掉帧；坐标轴按 KB/s、MB/s 自动格式化。
 */
@Composable
fun TrafficMpChart(
    down: List<Long>,
    up: List<Long>,
    modifier: Modifier = Modifier,
    height: Dp = 168.dp
) {
    val (downColor, upColor) = chartColors()
    val grid = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
    val label = MaterialTheme.colorScheme.onSurfaceVariant

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        factory = { context ->
            LineChart(context).apply {
                description.isEnabled = false
                legend.isEnabled = false
                setTouchEnabled(false)
                setScaleEnabled(false)
                isDoubleTapToZoomEnabled = false
                setDrawGridBackground(false)
                setDrawBorders(false)
                setNoDataText("暂无流量数据")
                setNoDataTextColor(label.toArgb())
                setExtraOffsets(2f, 8f, 8f, 2f)
                axisRight.isEnabled = false
                axisLeft.apply {
                    setDrawAxisLine(false)
                    setDrawGridLines(true)
                    gridColor = grid.toArgb()
                    gridLineWidth = 0.6f
                    textColor = label.toArgb()
                    textSize = 9f
                    axisMinimum = 0f
                    isGranularityEnabled = true
                    valueFormatter = object : ValueFormatter() {
                        override fun getFormattedValue(value: Float): String =
                            Formatters.rate(value.toLong())
                    }
                }
                xAxis.apply {
                    setDrawAxisLine(false)
                    setDrawGridLines(false)
                    textColor = label.toArgb()
                    textSize = 9f
                    position = XAxis.XAxisPosition.BOTTOM
                    granularity = 1f
                    valueFormatter = AxisLabelFormatter()
                }
            }
        },
        update = { chart ->
            val count = maxOf(down.size, up.size)
            val downEntries = ArrayList<Entry>(down.size)
            down.forEachIndexed { index, value -> downEntries.add(Entry(index.toFloat(), value.toFloat())) }
            val upEntries = ArrayList<Entry>(up.size)
            up.forEachIndexed { index, value -> upEntries.add(Entry(index.toFloat(), value.toFloat())) }

            if (downEntries.isEmpty() && upEntries.isEmpty()) {
                chart.clear()
                return@AndroidView
            }

            val downSet = LineDataSet(downEntries, "下载").apply {
                color = downColor.toArgb()
                lineWidth = 2.2f
                mode = LineDataSet.Mode.CUBIC_BEZIER
                setDrawCircles(false)
                setDrawValues(false)
                setDrawFilled(true)
                fillColor = downColor.toArgb()
                fillAlpha = 38
                isHighlightEnabled = false
            }
            val upSet = LineDataSet(upEntries, "上传").apply {
                color = upColor.toArgb()
                lineWidth = 2.0f
                mode = LineDataSet.Mode.CUBIC_BEZIER
                setDrawCircles(false)
                setDrawValues(false)
                setDrawFilled(true)
                fillColor = upColor.toArgb()
                fillAlpha = 26
                isHighlightEnabled = false
            }

            val peak = maxOf(1024L, down.maxOrNull() ?: 0L, up.maxOrNull() ?: 0L)
            chart.axisLeft.axisMaximum = peak * 1.18f
            ChartState.count = count
            chart.data = LineData(downSet, upSet)
            chart.setVisibleXRangeMaximum(count.toFloat())
            chart.notifyDataSetChanged()
            chart.invalidate()
        }
    )
}

private object ChartState {
    @Volatile
    var count: Int = 0
}

/** x 轴只标「−2 分」与「现在」。点数通过 [ChartState] 共享，避免反射取值。 */
private class AxisLabelFormatter : ValueFormatter() {
    override fun getFormattedValue(value: Float): String {
        val total = ChartState.count
        if (total <= 1) return ""
        val fromEnd = (total - 1 - value).toInt()
        return when (fromEnd) {
            0 -> "现在"
            total - 1 -> "−2 分"
            else -> ""
        }
    }
}
