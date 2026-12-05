import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()
old = """                .background(
                    Brush.verticalGradient(
                        listOf(
                            glass.copy(alpha = if (dark) 0.74f else 0.86f),
                            glass.copy(alpha = if (dark) 0.44f else 0.52f)
                        )
                    )
                )"""
new = """                .background(
                    Brush.verticalGradient(
                        listOf(
                            glass.copy(alpha = if (dark) 0.70f else 0.90f),
                            MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.12f else 0.07f),
                            glass.copy(alpha = if (dark) 0.40f else 0.54f)
                        )
                    )
                )"""
assert old in s
s = s.replace(old, new)
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("tint ok")
