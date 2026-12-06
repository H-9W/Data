import io
r = r"D:\域启\README.md"
m = io.open(r, encoding="utf-8").read()

start = m.index("| v1.2.1 | 全新界面设计：")
end = m.index("\n", m.index("| v1.2.1 | 全新界面设计："))

row121 = ("| v1.2.1 | 在 1.2 基础上继续更新（界面与滑动框架保持不变，只做增量优化）："
          "底部导航横滑加入惯性——快速一挥直接走一格、慢拖按落点就近吸附，手指跨格给轻微触感，松手以缓出动画落位；"
          "整页滑动显式限定一次手势最多翻一页，不再甩过两页；"
          "分段滑块松手后弹性落位，拖动结束先对准落点再交回状态，不会先弹回旧位置；"
          "流量趋势图加三层动画：曲线入场自左向右生长（网格同步淡入、笔尖带柔光）、"
          "新采样只让末端点从底部弹入到位（460ms）、末端呼吸光点放在独立小画布里不重绘主曲线，曲线本身加一笔柔光；"
          "界面细节：导航图标 22→23dp、文字字距收紧、新设备角标改为白描边小圆点，流量卡图例增加实时状态点、峰值单独标注；"
          "真机实测：三页连续滑动掉帧 0.00%（旧口径 1.67%）、导航横滑 0.00%（旧口径 1.95%）、"
          "设置二级页 0.00%（旧口径 1.24%），95 分位 23–24ms，Slow UI / Slow draw / Missed Vsync 均为 0；"
          "版本 1.2.1 / versionCode 19 |")

row12 = ("| v1.2 | 全新界面设计：重做实时 / 权限 / 设置三页与访客门户——大圆角卡片、发丝描边分层、等宽数字、悬浮式底部导航，"
         "设置拆为入口页 + 六个二级页；页面横向分页切换（每页单独成层，滑动只平移已渲染的图层），底部导航为悬浮玻璃胶囊，"
         "选中块跟手滑动，按住导航本身也能横滑换页；设置二级页同样左右滑动进出，返回手势与返回键一致；"
         "分段选择器（激活方式 Root/Shizuku、并行会话、设备筛选）改为可拖动滑块，松手即生效、轻点即选中，滑动页面不会误触发；"
         "流畅度专项：流量曲线自绘替代第三方图表库（APK 3.7MB→1.3MB）、三页常驻、状态按页切片、"
         "去掉顶部渐变压暗与分段/导航上的投影离屏图层；真机实测：三页连续滑动掉帧 1.66%、设置二级页 1.64%、"
         "导航横滑 1.71%，95 分位 22–24ms；版本 1.2 / versionCode 18 |")

m = m[:start] + row121 + "\n" + row12 + m[end:]
m = m.replace("| v1.2.1 | `Yuqi-Portal-v1.2.1.apk` |",
              "| v1.2.1 | `Yuqi-Portal-v1.2.1.apk` |\n| v1.2 | `Yuqi-Portal-v1.2.apk` |")
io.open(r,"w",encoding="utf-8",newline="\n").write(m)

p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\SettingsScreen.kt"
s = io.open(p, encoding="utf-8").read()
lines = s.split("\n")
start = next(i for i,l in enumerate(lines) if 'UpdateLine("全新界面设计：实时 / 权限 / 设置三页与访客门户重做' in l)
end = next(i for i,l in enumerate(lines) if 'UpdateLine("保留 1.1.3 的全部修复' in l)
new = [
'                UpdateLine("在 1.2 基础上继续更新：界面设计与滑动框架保持不变，本次只做增量优化")',
'                UpdateLine("底部导航横滑加惯性：快速一挥直接走一格、慢拖按落点就近吸附，手指跨格给轻微触感，松手缓出落位；整页滑动一次手势最多翻一页")',
'                UpdateLine("分段滑块松手后弹性落位：拖到哪就落在哪，不再先弹回旧位置，跨格同样有触感反馈")',
'                UpdateLine("流量趋势动画：曲线入场自左向右生长、网格同步淡入、笔尖带柔光；新采样只让末端点从底部弹入到位，末端呼吸光点独立绘制，不拖累滑动")',
'                UpdateLine("界面细节：导航图标加大、文字字距收紧、角标改为白描边小圆点；流量卡图例增加实时状态点，峰值单独标注")',
'                UpdateLine("真机实测：三页连续滑动掉帧 0%（旧口径 1.67%）、设置二级页 0%（1.24%）、导航横滑 0%（1.95%），95 分位 23–24ms")',
]
lines[start:end+1] = new
s = "\n".join(lines)
s = s.replace('SectionTitle(title = "本次更新", subtitle = "v1.2.1 全新设计语言 · 滑动与动画升级")',
              'SectionTitle(title = "本次更新", subtitle = "v1.2.1 在 1.2 基础上继续更新")')
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("ok incremental over 1.2")
