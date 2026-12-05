import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\components\Common.kt"
s = io.open(p, encoding="utf-8").read()

# 去掉分段控件上的两处投影：模糊圆角投影每帧都要额外离屏绘制，滑动时会掉帧
s = s.replace("""            .height(42.dp)
            .shadow(
                elevation = 8.dp,
                shape = glassShape,
                clip = false,
                ambientColor = Color(0x0A000000),
                spotColor = Color(0x14000000)
            )
            .clip(glassShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))""",
"""            .height(42.dp)
            .clip(glassShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)""")

s = s.replace("""                .fillMaxHeight()
                .shadow(
                    elevation = 5.dp,
                    shape = RoundedCornerShape(999.dp),
                    clip = false,
                    ambientColor = Color(0x0A000000),
                    spotColor = Color(0x16000000)
                )
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(999.dp))""",
"""                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(999.dp))""")
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("light pill ok")
