import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()

old = """        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
            ) {"""

new = """        val glassShape = RoundedCornerShape(30.dp)
        val dark = isDarkSurface()
        val glass = MaterialTheme.colorScheme.surface
        // 悬浮玻璃：半透明材质 + 柔和高光边，没有粗黑投影
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 20.dp,
                    shape = glassShape,
                    clip = false,
                    ambientColor = Color(0x0F000000),
                    spotColor = Color(0x1A000000)
                )
                .clip(glassShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            glass.copy(alpha = if (dark) 0.78f else 0.96f),
                            glass.copy(alpha = if (dark) 0.56f else 0.74f)
                        )
                    )
                )
                .border(
                    1.dp,
                    Color.White.copy(alpha = if (dark) 0.16f else 0.72f),
                    glassShape
                )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
            ) {"""
assert old in s
s = s.replace(old, new)

add = """import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.yuqi.portal.ui.theme.isDarkSurface
"""
anchor = "import androidx.compose.foundation.BorderStroke\n"
s = s.replace(anchor, anchor + add, 1)
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("glass dock ok")
