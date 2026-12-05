import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()
old = """            ) { index ->
                when (tabs[index]) {
                    PortalTab.Live -> DashboardScreen("""
new = """            ) { index ->
                // 每页单独成层：滑动时只是平移已渲染好的图层，不必每帧重新记录整页绘制指令
                Box(modifier = Modifier.fillMaxSize().graphicsLayer()) {
                    when (tabs[index]) {
                        PortalTab.Live -> DashboardScreen("""
assert old in s
s = s.replace(old, new)

old_tail = """                    PortalTab.Settings -> SettingsScreen(controller = controller)
                }
            }
"""
new_tail = """                        PortalTab.Settings -> SettingsScreen(controller = controller)
                    }
                }
            }
"""
assert old_tail in s
s = s.replace(old_tail, new_tail, 1)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("layer ok")
