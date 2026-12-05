import io
p = r"D:\域启\README.md"
s = io.open(p, encoding="utf-8").read()
s = s.replace("![Version](https://img.shields.io/badge/version-1.2.3-0F766E)",
              "![Version](https://img.shields.io/badge/version-1.2.4-0F766E)")
entry = """| v1.2.4 | 底部导航可直接横滑：整条胶囊支持按住拖动，选中块跟手移动，松手落到最近一页（此前只能靠滑动页面带动高亮，手指按在导航上没有反应）；玻璃质感加强：选中块改为青绿渐隐填充 + 白色高光内边，导航体改为三层渐变（白 → 主色 7% → 半透明白），上下半透度不同，透出下方内容；去掉导航投影——投影会让整块导航进入离屏图层、拖动时每帧重录，真机实测导航横滑掉帧从 17.07% 降到 1.71%、95 分位 24ms；版本 1.2.4 / versionCode 17 |
"""
marker = "| v1.2.3 | 底部导航与分段控件改为悬浮毛玻璃"
i = s.index(marker)
s = s[:i] + entry + s[i:]
s = s.replace("""| v1.2.3 | `Yuqi-Portal-v1.2.3.apk` |""",
"""| v1.2.4 | `Yuqi-Portal-v1.2.4.apk` |
| v1.2.3 | `Yuqi-Portal-v1.2.3.apk` |""")
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("readme 124 ok")
