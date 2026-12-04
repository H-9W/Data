import io
p = r"D:\域启\README.md"
s = io.open(p, encoding="utf-8").read()
old_start = s.index("| v1.2.0 | 移除灵动岛")
old_end = s.index("| v1.0.4 | 机型库")
new = "| v1.1 | 新增 Root / Shizuku 两种激活方式，设置页一键切换；共享密码模式下访客密码登录成功即放行，管理端无需二次确认；修复 Shizuku 里已点「允许」但管理页显示未授权（补 binder 到达 / 断开与授权结果监听，申请投主线程，授权后主动刷新）；修复从 Shizuku 切回 Root 一直未授权（切换时重置 root 授权缓存）；修复 Shizuku 初始化 NoClassDefFoundError（补入 aidl 与 shared 依赖）；修复已连接设备在设备页不显示（DNS 查询来源 IP 也纳入设备发现）；审批模式下 80 端口劫持不可用时不按名单拦截，避免连上热点却无法上网；速率曲线改用 MPAndroidChart 的 Compose 封装；DNS 引导支持 EDNS0、AAAA/HTTPS 空应答强制 IPv4；代码瘦身：R8 + 资源压缩，APK 从 16.6MB 降到 4MB 以内 |\n"
s = s[:old_start] + new + s[old_end:]
s = s.replace("badge/version-1.2.0-", "badge/version-1.1-")
s = s.replace("| v1.2.0 | `Yuqi-Portal-v1.2.0.apk` |\n| v1.1.1 | `Yuqi-Portal-v1.1.1.apk` |\n| v1.1.0 | `Yuqi-Portal-v1.1.0.apk` |\n",
              "| v1.1 | `Yuqi-Portal-v1.1.apk` |\n")
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("ok")
