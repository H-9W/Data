import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()

old_row = """            Row(
                modifier = Modifier.padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {"""
new_row = """            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {"""
assert old_row in s
s = s.replace(old_row, new_row)

old_surface = """        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDarkSurface()) 0.94f else 0.97f),
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f))
        ) {"""
new_surface = """        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDarkSurface()) 0.94f else 0.98f),
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {"""
assert old_surface in s
s = s.replace(old_surface, new_surface)

old_item = """    Box(
        modifier = Modifier
            .width(88.dp)
            .height(52.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {"""
new_item = """    Box(
        modifier = Modifier
            .weight(1f)
            .height(56.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {"""
assert old_item in s
s = s.replace(old_item, new_item)

s = s.replace("modifier = Modifier.size(21.dp)", "modifier = Modifier.size(22.dp)")
s = s.replace("Spacer(modifier = Modifier.height(3.dp))", "Spacer(modifier = Modifier.height(4.dp))")

# weight 需要 RowScope：DockItem 变为 RowScope 扩展
s = s.replace("private fun DockItem(\n    tab: PortalTab,",
              "private fun RowScope.DockItem(\n    tab: PortalTab,")
s = s.replace("import androidx.compose.foundation.layout.Row\n",
              "import androidx.compose.foundation.layout.Row\nimport androidx.compose.foundation.layout.RowScope\n")

# 底部导航外框留白更贴近参考：左右 16dp
s = s.replace(".padding(horizontal = 20.dp, vertical = 10.dp),", ".padding(horizontal = 16.dp, vertical = 10.dp),")
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("dock ok")
