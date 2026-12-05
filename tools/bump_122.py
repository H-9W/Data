import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\SettingsScreen.kt"
s = io.open(p, encoding="utf-8").read()
s = s.replace('SectionTitle(title = "本次更新", subtitle = "v1.2.1 全新设计语言 · 流畅度专项")',
              'SectionTitle(title = "本次更新", subtitle = "v1.2.2 全新设计语言 · 滑动切换")')
old = '                UpdateLine("流量曲线改为自绘：'
new = ('                UpdateLine("支持左右滑动切换页面：手指滑到哪一页，底部导航的高亮块就跟到哪，'
       '滑动与点击两种操作完全同步")\n'
       '                UpdateLine("每页单独成层：滑动时只平移已渲染好的画面，不再逐帧重画整页，实测滑动掉帧 1.1%")\n'
       '                UpdateLine("流量曲线改为自绘：')
assert old in s
s = s.replace(old, new, 1)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)

p2 = r"D:\域启\README.md"
r = io.open(p2, encoding="utf-8").read()
r = r.replace("![Version](https://img.shields.io/badge/version-1.2.1-0F766E)",
              "![Version](https://img.shields.io/badge/version-1.2.2-0F766E)")
entry = ("| v1.2.2 | 支持左右滑动切换：实时 / 权限 / 设置三页横向排列，手指滑动即可切换，"
         "底部导航的高亮块实时跟手移动，滑动与点击底部导航共用同一套状态、互相同步；"
         "每页单独成层（graphicsLayer），滑动时只平移已渲染好的图层、不再逐帧重新记录整页绘制指令，"
         "真机实测连续滑动掉帧 1.11%、95 分位 23ms（此前 11.03% / 34ms）；"
         "底部导航改为等宽胶囊 + 独立滑动块，拖动过程中只在摆放阶段挪动这一小块，不触发重组 |\n"
         "| v1.2.1 |")
r = r.replace("| v1.2.1 |", entry, 1)
r = r.replace("| v1.2.1 | `Yuqi-Portal-v1.2.1.apk` |",
              "| v1.2.2 | `Yuqi-Portal-v1.2.2.apk` |\n| v1.2.1 | `Yuqi-Portal-v1.2.1.apk` |")
io.open(p2, "w", encoding="utf-8", newline="\n").write(r)
print("docs ok")
