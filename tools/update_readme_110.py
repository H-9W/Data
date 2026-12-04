import io

p = 'README.md'
s = io.open(p, encoding='utf-8').read()

s = s.replace('badge/version-1.0.4-0F766E', 'badge/version-1.1.0-0F766E')

# 功能表补充
anchor = '| 版本展示 | 设置页展示当前版本与本次更新内容 |'
addition = (
    '| 激活方式 | Root 与 Shizuku 两种方式一键切换：Root 完整可用，Shizuku 以 shell 身份读取设备、无需 root |\n'
    '| 新设备提醒 | 审批模式下有新设备接入时弹窗 + 高优先级通知，并可用灵动岛 / 流体云胶囊提示 |\n'
    '| 速率图表 | MPAndroidChart 的 Compose 封装，60 点双曲线上行 / 下行，含填充与坐标轴格式化 |\n'
    + anchor
)
s = s.replace(anchor, addition)

method_section = '''
## 激活方式（Root / Shizuku）

| 方式 | 具备能力 | 限制 |
| --- | --- | --- |
| Root | 改写 `iptables`：准入拦截、80 端口劫持、按设备流量统计，全部可用 | 需要 Magisk / KernelSU 授权一次 |
| Shizuku | 以 shell 身份执行 `ip neigh`、`dumpsys tethering`、`ip addr` 等读取命令；无需 root、无需每次授权 | `iptables` 写入需要 root 的 `CAP_NET_ADMIN`，因此该模式不做准入拦截，门户与设备列表照常 |

Shizuku 模式适合「只想看谁连着热点、把门户当登录页」的场景；需要真正拦住未认证设备时请切换到 Root。

'''

anchor2 = '## 工作原理'
s = s.replace(anchor2, method_section + anchor2, 1)

row = ('| v1.1.0 | 新增 Shizuku 激活方式（Root / Shizuku 一键切换，Shizuku 走 UserService 的 shell 身份）；'
       '新增小米灵动岛 / OPPO 流体云风格的新设备胶囊提示（自绘悬浮窗，按厂商自动配色）；'
       '审批模式下新设备接入弹窗 + 通知提醒；速率曲线改用 MPAndroidChart 的 Compose 封装；'
       'DNS 引导支持 EDNS0、AAAA/HTTPS 空应答强制 IPv4 并统计应答次数；'
       '代码瘦身：移除 material-icons-extended 与旧自绘图表、开启 R8 与资源压缩，APK 从 16.6MB 降到 4MB 以内 |\n')
s = s.replace('| v1.0.4 | 机型库扩到', row + '| v1.0.4 | 机型库扩到')

s = s.replace('| v1.0.4 | `Yuqi-Portal-v1.0.4.apk` |',
              '| v1.1.0 | `Yuqi-Portal-v1.1.0.apk` |\n| v1.0.4 | `Yuqi-Portal-v1.0.4.apk` |')

io.open(p, 'w', encoding='utf-8').write(s)
print('README 1.1.0 updated')
