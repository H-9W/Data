import io
p = r"D:\域启\README.md"
s = io.open(p, encoding="utf-8").read()
s = s.replace("![Version](https://img.shields.io/badge/version-1.2.2-0F766E)",
              "![Version](https://img.shields.io/badge/version-1.2.3-0F766E)")

entry = """| v1.2.3 | 底部导航与分段控件改为悬浮毛玻璃：导航抬升为悬浮玻璃胶囊，半透明材质 + 柔和高光描边 + 极淡环境投影，内容从下方经过时可见其透色，不出现粗黑投影与彩色描边；页面背景去掉顶部渐变压暗，整页改为纯净平底色（此前顶部那条渐变在屏幕上会被看成压在内容上的一层阴影）；设置二级页改为横向分页：入口页与二级页横向排列，可像主页一样左右滑动进出，返回手势/返回键同时生效，点入口与滑动共用同一套分页状态；分段选择器（激活方式 Root/Shizuku、并行会话、设备筛选）改为可拖动滑块——按住滑块横拖，选中块跟手指走，松手落位并生效，轻点即选中，滑动页面不会误触发（按下即独占手势）；修掉手势闭包读到旧选中值导致的「拖了不生效」，并对齐滑块中心与手指位置（此前偏半格）；真机实测：主页面连续滑动掉帧 1.66%、设置二级页滑动 1.64%（此前 11.38%，元凶是分段控件上的模糊投影每帧离屏绘制），95 分位 22ms，Missed Vsync 0 |
"""
marker = "| v1.2.2 | 支持左右滑动切换"
i = s.index(marker)
s = s[:i] + entry + s[i:]

s = s.replace("""| v1.2.2 | `Yuqi-Portal-v1.2.2.apk` |""",
"""| v1.2.3 | `Yuqi-Portal-v1.2.3.apk` |
| v1.2.2 | `Yuqi-Portal-v1.2.2.apk` |""")
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("readme ok")
