import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\SettingsScreen.kt"
s = io.open(p, encoding="utf-8").read()
old_start = '                UpdateLine("支持左右滑动切换页面'
old_end = '                UpdateLine("保留 1.2 的全新界面设计与 1.1.3 的全部修复'
i = s.index(old_start)
j = s.index("\n", s.index(old_end))
new = "\n".join([
'                UpdateLine("本版把原来的 1.2.0 / 1.2.1 / 1.2.2 合并为一个 1.2，界面与代码版本号统一为 1.2")',
'                UpdateLine("全新界面设计：实时 / 权限 / 设置三页与访客门户重做，大圆角卡片、发丝描边分层、等宽数字，设置拆为入口页 + 六个二级页")',
'                UpdateLine("三页横向滑动切换：手指滑到哪一页，底部导航高亮块就跟到哪，滑动与点击共用同一套状态")',
'                UpdateLine("悬浮玻璃导航：半透明胶囊 + 柔和高亮描边，内容从下方经过时可见透色；整条导航支持按住横滑换页，松手落到最近一页")',
'                UpdateLine("设置二级页同样左右滑动进出，返回手势与返回键一致；分段选择器（激活方式 / 并行会话 / 设备筛选）改为可拖动滑块，松手即生效")',
'                UpdateLine("流畅度专项：流量曲线自绘替代第三方图表库（包体 3.7MB → 1.3MB）、三页常驻、状态按页切片、去掉顶部渐变压暗与投影离屏层")',
'                UpdateLine("真机实测：三页连续滑动掉帧 1.7%、设置二级页 1.6%、导航横滑 1.7%，95 分位 22–24ms")',
'                UpdateLine("保留 1.1.3 的全部修复：密码登录即放行、读计数不占放行锁、并行会话自动降级")',
])
s = s[:i] + new + s[j:]
io.open(p,"w",encoding="utf-8",newline="\n").write(s)
print("about bullets updated")
