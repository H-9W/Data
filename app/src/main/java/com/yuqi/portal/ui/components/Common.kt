package com.yuqi.portal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuqi.portal.ui.theme.isDarkSurface

/** 状态配色，深色模式下使用更亮的同色系以保证可读性。 */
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
            ok = Color(0xFF3DDC97),
            warn = Color(0xFFF0A94A),
            danger = Color(0xFFFF6B5E),
            neutral = scheme.onSurfaceVariant
        )
    } else {
        StatusColors(
            ok = Color(0xFF12805C),
            warn = Color(0xFFB45309),
            danger = Color(0xFFC0392B),
            neutral = scheme.onSurfaceVariant
        )
    }
}

/** 图表配色：下载青绿、上传琥珀。 */
@Composable
fun chartColors(): Pair<Color, Color> {
    val down = MaterialTheme.colorScheme.primary
    val up = if (isDarkSurface()) Color(0xFFF5B453) else Color(0xFFD97706)
    return down to up
}

/** 统一的圆角卡片容器。 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        )
    ) {
        Column(modifier = Modifier.padding(18.dp), content = content)
    }
}

/** 圆角状态标签。 */
@Composable
fun StatusPill(label: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        contentColor = color
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** 指标列：上方小标签，下方数值。 */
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
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}
