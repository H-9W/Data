import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()
old = """                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            val page = pagerState.currentPage + pagerState.currentPageOffsetFraction
                            translationX = page * stepPx
                        }
                        .width(itemWidth)"""
new = """                Box(
                    modifier = Modifier
                        .offset {
                            // 位置在摆放阶段算，不参与重组：拖动时每帧只挪这一小块
                            val page = pagerState.currentPage + pagerState.currentPageOffsetFraction
                            IntOffset((page * stepPx).roundToInt(), 0)
                        }
                        .width(itemWidth)"""
assert old in s
s = s.replace(old, new)
s = s.replace("import androidx.compose.ui.graphics.graphicsLayer\n",
              "import androidx.compose.ui.graphics.graphicsLayer\nimport androidx.compose.ui.unit.IntOffset\nimport kotlin.math.roundToInt\n")
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("offset ok")
