import io
import re

p = 'README.md'
s = io.open(p, encoding='utf-8').read()

s = s.replace('badge/version-1.1.1-0F766E', 'badge/version-1.2.0-0F766E')

s = s.replace(
    '| 新设备提醒 | 审批模式下有新设备接入时弹窗 + 高优先级通知；小米走原生「焦点通知 / 超级岛」，其他机型回退自绘胶囊 |',
    '| 新设备提醒 | 审批模式下有新设备接入时应用内弹窗 + 高优先级通知，设备页同时高亮待审批项 |'
)

# 删除整节原生通道说明
s = re.sub(r'\n## 灵动岛：优先用系统原生通道\n.*?\n(?=## 工作原理)', '\n', s, flags=re.S)

row = ('| v1.2.0 | 移除灵动岛 / 超级岛 / 流体云相关的全部代码与设置项（含悬浮窗权限申请），只保留通知与设备页弹窗提醒；'
       '修复 Shizuku 在 Shizuku 应用里已点允许、管理页仍显示未授权：补上 binder 到达 / 断开监听与授权结果监听，'
       '申请授权固定投到主线程，并在授权后主动轮询刷新；修复从 Shizuku 切回 Root 一直显示未授权：切换时清掉 root 的授权与交互会话缓存、'
       '「重新检测」同时重置两种后端；修复已连接设备在设备页不显示：DNS 查询的来源 IP 也纳入设备发现，'
       'shell 未就绪时不再阻塞采样；审批模式下 80 端口劫持不可用时不再按名单拦截，避免「连上热点却既打不开门户也上不了网」 |\n')
s = s.replace('| v1.1.1 | 修复 Shizuku 初始化崩溃', row + '| v1.1.1 | 修复 Shizuku 初始化崩溃')

s = s.replace('| v1.1.1 | `Yuqi-Portal-v1.1.1.apk` |',
              '| v1.2.0 | `Yuqi-Portal-v1.2.0.apk` |\n| v1.1.1 | `Yuqi-Portal-v1.1.1.apk` |')

io.open(p, 'w', encoding='utf-8').write(s)
print('README 1.2.0 updated')
