import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\SettingsScreen.kt"
s = io.open(p, encoding="utf-8").read()
lines = s.split("\n")
start = next(i for i,l in enumerate(lines) if 'UpdateLine("流量趋势动画升级' in l)
end = next(i for i,l in enumerate(lines) if 'UpdateLine("保留 1.1.3 的全部修复' in l)
new = [
'                UpdateLine("全新界面设计：实时 / 权限 / 设置三页与访客门户重做，大圆角卡片、发丝描边分层、等宽数字，设置拆为入口页 + 六个二级页")',
'                UpdateLine("三页横向滑动切换：手指滑到哪一页，底部导航高亮块就跟到哪，滑动与点击共用同一套状态；一次手势最多翻一页，不会甩过两页")',
'                UpdateLine("悬浮玻璃导航：半透明胶囊 + 柔和高亮描边，内容从下方经过时可见透色；整条导航可按住横滑换页，带惯性——快挥走一格、慢拖就近吸附，跨格有触感")',
'                UpdateLine("设置二级页同样左右滑动进出，返回手势与返回键一致；分段选择器（激活方式 / 并行会话 / 设备筛选）改为可拖动滑块，拖动跟手、松手弹性落位并立即生效")',
'                UpdateLine("流量趋势动画：曲线入场自左向右生长、网格同步淡入、笔尖带柔光；新采样只让末端点从底部弹入到位，末端呼吸光点独立绘制，不拖累滑动")',
'                UpdateLine("界面细节：导航图标加大、文字字距收紧、角标改为白描边小圆点；流量卡图例增加实时状态点，峰值单独标注")',
'                UpdateLine("流畅度专项：流量曲线自绘替代第三方图表库（包体 3.7MB → 1.3MB）、三页常驻、状态按页切片、去掉顶部渐变压暗与投影离屏层")',
'                UpdateLine("真机实测：三页连续滑动掉帧 0%（旧口径 1.67%）、设置二级页 0%（1.24%）、导航横滑 0%（1.95%），95 分位 23–24ms")',
'                UpdateLine("保留 1.1.3 的全部修复：密码登录即放行、读计数不占放行锁、并行会话自动降级")',
]
lines[start:end+1] = new
io.open(p,"w",encoding="utf-8",newline="\n").write("\n".join(lines))
print("changelog rewritten")
