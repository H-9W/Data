import io

r = r"D:\域启\README.md"
m = io.open(r, encoding="utf-8").read()

start = m.index("| v1.2.1 | 滑动手感与流量动画升级")
end = m.index("\n", m.index("| v1.2 | 全新界面设计"))
merged = ("| v1.2.1 | 全新界面设计：重做实时 / 权限 / 设置三页与访客门户——大圆角卡片、发丝描边分层、等宽数字、悬浮式底部导航，"
          "设置拆为入口页 + 六个二级页；三页横向分页切换（每页单独成层，滑动只平移已渲染的图层），底部导航为悬浮玻璃胶囊，"
          "选中块跟手滑动，按住导航本身也能横滑换页——横滑带惯性，快速一挥直接走一格、慢拖按落点就近吸附，跨格有轻微触感，松手缓出落位；"
          "整页滑动一次手势最多翻一页，不会甩过两页；设置二级页同样左右滑动进出，返回手势与返回键一致；"
          "分段选择器（激活方式 Root/Shizuku、并行会话、设备筛选）改为可拖动滑块，拖动跟手、松手弹性落位并生效，轻点即选中，"
          "滑动页面不会误触发；流量趋势图自绘（去掉第三方图表库，包体 3.7MB → 1.3MB）并加三层动画："
          "曲线入场自左向右生长、网格同步淡入、笔尖带柔光，新采样只让末端点从底部弹入到位，末端呼吸光点放在独立小画布里不重绘主曲线；"
          "界面细节：导航图标加大、文字字距收紧、角标改为白描边小圆点，流量卡图例增加实时状态点、峰值单独标注；"
          "流畅度：三页常驻、状态按页切片、去掉顶部渐变压暗与分段/导航上的投影离屏图层；"
          "真机实测：三页连续滑动掉帧 0.00%（legacy 1.67%）、导航横滑 0.00%（legacy 1.95%）、设置二级页 0.00%（legacy 1.24%），"
          "95 分位 23–24ms，Slow UI / Slow draw / Missed Vsync 均为 0；版本 1.2.1 / versionCode 19 |")
m = m[:start] + merged + m[end:]

m = m.replace("| v1.2.1 | `Yuqi-Portal-v1.2.1.apk` |\n| v1.2 | `Yuqi-Portal-v1.2.apk` |",
              "| v1.2.1 | `Yuqi-Portal-v1.2.1.apk` |")
io.open(r,"w",encoding="utf-8",newline="\n").write(m)

p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\SettingsScreen.kt"
k = io.open(p, encoding="utf-8").read()
k = k.replace('SectionTitle(title = "本次更新", subtitle = "v1.2.1 滑动手感与流量动画升级")',
              'SectionTitle(title = "本次更新", subtitle = "v1.2.1 全新设计语言 · 滑动与动画升级")')
io.open(p,"w",encoding="utf-8",newline="\n").write(k)
print("merged to single 1.2.1")
