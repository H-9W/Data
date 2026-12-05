import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\components\Common.kt"
s = io.open(p, encoding="utf-8").read()

start = s.index("        // 手势层：点一下就选中")
end = s.index("    }\n}\n", start)
tail = s[end:]

new = '''        // 手势层：按下就把这一下“抢过来”，外层的分页就不会把它当成翻页；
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
                        dragPosition = (startX / stepPx).coerceIn(0f, (count - 1).toFloat())
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            lastX = change.position.x
                            if (!dragging && abs(lastX - startX) > viewConfiguration.touchSlop) {
                                dragging = true
                            }
                            if (dragging) {
                                dragPosition = (lastX / stepPx).coerceIn(0f, (count - 1).toFloat())
                                change.consume()
                            }
                        }
                        if (dragging) {
                            val target = dragPosition.roundToInt().coerceIn(0, count - 1)
                            dragPosition = -1f
                            if (target != selectedIndex) onSelect(target)
                        } else {
                            dragPosition = -1f
                            val target = (startX / stepPx).roundToInt().coerceIn(0, count - 1)
                            onSelect(target)
                        }
                    }
                }
        )
'''
s = s[:start] + new + tail

add = """import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlin.math.abs
"""
s = s.replace("import androidx.compose.foundation.gestures.detectHorizontalDragGestures\n", add, 1)
s = s.replace("import androidx.compose.foundation.gestures.detectTapGestures\n", "", 1)
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("gesture ok")
