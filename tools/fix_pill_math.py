import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\components\Common.kt"
s = io.open(p, encoding="utf-8").read()

s = s.replace("""        val stepPx = with(LocalDensity.current) { (itemWidth + spacing).toPx() }""",
"""        val stepPx = with(LocalDensity.current) { (itemWidth + spacing).toPx() }
        val itemWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
        // 手指位置换算成“第几个格”：算的是滑块中心跟手，所以要减掉半个格子
        fun positionOf(x: Float): Float =
            ((x - itemWidthPx / 2f) / stepPx).coerceIn(0f, (count - 1).toFloat())""")

s = s.replace("""                        val startX = down.position.x
                        var lastX = startX
                        dragPosition = (startX / stepPx).coerceIn(0f, (count - 1).toFloat())""",
"""                        val startX = down.position.x
                        var lastX = startX
                        dragPosition = positionOf(startX)""")
s = s.replace("""                            if (dragging) {
                                dragPosition = (lastX / stepPx).coerceIn(0f, (count - 1).toFloat())
                                change.consume()
                            }""",
"""                            if (dragging) {
                                dragPosition = positionOf(lastX)
                                change.consume()
                            }""")
s = s.replace("""                            val target = (startX / stepPx).roundToInt().coerceIn(0, count - 1)
                            onSelect(target)""",
"""                            val target = positionOf(startX).roundToInt().coerceIn(0, count - 1)
                            onSelect(target)""")
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("math ok")
