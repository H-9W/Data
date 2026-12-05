import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\components\TrafficChart.kt"
s = io.open(p, encoding="utf-8").read()
s = s.replace("""    return top + usable * (1f - norm[norm.size - 1])

private fun DrawScope.drawSeries(""",
"""    return top + usable * (1f - norm[norm.size - 1])
}

private fun DrawScope.drawSeries(""",1)
io.open(p,"w",encoding="utf-8",newline="\n").write(s)

# Common.kt：手势里不能直接 suspend，改用 scope.launch 完成“先对准再交回”
p2 = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\components\Common.kt"
k = io.open(p2, encoding="utf-8").read()
k = k.replace("""    val haptic = LocalHapticFeedback.current
    var dragPosition by remember { mutableFloatStateOf(-1f) }""",
"""    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var dragPosition by remember { mutableFloatStateOf(-1f) }""",1)
k = k.replace("""                            val target = dragPosition.roundToInt().coerceIn(0, count - 1)
                            // 先把滑块对准落点再交回状态，避免松手瞬间弹回旧位置
                            settledPos.snapTo(target.toFloat())
                            dragPosition = -1f""",
"""                            val target = dragPosition.roundToInt().coerceIn(0, count - 1)
                            // 先把滑块对准落点再交回状态，避免松手瞬间弹回旧位置
                            scope.launch {
                                settledPos.snapTo(target.toFloat())
                                dragPosition = -1f
                            }""",1)
if "import androidx.compose.runtime.rememberCoroutineScope" not in k:
    k = k.replace("import androidx.compose.runtime.remember\n","import androidx.compose.runtime.remember\nimport androidx.compose.runtime.rememberCoroutineScope\n",1)
io.open(p2,"w",encoding="utf-8",newline="\n").write(k)

# DashboardScreen：补 CircleShape 导入
p3 = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\DashboardScreen.kt"
d = io.open(p3, encoding="utf-8").read()
if "import androidx.compose.foundation.shape.CircleShape" not in d:
    d = d.replace("import androidx.compose.foundation.shape.RoundedCornerShape",
                  "import androidx.compose.foundation.shape.CircleShape\nimport androidx.compose.foundation.shape.RoundedCornerShape",1)
io.open(p3,"w",encoding="utf-8",newline="\n").write(d)
print("fixed")
