import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\components\Common.kt"
s = io.open(p, encoding="utf-8").read()

start = s.index("@Composable\nfun SegmentedPill(")
# 找到该函数结尾：其后第一个 "\n}\n"（函数体顶层大括号闭合）
end = s.index("\n}\n", s.index("options.forEachIndexed", start)) + 3

new_fn = '''@Composable
fun SegmentedPill(
    options: List<String>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val spacing = 4.dp
    val pad = 4.dp
    var dragPosition by remember { mutableFloatStateOf(-1f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(pad)
    ) {
        val count = options.size
        val itemWidth = (maxWidth - spacing * (count - 1)) / count
        val stepPx = with(LocalDensity.current) { (itemWidth + spacing).toPx() }
        val settled = selectedIndex.coerceIn(0, count - 1)
        // 拖动中按手指位置算，松手后回到真实选中值
        val shownIndex = if (dragPosition < 0f) settled else dragPosition.roundToInt().coerceIn(0, count - 1)

        Box(
            modifier = Modifier
                .offset {
                    val pos = if (dragPosition < 0f) settled.toFloat() else dragPosition
                    IntOffset((pos * stepPx).roundToInt(), 0)
                }
                .width(itemWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surface)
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

        // 手势层：点一下就选中；按住横向拖动时选中块跟着手指走，松手落位
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(count, stepPx) {
                    fun indexAt(x: Float) = (x / stepPx).roundToInt().coerceIn(0, count - 1)
                    detectTapGestures { offset -> onSelect(indexAt(offset.x)) }
                }
                .pointerInput(count, stepPx) {
                    fun indexAt(x: Float) = (x / stepPx).roundToInt().coerceIn(0, count - 1)
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragPosition = (offset.x / stepPx).coerceIn(0f, (count - 1).toFloat())
                        },
                        onDragEnd = {
                            val target = dragPosition.roundToInt().coerceIn(0, count - 1)
                            dragPosition = -1f
                            if (target != selectedIndex) onSelect(target)
                        },
                        onDragCancel = { dragPosition = -1f }
                    ) { change, _ ->
                        dragPosition = (change.position.x / stepPx).coerceIn(0f, (count - 1).toFloat())
                        change.consume()
                    }
                }
        )
    }
}
'''
s = s[:start] + new_fn + s[end:]

add = """import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
"""
anchor = "import androidx.compose.foundation.layout.Arrangement\n"
s = s.replace(anchor, anchor + add, 1)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("segment ok")
