import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()

# ---- 1) 玻璃更透、更亮，让「毛玻璃」看得出来 ----
s = s.replace("""                        listOf(
                            glass.copy(alpha = if (dark) 0.78f else 0.96f),
                            glass.copy(alpha = if (dark) 0.56f else 0.74f)
                        )""",
"""                        listOf(
                            glass.copy(alpha = if (dark) 0.74f else 0.86f),
                            glass.copy(alpha = if (dark) 0.44f else 0.52f)
                        )""")
s = s.replace("""                .border(
                    1.dp,
                    Color.White.copy(alpha = if (dark) 0.16f else 0.72f),
                    glassShape
                )""",
"""                .border(
                    1.4.dp,
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (dark) 0.28f else 0.95f),
                            Color.White.copy(alpha = if (dark) 0.10f else 0.55f)
                        )
                    ),
                    glassShape
                )""")

# ---- 2) 整条导航支持按住横滑：选中块跟手，松手落到最近一页 ----
old_highlight = """                Box(
                    modifier = Modifier
                        .offset {
                            // 位置在摆放阶段算，不参与重组：拖动时每帧只挪这一小块
                            val page = pagerState.currentPage + pagerState.currentPageOffsetFraction
                            IntOffset((page * stepPx).roundToInt(), 0)
                        }
                        .width(itemWidth)
                        .height(56.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                )"""
new_highlight = """                val itemWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
                Box(
                    modifier = Modifier
                        .offset {
                            // 位置在摆放阶段算，不参与重组：拖动时每帧只挪这一小块
                            val page = if (dockDrag >= 0f) dockDrag
                            else pagerState.currentPage + pagerState.currentPageOffsetFraction
                            IntOffset((page * stepPx).roundToInt(), 0)
                        }
                        .width(itemWidth)
                        .height(iconRowHeight)
                        .clip(RoundedCornerShape(iconRowShape))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                                )
                            )
                        )
                )"""
assert old_highlight in s
s = s.replace(old_highlight, new_highlight)

# 手势层：整条胶囊都能横滑
old_row_end = """                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {"""
new_row_end = """                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {"""
s = s.replace(old_row_end, new_row_end)

# 在 Row 之后追加手势层：找到该 Row 块的结束（DockItem forEachIndexed 之后）
marker = """                    PortalTab.entries.forEachIndexed { index, tab ->
                        DockItem(
                            tab = tab,
                            selected = index == pagerState.currentPage,"""
assert marker in s
i = s.index(marker)
j = s.index("""                    }
                }
            }
        }
    }
}""", i)
add_gesture = """                    }
                }

                // 整条导航都能按住横滑：选中块跟着手指走，松手落到最近一页
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .pointerInput(PortalTab.entries.size, stepPx) {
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
                        }
                )
"""
s = s[:j] + add_gesture + s[j + len("""                    }
                }
"""):]

# 状态与依赖
s = s.replace("""    val spacing = 6.dp
    Box(""",
"""    val spacing = 6.dp
    val scope = rememberCoroutineScope()
    var dockDrag by remember { mutableFloatStateOf(-1f) }
    val iconRowHeight = 56.dp
    val iconRowShape = RoundedCornerShape(22.dp)
    Box(""")

adds = """import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
"""
anchor = "import androidx.compose.foundation.border\n"
s = s.replace(anchor, anchor + adds, 1)
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("dock drag ok")
