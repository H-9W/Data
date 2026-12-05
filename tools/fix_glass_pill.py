import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\components\Common.kt"
s = io.open(p, encoding="utf-8").read()

old_outer = """    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(pad)
    ) {"""
new_outer = """    val glassShape = RoundedCornerShape(999.dp)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .shadow(
                elevation = 8.dp,
                shape = glassShape,
                clip = false,
                ambientColor = Color(0x0A000000),
                spotColor = Color(0x14000000)
            )
            .clip(glassShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.55f), glassShape)
            .padding(pad)
    ) {"""
assert old_outer in s
s = s.replace(old_outer, new_outer)

old_thumb = """                .width(itemWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surface)
        )"""
new_thumb = """                .width(itemWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = 5.dp,
                    shape = RoundedCornerShape(999.dp),
                    clip = false,
                    ambientColor = Color(0x0A000000),
                    spotColor = Color(0x16000000)
                )
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
        )"""
assert old_thumb in s
s = s.replace(old_thumb, new_thumb)

need = ["import androidx.compose.foundation.border\n", "import androidx.compose.ui.draw.shadow\n", "import androidx.compose.ui.graphics.Color\n"]
for n in need:
    if n not in s:
        s = s.replace("import androidx.compose.foundation.background\n", "import androidx.compose.foundation.background\n" + n, 1)
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("glass pill ok")
