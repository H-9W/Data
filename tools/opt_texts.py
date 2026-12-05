import io

# ---------- DashboardScreen：实时状态点 ----------
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\DashboardScreen.kt"
s = io.open(p, encoding="utf-8").read()
old = """            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (state.running) "实时" else "已暂停",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )"""
new = """            Spacer(modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 运行中给一个与曲线同色的小圆点，暂停时变灰，状态一眼可辨
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.running) downColor
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        )
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (state.running) "实时" else "已暂停",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }"""
assert old in s, "dashboard live text not found"
s = s.replace(old, new, 1)
io.open(p,"w",encoding="utf-8",newline="\n").write(s)

# ---------- 应用内更新说明：去掉“合并”那一行，换成新优化 ----------
p2 = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\SettingsScreen.kt"
k = io.open(p2, encoding="utf-8").read()
kl = k.split("\n")
kl = [l for l in kl if '本版把原来的 1.2.0 / 1.2.1 / 1.2.2 合并为一个 1.2' not in l]
k = "\n".join(kl)
anchor = '                UpdateLine("全新界面设计：实时 / 权限 / 设置三页与访客门户重做'
i = k.index(anchor)
new_lines = "\n".join([
'                UpdateLine("流量趋势动画升级：曲线入场自左向右生长，网格同步淡入；末端采样点带呼吸光点，每次新数据从底部弹入到位，不再硬切一格")',
'                UpdateLine("滑动模块优化：底部导航横滑加入惯性——快速一挥直接走一格、慢拖按落点就近吸附，跨页给轻微触感；整页滑动一次手势最多翻一页，不会甩过两页")',
'                UpdateLine("分段滑块松手后弹性落位，跨格同样有触感反馈，拖动时不在旧位置回跳")',
'                UpdateLine("部分界面细节：导航图标加大、文字字距收紧、角标改为白描边小圆点；流量卡图例增加实时状态点，峰值单独标注")',
])
k = k[:i] + new_lines + "\n" + k[i:]
io.open(p2,"w",encoding="utf-8",newline="\n").write(k)

# ---------- README：去掉合并措辞，补上新优化 ----------
r = r"D:\域启\README.md"
m = io.open(r, encoding="utf-8").read()
m = m.replace("| v1.2 | 全新界面设计（本版合并原来的 1.2.0 / 1.2.1 / 1.2.2 / 1.2.3 / 1.2.4）：",
              "| v1.2 | 全新界面设计：")
m = m.replace("真机实测：三页连续滑动掉帧 1.7%、设置二级页 1.6%、底部导航横滑 1.7%，95 分位 22–24ms，Missed Vsync 0；",
              "流量趋势动画：曲线入场自左向右生长、末端呼吸光点、新采样从底部弹入；底部导航横滑带惯性（快挥一格直达、慢拖就近吸附）与跨页触感，一次手势最多翻一页；分段滑块弹性落位；界面细节：导航图标与字距、角标描边、图例实时点与峰值标注；"
              "真机实测：三页连续滑动掉帧 1.7%、设置二级页 1.6%、底部导航横滑 1.7%，95 分位 22–24ms，Missed Vsync 0；")
io.open(r,"w",encoding="utf-8",newline="\n").write(m)
print("texts patched")
