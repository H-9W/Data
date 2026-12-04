import io

p = 'README.md'
s = io.open(p, encoding='utf-8').read()

s = s.replace('badge/version-1.1.0-0F766E', 'badge/version-1.1.1-0F766E')

s = s.replace(
    '| 新设备提醒 | 审批模式下有新设备接入时弹窗 + 高优先级通知，并可用灵动岛 / 流体云胶囊提示 |',
    '| 新设备提醒 | 审批模式下有新设备接入时弹窗 + 高优先级通知；小米走原生「焦点通知 / 超级岛」，其他机型回退自绘胶囊 |'
)

section = '''
## 灵动岛：优先用系统原生通道

状态栏顶部那种胶囊，是系统自己的能力，不是应用自己画一块悬浮窗就能变成「原生」的：

| 平台 | 接入方式 | 本项目实现 |
| --- | --- | --- |
| 小米 / 红米 / POCO（HyperOS） | 官方「焦点通知 / 超级岛」客户端接入：在普通通知的 extras 里带 `miui.focus.param` JSON，系统自己渲染胶囊 | 已接入。按 `notification_focus_protocol` 自动选 OS2 焦点通知或 OS3 超级岛模板，并附带 `miui.focus.pics` 图标 |
| OPPO / 一加 / 真我（ColorOS 流体云） | 未开放第三方接口，需与 OPPO 合作并签名/白名单，第三方应用调不到 | 无原生通道，回退为自绘胶囊 + 高优先级通知 |
| 其他机型 | 无 | 自绘胶囊 |

小米侧还需向小米申请焦点通知权限（邮件 `mipush-permission@xiaomi.com`，附包名、channel、场景说明）；未开通时会自动退回自绘胶囊，设置页「原生通道」一行会直接写明原因。超级岛模板字段随 OS 版本变化，若系统判定参数不合法会按普通通知展示，不会丢通知。

'''

s = s.replace('## 工作原理', section + '## 工作原理', 1)

row = ('| v1.1.1 | 修复 Shizuku 初始化崩溃：本地 AAR 只引入了 `api` 与 `provider`，缺了 Maven 传递依赖 `aidl`（`moe.shizuku.server.IShizukuApplication`），'
       '补入 `aidl` 与 `shared` 后不再报 `NoClassDefFoundError`；灵动岛改为「原生优先」——小米 HyperOS 走官方焦点通知 / 超级岛通道，'
       '不再无条件自绘胶囊，原生不可用才回退；设置页新增原生通道状态显示 |\n')
s = s.replace('| v1.1.0 | 新增 Shizuku 激活方式', row + '| v1.1.0 | 新增 Shizuku 激活方式')

s = s.replace('| v1.1.0 | `Yuqi-Portal-v1.1.0.apk` |',
              '| v1.1.1 | `Yuqi-Portal-v1.1.1.apk` |\n| v1.1.0 | `Yuqi-Portal-v1.1.0.apk` |')

io.open(p, 'w', encoding='utf-8').write(s)
print('README 1.1.1 updated')
