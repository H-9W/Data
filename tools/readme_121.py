import io
p = r"D:\域启\README.md"
s = io.open(p, encoding="utf-8").read()
s = s.replace("![Version](https://img.shields.io/badge/version-1.2.0-0F766E)",
              "![Version](https://img.shields.io/badge/version-1.2.1-0F766E)")

entry = ("| v1.2.1 | 流畅度专项：流量曲线由第三方图表库改为自绘，进入实时页不再新建图表控件、不再重复测量布局"
         "（APK 从 3.7MB 降到 1.3MB）；三个页面改为常驻，切页只换显示对象、不重建整页，消除进入页面时的首帧停顿；"
         "去掉整页淡入淡出过渡，切换时不再同时保留两套页面；底部导航重做为等宽胶囊（图标 + 文字、选中整块高亮），"
         "点击反馈干脆无拖影；首屏去掉永不消失的灰色占位条，改为真实状态提示，无数据时流量卡片不再留大片空白；"
         "新增正式签名包（debuggable=false），由系统预编译，动画与滚动不再解释执行；真机实测同页切页 UI 线程绘制 "
         "p50 4.3ms、整帧 p50 22.8ms（系统设置 App 同口径 19ms）；保留 1.2 的全新界面设计与 1.1.3 的全部修复 |\n"
         "| v1.2.0 |")
s = s.replace("| v1.2.0 |", entry, 1)
s = s.replace("| v1.2.0 | `Yuqi-Portal-v1.2.0.apk` |",
              "| v1.2.1 | `Yuqi-Portal-v1.2.1.apk` |\n| v1.2.0 | `Yuqi-Portal-v1.2.0.apk` |")
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("readme ok")
