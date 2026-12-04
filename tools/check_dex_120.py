import zipfile

z = zipfile.ZipFile(r'C:\yq-build\app\outputs\apk\debug\app-debug.apk')
d = z.read('classes.dex')
checks = {
    'IslandOverlay 已删除': b'com/yuqi/portal/service/IslandOverlay' not in d,
    'MiuiFocus 已删除': b'com/yuqi/portal/core/MiuiFocus' not in d,
    'IslandStyle 已删除': b'com/yuqi/portal/core/IslandStyle' not in d,
    'miui.focus.param 已删除': b'miui.focus.param' not in d,
    'SYSTEM_ALERT_WINDOW 声明已删除': b'android.permission.SYSTEM_ALERT_WINDOW' not in z.read('AndroidManifest.xml'),
    'Shizuku AIDL Stub 存在': b'moe/shizuku/server/IShizukuApplication$Stub' in d,
    'ShizukuProvider 存在': b'rikka/shizuku/ShizukuProvider' in d,
    'MPAndroidChart 存在': b'com/github/mikephil/charting/charts/LineChart' in d,
    'DNS 源 IP 回调存在': b'PortalDnsServer' in d,
}
for k, v in checks.items():
    print(('OK  ' if v else 'FAIL'), k)
