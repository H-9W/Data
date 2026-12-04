import io
import re

BASE = 'app/src/main/java/com/yuqi/portal/'


def read(p):
    return io.open(p, encoding='utf-8').read()


def write(p, s):
    io.open(p, 'w', encoding='utf-8').write(s)


# ---------- SettingsScreen ----------
p = BASE + 'ui/screens/SettingsScreen.kt'
s = read(p)
s = s.replace(
    '    onIslandEnabled: (Boolean) -> Unit,\n'
    '    onIslandStyle: (IslandStyle) -> Unit,\n'
    '    onTestIsland: () -> Unit,\n',
    ''
)
s = s.replace('import com.yuqi.portal.core.IslandStyle\n', '')
s = s.replace('import com.yuqi.portal.service.IslandOverlay\n', '')
s = s.replace('                UpdateLine("灵动岛优先走系统原生通道：小米焦点通知 / 超级岛；不支持时才用自绘胶囊")\n', '')

# 整块删除灵动岛卡片 item
start = s.find('        item {\n            val overlayGranted = IslandOverlay.canDraw(context)')
if start >= 0:
    # 找到该 item 块的结束：下一个 "\n        item {" 之前
    nxt = s.find('\n        item {', start + 10)
    s = s[:start] + s[nxt + 1:]
write(p, s)

# ---------- MainActivity ----------
p = BASE + 'MainActivity.kt'
s = read(p)
s = s.replace(
    '                onIslandEnabled = controller::setIslandEnabled,\n'
    '                onIslandStyle = controller::setIslandStyle,\n'
    '                onTestIsland = controller::testIsland,\n',
    ''
)
write(p, s)

# ---------- Manifest ----------
p = 'app/src/main/AndroidManifest.xml'
s = read(p)
s = s.replace('    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />\n', '')
write(p, s)

# ---------- build.gradle ----------
p = 'app/build.gradle.kts'
s = read(p)
s = s.replace('versionCode = 8', 'versionCode = 9').replace('versionName = "1.1.1"', 'versionName = "1.2.0"')
write(p, s)

# ---------- portal html ----------
p = 'app/src/main/assets/portal/index.html'
s = read(p)
s = s.replace("var VERSION = '1.1.1';", "var VERSION = '1.2.0';")
write(p, s)

print('ui/manifest/version patched')
