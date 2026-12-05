import zipfile, re
apk = r"D:\域启\Yuqi-Portal-v1.1.3-debug.apk"
z = zipfile.ZipFile(apk)
names = z.namelist()
dex = b"".join(z.read(n) for n in names if n.endswith(".dex"))
print("entries", len(names), "dupes", len(names)-len(set(names)))
for s in ["修复访客登录要等一两秒才通","多核已自动调整","当前 ROM 只允许","IslandOverlay","灵动岛","SYSTEM_ALERT_WINDOW"]:
    print(s, s.encode() in dex)
print("html", re.search(r"var VERSION = '([^']+)'", z.read("assets/portal/index.html").decode()).group(1))
