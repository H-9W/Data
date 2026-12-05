import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\components\Common.kt"
s = io.open(p, encoding="utf-8").read()

# 用 rememberUpdatedState 读最新选中值，避免 pointerInput 闭包捕获旧值
s = s.replace("""    val glassShape = RoundedCornerShape(999.dp)""",
"""    val glassShape = RoundedCornerShape(999.dp)
    val latestSelected by rememberUpdatedState(selectedIndex)""")

s = s.replace("""                            if (target != selectedIndex) onSelect(target)""",
"""                            if (target != latestSelected) onSelect(target)""")

s = s.replace("""                            android.util.Log.d("YQP", "release drag target=$target sel=$selectedIndex pos=$dragPosition lastX=$lastX")
""", "")
s = s.replace("""                            android.util.Log.d("YQP", "tap target=$target startX=$startX")
""", "")

need = "import androidx.compose.runtime.rememberUpdatedState\n"
if need not in s:
    s = s.replace("import androidx.compose.runtime.remember\n", "import androidx.compose.runtime.remember\n" + need, 1)
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("fix ok")
