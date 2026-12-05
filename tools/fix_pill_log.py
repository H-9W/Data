import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\components\Common.kt"
s = io.open(p, encoding="utf-8").read()
s = s.replace("""                        if (dragging) {
                            val target = dragPosition.roundToInt().coerceIn(0, count - 1)
                            dragPosition = -1f
                            if (target != selectedIndex) onSelect(target)""",
"""                        if (dragging) {
                            val target = dragPosition.roundToInt().coerceIn(0, count - 1)
                            android.util.Log.d("YQP", "release drag target=$target sel=$selectedIndex pos=$dragPosition lastX=$lastX")
                            dragPosition = -1f
                            if (target != selectedIndex) onSelect(target)""")
s = s.replace("""                        } else {
                            dragPosition = -1f
                            val target = positionOf(startX).roundToInt().coerceIn(0, count - 1)
                            onSelect(target)""",
"""                        } else {
                            dragPosition = -1f
                            val target = positionOf(startX).roundToInt().coerceIn(0, count - 1)
                            android.util.Log.d("YQP", "tap target=$target startX=$startX")
                            onSelect(target)""")
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("log ok")
