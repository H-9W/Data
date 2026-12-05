import io
p = r"D:\域启\README.md"
s = io.open(p, encoding="utf-8").read()
s = s.replace("badge/version-1.1-", "badge/version-1.1.1-")
row = "| v1.1.1 | 性能优化：常驻 shell 的结束标记改为增量扫描，不再每次等待都复制整段输出（dumpsys 这类大输出不再产生 O(n²) 拷贝与 GC 抖动）；设备发现按 4 秒复用一次网络状态，界面退到后台时轮询间隔自动拉长到 4–6 秒，后台不再把每条日志推给界面；常驻通知只在状态文字变化时刷新（最短 4 秒）；共享密码模式下访客密码登录成功即放行，设备页不再显示「待审批」与允许 / 拒绝按钮 |\n"
anchor = "| v1.1 |"
s = s.replace(anchor, row + anchor, 1)
s = s.replace("| v1.1.1 | `Yuqi-Portal-v1.1.apk` |", "| v1.1.1 | `Yuqi-Portal-v1.1.1.apk` |\n| v1.1 | `Yuqi-Portal-v1.1.apk` |")
s = s.replace("| v1.1 | `Yuqi-Portal-v1.1.apk` |", "| v1.1.1 | `Yuqi-Portal-v1.1.1.apk` |\n| v1.1 | `Yuqi-Portal-v1.1.apk` |", 1) if "| v1.1.1 | `Yuqi-Portal-v1.1.1.apk` |\n| v1.1 | `Yuqi-Portal-v1.1.apk` |" not in s else s
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("done")
