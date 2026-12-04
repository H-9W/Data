import io
import re

BASE = 'app/src/main/java/com/yuqi/portal/'


def read(p):
    return io.open(p, encoding='utf-8').read()


def write(p, s):
    io.open(p, 'w', encoding='utf-8').write(s)


# ---------- UiState ----------
p = BASE + 'core/UiState.kt'
s = read(p)
s = s.replace(
    '    val islandEnabled: Boolean = true,\n'
    '    val islandStyle: IslandStyle = IslandStyle.AUTO,\n'
    '    val islandReady: Boolean = false,\n'
    '    val islandNative: Boolean = false,\n'
    '    val islandStatus: String = "",\n',
    ''
)
write(p, s)

# ---------- SettingsStore ----------
p = BASE + 'core/SettingsStore.kt'
s = read(p)
s = re.sub(r'\n    var islandEnabled: Boolean\n.*?putString\(KEY_ISLAND_STYLE, value\.name\)\n    \}\n', '\n', s, flags=re.S)
s = s.replace('    private const val KEY_ISLAND = "island_enabled"\n', '')
s = s.replace('    private const val KEY_ISLAND_STYLE = "island_style"\n', '')
write(p, s)

# ---------- AlertNotifier ----------
p = BASE + 'service/AlertNotifier.kt'
s = read(p)
s = s.replace('import com.yuqi.portal.core.MiuiFocus\n', '')
s = s.replace(
    '''/**
 * 新设备接入 / 申请上网时的提醒。
 *
 * 优先走系统原生通道：小米 HyperOS 的焦点通知 / 超级岛（把参数挂到通知上即可）。
 * 原生不可用时返回 false，由调用方补一条自绘胶囊。
 */''',
    '/** 新设备接入 / 申请上网时的高优先级通知。 */'
)
s = s.replace('    private const val TEST_ID = 2102\n', '')
s = s.replace(
    '    /** @return true 表示已用系统原生灵动岛 / 焦点通知展示，无需再自绘胶囊。 */\n    fun notify(context: Context, alert: NewDeviceAlert): Boolean {',
    '    fun notify(context: Context, alert: NewDeviceAlert) {'
)
s = s.replace(
    '''        val notification = builder.build()
        val native = MiuiFocus.attach(context, notification, alert.title, alert.summary, alert.ip)
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
        return native
    }''',
    '''        val notification = builder.build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }'''
)
# 删除 notifyTest 方法
s = re.sub(r'\n    /\*\* 测试原生通道.*?\n    \}\n', '\n', s, flags=re.S)
s = s.replace('        runCatching { NotificationManagerCompat.from(context).cancel(TEST_ID) }\n', '')
write(p, s)

# ---------- PortalController ----------
p = BASE + 'core/PortalController.kt'
s = read(p)
s = s.replace('import com.yuqi.portal.service.IslandOverlay\n', '')
s = s.replace('        runCatching { IslandOverlay.dismiss(appContext) }\n        runCatching { AlertNotifier.cancel(appContext) }',
              '        runCatching { AlertNotifier.cancel(appContext) }')
s = s.replace('            runCatching { IslandOverlay.dismiss(appContext) }\n            runCatching { AlertNotifier.cancel(appContext) }',
              '            runCatching { AlertNotifier.cancel(appContext) }')
# refreshShellState 里的 island 计算与写入
s = s.replace('        val islandReady = runCatching { IslandOverlay.canDraw(appContext) }.getOrDefault(false)\n', '')
s = s.replace('        val islandNative = runCatching { MiuiFocus.available(appContext) }.getOrDefault(false)\n', '')
s = s.replace('        val islandStatus = runCatching { MiuiFocus.statusText(appContext) }.getOrDefault("")\n', '')
s = s.replace(
    '                islandEnabled = settings.islandEnabled,\n'
    '                islandStyle = settings.islandStyle,\n'
    '                islandReady = islandReady,\n'
    '                islandNative = islandNative,\n'
    '                islandStatus = islandStatus\n',
    ''
)
# 删除整个「灵动岛 / 流体云」方法块（setIslandEnabled / setIslandStyle / testIsland）
s = re.sub(
    r'    // -+ 灵动岛 / 流体云 -+\n.*?\n    fun dismissNewDevice\(\)',
    '    fun dismissNewDevice()',
    s, flags=re.S
)
s = s.replace(
    '''            // 系统原生通道（小米焦点通知 / 超级岛）可用时，本身就是状态栏胶囊，不再重复弹自绘窗
            val native = runCatching { AlertNotifier.notify(appContext, alert) }.getOrDefault(false)
            if (!native && settings.islandEnabled) {
                runCatching {
                    IslandOverlay.show(
                        appContext,
                        alert.title,
                        "${alert.summary} · ${alert.ip}",
                        settings.islandStyle
                    )
                }
            }''',
    '            runCatching { AlertNotifier.notify(appContext, alert) }'
)
s = s.replace('        // 管理员审批模式：新设备接入时提醒（弹窗 + 通知 + 灵动岛）', '        // 管理员审批模式：新设备接入时提醒（应用内弹窗 + 通知）')
# tick 里 UiState 的 island 字段
s = s.replace(
    '                islandEnabled = settings.islandEnabled,\n'
    '                islandStyle = settings.islandStyle,\n'
    '                islandReady = runCatching { IslandOverlay.canDraw(appContext) }.getOrDefault(false),\n',
    ''
)
write(p, s)

print('patched core/service')
