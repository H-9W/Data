import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\components\Common.kt"
s = io.open(p, encoding="utf-8").read()

s = s.replace("import androidx.compose.animation.core.animateFloatAsState",
"""import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring""", 1)
s = s.replace("import androidx.compose.runtime.getValue",
"""import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue""", 1)
s = s.replace("import androidx.compose.ui.platform.LocalDensity",
"""import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback""", 1)

old_head = """    val spacing = 4.dp
    val pad = 4.dp
    var dragPosition by remember { mutableFloatStateOf(-1f) }

    val glassShape = RoundedCornerShape(999.dp)"""
new_head = """    val spacing = 4.dp
    val pad = 4.dp
    val haptic = LocalHapticFeedback.current
    var dragPosition by remember { mutableFloatStateOf(-1f) }
    // 选中变化时滑块弹性落位：松手后不是硬跳，而是一小段带阻尼的滑行
    val settledPos = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        settledPos.animateTo(
            targetValue = selectedIndex.toFloat(),
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
        )
    }

    val glassShape = RoundedCornerShape(999.dp)"""
assert old_head in s
s = s.replace(old_head, new_head, 1)

old_offset = """                .offset {
                    val pos = if (dragPosition < 0f) settled.toFloat() else dragPosition
                    IntOffset((pos * stepPx).roundToInt(), 0)
                }"""
new_offset = """                .offset {
                    val pos = if (dragPosition < 0f) settledPos.value else dragPosition
                    IntOffset((pos * stepPx).roundToInt(), 0)
                }"""
assert old_offset in s
s = s.replace(old_offset, new_offset, 1)

old_loop = """                        var dragging = false
                        val startX = down.position.x
                        var lastX = startX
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
                                dragPosition = positionOf(lastX)
                                change.consume()
                            }
                        }"""
new_loop = """                        var dragging = false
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
                        }"""
assert old_loop in s
s = s.replace(old_loop, new_loop, 1)

old_rel = """                        if (dragging) {
                            val target = dragPosition.roundToInt().coerceIn(0, count - 1)
                            dragPosition = -1f
                            if (target != latestSelected) onSelect(target)
                        } else {
                            dragPosition = -1f
                            val target = positionOf(startX).roundToInt().coerceIn(0, count - 1)
                            onSelect(target)
                        }"""
new_rel = """                        if (dragging) {
                            val target = dragPosition.roundToInt().coerceIn(0, count - 1)
                            // 先把滑块对准落点再交回状态，避免松手瞬间弹回旧位置
                            settledPos.snapTo(target.toFloat())
                            dragPosition = -1f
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
                        }"""
assert old_rel in s
s = s.replace(old_rel, new_rel, 1)

io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("Common patched")
