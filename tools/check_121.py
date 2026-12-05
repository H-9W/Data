import zipfile, io
z = zipfile.ZipFile(r"C:\yq-build\app\outputs\apk\release\app-release.apk")
data = b"".join(z.read(n) for n in z.namelist() if n.endswith(".dex"))
for s in ["流畅度专项","等宽胶囊","常驻内存","TrafficChart","重新检测热点","并行会话"]:
    print(s, s.encode("utf-8") in data)
print("dex count", sum(1 for n in z.namelist() if n.endswith(".dex")))
print("has MPAndroidChart", any("mikephil" in n for n in z.namelist()))
