import zipfile, re
p = r"C:\yq-build\app\outputs\apk\debug\app-debug.apk"
z = zipfile.ZipFile(p)
names = z.namelist()
dex = b"".join(z.read(n) for n in names if n.endswith(".dex"))
checks = ["重新检测热点","一键诊断","并行会话","全新界面设计","待处理","IslandOverlay","灵动岛","SYSTEM_ALERT_WINDOW","版本升级","多核已自动调整"]
for c in checks:
    print(c, c.encode() in dex)
print("html version", re.search(r"var VERSION = '([^']+)'", z.read("assets/portal/index.html").decode()).group(1))
print("entries", len(names))
