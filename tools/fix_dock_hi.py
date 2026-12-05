import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()
old = """                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
                                )
                            )
                        )"""
new = """                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkSurface()) 0.34f else 0.24f),
                                    MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkSurface()) 0.18f else 0.11f)
                                )
                            )
                        )
                        .border(
                            1.dp,
                            Color.White.copy(alpha = if (isDarkSurface()) 0.18f else 0.65f),
                            iconRowShape
                        )"""
assert old in s
s = s.replace(old, new)
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("hi ok")
