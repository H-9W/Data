import io

p = 'app/build.gradle.kts'
s = io.open(p, encoding='utf-8').read()
s = s.replace('versionCode = 7', 'versionCode = 8').replace('versionName = "1.1.0"', 'versionName = "1.1.1"')
s = s.replace(
    '    implementation(files("libs/shizuku-api-13.1.5.aar"))\n    implementation(files("libs/shizuku-provider-13.1.5.aar"))',
    '    implementation(files("libs/shizuku-aidl-13.1.5.aar"))\n'
    '    implementation(files("libs/shizuku-shared-13.1.5.aar"))\n'
    '    implementation(files("libs/shizuku-api-13.1.5.aar"))\n'
    '    implementation(files("libs/shizuku-provider-13.1.5.aar"))'
)
io.open(p, 'w', encoding='utf-8').write(s)

q = 'app/src/main/java/com/yuqi/portal/ui/screens/SettingsScreen.kt'
t = io.open(q, encoding='utf-8').read()
t = t.replace(
    'UpdateLine("新增小米灵动岛 / OPPO 流体云胶囊提示，新设备接入时显示")',
    'UpdateLine("灵动岛优先走系统原生通道：小米焦点通知 / 超级岛；不支持时才用自绘胶囊")'
)
t = t.replace(
    'UpdateLine("激活方式可选 Root 或 Shizuku，设置页一键切换")',
    'UpdateLine("激活方式可选 Root 或 Shizuku，设置页一键切换")\n'
    '                UpdateLine("修复 Shizuku 初始化 NoClassDefFoundError（补齐 Shizuku AIDL 依赖）")'
)
io.open(q, 'w', encoding='utf-8').write(t)

r = 'app/src/main/assets/portal/index.html'
h = io.open(r, encoding='utf-8').read().replace("var VERSION = '1.1.0';", "var VERSION = '1.1.1';")
io.open(r, 'w', encoding='utf-8').write(h)
print('patched')
