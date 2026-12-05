import io, re
# ---- build.gradle.kts ----
g = r"D:\域启\app\build.gradle.kts"
s = io.open(g, encoding="utf-8").read()
s = s.replace('versionCode = 17', 'versionCode = 18').replace('versionName = "1.2.4"', 'versionName = "1.2"')
io.open(g,"w",encoding="utf-8",newline="\n").write(s)

# ---- 访客门户 ----
h = r"D:\域启\app\src\main\assets\portal\index.html"
t = io.open(h, encoding="utf-8").read()
t = t.replace("var VERSION = '1.2.4';", "var VERSION = '1.2';")
io.open(h,"w",encoding="utf-8",newline="\n").write(t)

# ---- 应用内「本次更新」文案 ----
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\SettingsScreen.kt"
k = io.open(p, encoding="utf-8").read()
k = k.replace('SectionTitle(title = "本次更新", subtitle = "v1.2.2 全新设计语言 · 滑动切换")',
              'SectionTitle(title = "本次更新", subtitle = "v1.2 全新设计语言 · 滑动切换")')
io.open(p,"w",encoding="utf-8",newline="\n").write(k)

# ---- README ----
r = r"D:\域启\README.md"
m = io.open(r, encoding="utf-8").read()
m = m.replace("![Version](https://img.shields.io/badge/version-1.2.4-0F766E)",
              "![Version](https://img.shields.io/badge/version-1.2-0F766E)")

start = m.index("| v1.2.4 | 底部导航可直接横滑")
end = m.index("\n", m.index("| v1.2.0 | 全新界面设计"))
merged = ("| v1.2 | 全新界面设计（本版合并原来的 1.2.0 / 1.2.1 / 1.2.2 / 1.2.3 / 1.2.4）："
           "重做实时 / 权限 / 设置三页与访客门户——大圆角卡片、发丝描边分层、等宽数字、悬浮式底部导航，"
           "设置拆为入口页 + 六个二级页；页面横向分页切换，指南针式拖动手感，底部导航为悬浮玻璃胶囊，"
           "选中块跟手滑动，按住导航本身也能横滑换页；设置二级页同样左右滑动进出，返回手势与返回键一致；"
           "分段选择器（激活方式 Root/Shizuku、并行会话、设备筛选）改为可拖动滑块，松手即生效、轻点即选中，"
           "滑动页面不会误触发；流畅度专项：流量曲线自绘替代第三方图表库（APK 3.7MB→1.3MB）、三页常驻、"
           "状态按页切片、去掉顶部渐变压暗与分段/导航上的投影离屏图层；"
           "真机实测：三页连续滑动掉帧 1.7%、设置二级页 1.6%、底部导航横滑 1.7%，95 分位 22–24ms，Missed Vsync 0；"
           "版本 1.2 / versionCode 18 |")
m = m[:start] + merged + m[end:]

m = m.replace("""| v1.2.4 | `Yuqi-Portal-v1.2.4.apk` |
| v1.2.3 | `Yuqi-Portal-v1.2.3.apk` |
| v1.2.2 | `Yuqi-Portal-v1.2.2.apk` |
| v1.2.1 | `Yuqi-Portal-v1.2.1.apk` |
| v1.2.0 | `Yuqi-Portal-v1.2.0.apk` |""",
"""| v1.2 | `Yuqi-Portal-v1.2.apk` |""")
io.open(r,"w",encoding="utf-8",newline="\n").write(m)
print("1.2 ok")
print([l for l in m.split("\n") if l.startswith("| v1.2")][:3])
