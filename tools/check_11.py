import zipfile, re
apk = r"C:\yq-build\app\outputs\apk\debug\app-debug.apk"
z = zipfile.ZipFile(apk)
names = z.namelist()
dex = b"".join(z.read(n) for n in names if n.endswith(".dex"))
def has(s):
    return s.encode("utf-8") in dex
checks = ["IslandOverlay","MiuiFocus","IslandStyle","灵动岛","超级岛","流体云","SYSTEM_ALERT_WINDOW","密码模式登录即放行","待登录","共享密码模式：访客密码登录成功即放行"]
for c in checks:
    print(c, has(c))
html = z.read("assets/portal/index.html").decode("utf-8")
print("html VERSION:", re.search(r"var VERSION = '([^']+)'", html).group(1))
print("size", len(open(apk,'rb').read()))
