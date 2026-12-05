import io,re
g = r"D:\域启\app\build.gradle.kts"
s = io.open(g, encoding="utf-8").read()
s = s.replace('versionCode = 15', 'versionCode = 16').replace('versionName = "1.2.2"', 'versionName = "1.2.3"')
io.open(g,"w",encoding="utf-8",newline="\n").write(s)
h = r"D:\域启\app\src\main\assets\portal\index.html"
t = io.open(h, encoding="utf-8").read()
t = t.replace("var VERSION = '1.2.2';", "var VERSION = '1.2.3';")
io.open(h,"w",encoding="utf-8",newline="\n").write(t)
print("bump ok", '1.2.3' in s)
