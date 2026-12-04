import io

p = 'README.md'
s = io.open(p, encoding='utf-8').read()

s = s.replace('badge/version-1.0.3-0F766E', 'badge/version-1.0.4-0F766E')

old_q = '1.0.2 起内置了 6000 多条机型对照表，Android 的型号代号会自动转换成市场名称（如 `2410DPN6CC` → 小米 15 Pro、`PKG110` → 一加 Ace 5）；1.0.3 补齐了 Android 10–17 的主流机型，并把英文品牌前缀（Xiaomi / Redmi / OnePlus 等）统一显示为中文。表里没有的新机型仍会原样显示代号。'
new_q = ('1.0.4 起内置约 9300 条机型对照表（覆盖 Android 10–17 及 2025–2026 新机），Android 的型号代号会自动转换成原厂中文名称'
         '（如 `2410DPN6CC` → 小米 15 Pro、`PLC110` → 一加 Ace 5 至尊版、`25060RK16C` → 红米 K80 至尊版）。'
         '同时会剥掉 UA 里的品牌前缀、修复被错误解码的乱码主机名，并把 `Xiaomi 15` 这类英文写法翻译成中文品牌；'
         '实在查不到时只显示昵称，不会再出现乱码或 `2410DPN6CC` 之类的代号。')
s = s.replace(old_q, new_q)
s = s.replace('内置的 6000+ 条代号对照', '内置的 9300+ 条代号对照')

row_104 = ('| v1.0.4 | 机型库扩到 9300+ 条，修复 2025–2026 新机显示英文代号或乱码，清洗「小米 REDMI」这类双品牌前缀，'
           '`Xiaomi 15` 等英文主机名也会翻成中文；root 授权改为常驻 su 会话，修复每 3–5 秒反复弹「已授予超级用户权限」；'
           '设置页开源地址新增 GitHub 图标，点图标直达仓库；维护操作升级为重建准入规则 / 重置流量统计 / 清空授权 / 停止门户；'
           '使用说明改为快速开始 + 故障排查；运行日志支持筛选、复制、清空并去重；门户页面新增连接须知、常见问题、断网提示与连接信息面板，小屏排版优化 |\n')

s = s.replace('| v1.0.3 | 在线设备为 0 时', row_104 + '| v1.0.3 | 在线设备为 0 时')
s = s.replace('| v1.0.3 | `Yuqi-Portal-v1.0.3.apk` |',
              '| v1.0.4 | `Yuqi-Portal-v1.0.4.apk` |\n| v1.0.3 | `Yuqi-Portal-v1.0.3.apk` |')

io.open(p, 'w', encoding='utf-8').write(s)
print('README updated')
