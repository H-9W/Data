import zipfile
apk = r"D:\域启\Yuqi-Portal-v1.1.2-debug.apk"
z = zipfile.ZipFile(apk)
names = z.namelist()
dex = b"".join(z.read(n) for n in names if n.endswith(".dex"))
print("entries", len(names), "dupes", len(names) - len(set(names)))
for s in ["多核运行","新增「多核运行」","多核加速的是本机的采集与放行链路","IslandOverlay","灵动岛","SYSTEM_ALERT_WINDOW","worker_count","不占用","yq-parallel"]:
    print(s, s.encode() in dex)
html = z.read("assets/portal/index.html").decode("utf-8")
import re
print("html", re.search(r"var VERSION = '([^']+)'", html).group(1))
