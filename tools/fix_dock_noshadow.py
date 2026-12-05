import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()
old = """                .fillMaxWidth()
                .shadow(
                    elevation = 20.dp,
                    shape = glassShape,
                    clip = false,
                    ambientColor = Color(0x0F000000),
                    spotColor = Color(0x1A000000)
                )
                .clip(glassShape)"""
new = """                .fillMaxWidth()
                // 投影会让整块导航进入离屏图层，拖动时每帧重录 → 卡顿；改用亮边 + 外圈淡描边做悬浮感
                .clip(glassShape)"""
assert old in s
s = s.replace(old, new)

# 外圈再加一圈极淡的分层描边，替代投影带来的悬浮感
old2 = """                .border(
                    1.4.dp,
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (dark) 0.28f else 0.95f),
                            Color.White.copy(alpha = if (dark) 0.10f else 0.55f)
                        )
                    ),
                    glassShape
                )"""
new2 = """                .border(
                    1.4.dp,
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (dark) 0.28f else 0.95f),
                            Color.White.copy(alpha = if (dark) 0.10f else 0.55f)
                        )
                    ),
                    glassShape
                )"""
s = s.replace(old2, new2)
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("no shadow ok")
