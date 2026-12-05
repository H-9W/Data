import zipfile
z = zipfile.ZipFile(r"D:\域启\Yuqi-Portal-v1.2.0-debug.apk")
dex = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for s in ["累计流量","累计 ↓ / ↑","重新检测热点","全新界面设计"]:
    print(s, s.encode() in dex)
