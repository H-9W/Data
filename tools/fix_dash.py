import io, re
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\DashboardScreen.kt"
s = io.open(p, encoding="utf-8").read()

# 1) 换图表组件
s = s.replace("import com.yuqi.portal.ui.components.TrafficMpChart",
              "import com.yuqi.portal.ui.components.TrafficChart")
s = s.replace("""        TrafficMpChart(down = down, up = up, modifier = Modifier.fillMaxWidth())""",
"""        TrafficChart(down = down, up = up, modifier = Modifier.fillMaxWidth())""")

# 2) 去掉永远不消失的骨架条，改为一行状态说明
old_skeleton = """                if (state.lastSampleAt == 0L) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SkeletonBlock(
                            height = 14.dp,
                            modifier = Modifier
                                .weight(1f)
                                .background(onHero.copy(alpha = 0.18f), RoundedCornerShape(999.dp))
                        )
                        SkeletonBlock(
                            height = 14.dp,
                            modifier = Modifier
                                .weight(1f)
                                .background(onHero.copy(alpha = 0.18f), RoundedCornerShape(999.dp))
                        )
                    }
                }"""
new_skeleton = """                if (state.scanning && state.lastSampleAt == 0L) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "正在读取热点与设备状态…",
                        style = MaterialTheme.typography.labelSmall,
                        color = softOnHero
                    )
                }"""
assert old_skeleton in s
s = s.replace(old_skeleton, new_skeleton)

# 移除不再使用的 SkeletonBlock 导入
s = s.replace("import com.yuqi.portal.ui.components.SkeletonBlock\n", "")
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("dashboard ok")
