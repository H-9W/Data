import zipfile
apk = r"D:\域启\Yuqi-Portal-v1.1.1-debug.apk"
z = zipfile.ZipFile(apk)
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for s in ["常驻通知只在状态变化时刷新","界面退到后台时轮询自动降频","shell 读取改为增量扫描","v1.1.1","共享密码模式：访客密码登录成功即放行"]:
    print(s, s.encode() in dex)
print("entries", len(z.namelist()))
