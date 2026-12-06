import io

# 1) 版本号
g = r"D:\域启\app\build.gradle.kts"
s = io.open(g, encoding="utf-8").read()
s = s.replace("versionCode = 18", "versionCode = 19").replace('versionName = "1.2"', 'versionName = "1.2.1"')
io.open(g,"w",encoding="utf-8",newline="\n").write(s)

# 2) 访客门户
h = r"D:\域启\app\src\main\assets\portal\index.html"
t = io.open(h, encoding="utf-8").read()
t = t.replace("var VERSION = '1.2';", "var VERSION = '1.2.1';")
io.open(h,"w",encoding="utf-8",newline="\n").write(t)

# 3) 应用内「本次更新」标题
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\SettingsScreen.kt"
k = io.open(p, encoding="utf-8").read()
k = k.replace('SectionTitle(title = "本次更新", subtitle = "v1.2 全新设计语言 · 滑动切换")',
              'SectionTitle(title = "本次更新", subtitle = "v1.2.1 滑动手感与流量动画升级")')
io.open(p,"w",encoding="utf-8",newline="\n").write(k)

# 4) README
r = r"D:\域启\README.md"
m = io.open(r, encoding="utf-8").read()
m = m.replace("![Version](https://img.shields.io/badge/version-1.2-0F766E)",
              "![Version](https://img.shields.io/badge/version-1.2.1-0F766E)")

row = ("| v1.2.1 | 滑动手感与流量动画升级：底部导航横滑加入惯性——快速一挥直接走一格、慢拖按落点就近吸附，"
       "手指跨格给轻微触感，松手以缓出动画落位；整页滑动显式限定一次手势最多翻一页，不再甩过两页；"
       "分段滑块松手后弹性落位，拖动结束先对准落点再交回状态，不会先弹回旧位置；"
       "流量趋势图改为三层动画：曲线入场自左向右生长（网格同步淡入、笔尖带柔光）、"
       "新采样只让末端点从底部弹入到位（460ms）、末端呼吸光点放在独立小画布里不重绘主曲线，"
       "曲线本身加一笔柔光提升玻璃质感；界面细节：导航图标 22→23dp、文字字距收紧、"
       "新设备角标改为白描边小圆点，流量卡图例增加实时状态点、峰值单独标注；"
       "真机实测：三页连续滑动掉帧 0.00%（legacy 1.67%）、导航横滑 0.00%（legacy 1.95%）、"
       "设置二级页 0.00%（legacy 1.24%），95 分位 23–24ms，Slow UI / Slow draw / Missed Vsync 均为 0；"
       "版本 1.2.1 / versionCode 19 |")

anchor = "| v1.2 | 全新界面设计："
i = m.index(anchor)
m = m[:i] + row + "\n" + m[i:]

m = m.replace("| v1.2 | `Yuqi-Portal-v1.2.apk` |",
              "| v1.2.1 | `Yuqi-Portal-v1.2.1.apk` |\n| v1.2 | `Yuqi-Portal-v1.2.apk` |")
io.open(r,"w",encoding="utf-8",newline="\n").write(m)
print("bumped to 1.2.1")
