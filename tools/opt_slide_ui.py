import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()

# ---- imports ----
s = s.replace("import androidx.compose.animation.core.tween",
"""import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween""", 1)
s = s.replace("import androidx.compose.foundation.pager.HorizontalPager",
"""import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance""", 1)
s = s.replace("import androidx.compose.ui.platform.LocalDensity",
"""import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.sp""", 1)

# ---- pager: 明确 fling 行为，一次只翻一页 ----
s = s.replace("""                beyondViewportPageCount = tabs.size - 1,
                pageSpacing = 0.dp""",
"""                beyondViewportPageCount = tabs.size - 1,
                pageSpacing = 0.dp,
                // 一次手势最多翻一页：轻扫不会一下甩过两页，落点更稳
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    pagerSnapDistance = PagerSnapDistance.atMost(1)
                )""", 1)

# ---- dock: 触感 + 惯性 ----
s = s.replace("""    val spacing = 6.dp
    val scope = rememberCoroutineScope()
    var dockDrag by remember { mutableFloatStateOf(-1f) }""",
"""    val spacing = 6.dp
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var dockDrag by remember { mutableFloatStateOf(-1f) }""", 1)

old_gesture = """                        .pointerInput(PortalTab.entries.size, stepPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                val count = PortalTab.entries.size
                                fun positionOf(x: Float): Float =
                                    ((x - itemWidthPx / 2f) / stepPx).coerceIn(0f, (count - 1).toFloat())
                                val startX = down.position.x
                                var lastX = startX
                                var dragging = false
                                dockDrag = positionOf(startX)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    lastX = change.position.x
                                    if (!dragging && abs(lastX - startX) > viewConfiguration.touchSlop) dragging = true
                                    if (dragging) {
                                        dockDrag = positionOf(lastX)
                                        change.consume()
                                    }
                                }
                                val target = (if (dragging) dockDrag else positionOf(startX))
                                    .roundToInt().coerceIn(0, count - 1)
                                dockDrag = -1f
                                scope.launch { pagerState.animateScrollToPage(target, animationSpec = tween(240)) }
                            }
                        }"""

new_gesture = """                        .pointerInput(PortalTab.entries.size, stepPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                val count = PortalTab.entries.size
                                fun positionOf(x: Float): Float =
                                    ((x - itemWidthPx / 2f) / stepPx).coerceIn(0f, (count - 1).toFloat())
                                val tracker = VelocityTracker()
                                val startX = down.position.x
                                var lastX = startX
                                var dragging = false
                                // 跨过一格就给一次轻微触感，横滑时手上有“咔哒”的段落感
                                var lastBucket = positionOf(startX).roundToInt()
                                dockDrag = positionOf(startX)
                                tracker.addPosition(down.uptimeMillis, down.position)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    lastX = change.position.x
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    if (!dragging && abs(lastX - startX) > viewConfiguration.touchSlop) dragging = true
                                    if (dragging) {
                                        val pos = positionOf(lastX)
                                        dockDrag = pos
                                        val bucket = pos.roundToInt()
                                        if (bucket != lastBucket) {
                                            lastBucket = bucket
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        change.consume()
                                    }
                                }
                                val base = (if (dragging) dockDrag else positionOf(startX)).roundToInt()
                                // 快速一挥（约 300dp/s 以上）直接多走一格，慢拖仍按落点就近吸附
                                val vx = if (dragging) tracker.calculateVelocity().x else 0f
                                val flingStep = when {
                                    vx > 900f -> 1
                                    vx < -900f -> -1
                                    else -> 0
                                }
                                val target = (base + flingStep).coerceIn(0, count - 1)
                                if (target != pagerState.currentPage) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                dockDrag = -1f
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        target,
                                        animationSpec = tween(280, easing = FastOutSlowInEasing)
                                    )
                                }
                            }
                        }"""

assert old_gesture in s, "dock gesture block not found"
s = s.replace(old_gesture, new_gesture, 1)

# ---- 图标/文字细节 ----
s = s.replace("""                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )""",
"""                    tint = tint,
                    modifier = Modifier.size(23.dp)
                )""", 1)
s = s.replace("""                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)""",
"""                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                            .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape)""", 1)
s = s.replace("""                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = tint""",
"""                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.3.sp),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = tint""", 1)

io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("MainActivity patched")
