import zipfile

z = zipfile.ZipFile(r'C:\yq-build\app\outputs\apk\debug\app-debug.apk')
d = z.read('classes.dex')
keys = [
    'moe/shizuku/server/IShizukuApplication$Stub',
    'moe/shizuku/server/IShizukuApplication',
    'rikka/shizuku/ShizukuProvider',
    'rikka/shizuku/ShizukuApiConstants',
    'com/yuqi/portal/core/MiuiFocus',
    'miui.focus.param',
    'com/github/mikephil/charting/charts/LineChart',
]
for k in keys:
    print(k, k.encode() in d)
