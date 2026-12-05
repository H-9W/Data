import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\SettingsScreen.kt"
s = io.open(p, encoding="utf-8").read()
old = '''                SectionTitle(title = "本次更新", subtitle = "v1.2 全新设计语言")'''
new = '''                SectionTitle(title = "本次更新", subtitle = "v1.2.1 全新设计语言 · 流畅度专项")'''
assert old in s
s = s.replace(old, new)

lines_old = '''                UpdateLine("全新界面设计：大圆角卡片、分层信息结构与悬浮式导航")
                UpdateLine("解决进入页面、切页与列表刷新时的掉帧：状态按页面切片，未变化的卡片不再重组")
                UpdateLine("实时页重做：环形在线占比、趋势图与自检合为一屏，数值改用等宽数字不再左右跳动")
                UpdateLine("权限页重做：待处理置顶、分段筛选、设备卡片信息分层与快捷操作")
                UpdateLine("设置页重做：入口页 + 五个二级页，日志独立成页并按需渲染")
                UpdateLine("访客门户页面同步采用新设计语言，弱机型上滚动与输入更跟手")
                UpdateLine("保留 1.1.3 的全部修复：登录即放行、读计数不占放行锁、并行会话自动降级")'''
lines_new = '''                UpdateLine("流量曲线改为自绘：去掉第三方图表库，进入实时页不再新建图表控件，也不再重复测量布局")
                UpdateLine("三个页面常驻内存：切页只切换显示对象，不再重建整页，消除进入页面时的首帧停顿")
                UpdateLine("底部导航重做为等宽胶囊：图标 + 文字、选中整块高亮，点击反馈干脆无拖影")
                UpdateLine("去掉整页淡入淡出：过渡期间不再同时保留两套页面，切页不再叠加双份开销")
                UpdateLine("首屏不再残留灰色占位条，改为真实状态提示，无数据时流量卡片不再留空白")
                UpdateLine("提供正式签名包：系统直接预编译，动画与滚动不再靠解释执行，长时间运行更稳")
                UpdateLine("保留 1.2 的全新界面设计与 1.1.3 的全部修复：登录即放行、读计数不占放行锁、并行会话自动降级")'''
assert lines_old in s
s = s.replace(lines_old, lines_new)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("settings about ok")
