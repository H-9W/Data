import io
p = r"D:\域启\README.md"
s = io.open(p, encoding="utf-8").read()
s = s.replace("badge/version-1.1.2-", "badge/version-1.1.3-")
row = ("| v1.1.3 | 修复「密码对了还要等一会儿才通」：设备采样原先在持锁状态下执行 `dumpsys tethering`，"
       "门户登录与 iptables 放行必须排队等它跑完，现已把 IO 移出临界区，只保护内存状态；"
       "iptables 读计数不再占用放行锁（xtables `-w` 自身保证原子性）；回到应用前台立即补一次采样，不再空等下一轮；"
       "部分 ROM 限制 su 并发时按实际可用会话数自动降级并提示，避免命令一直走一次性 su 兜底 |\n")
s = s.replace("| v1.1.2 |", row + "| v1.1.2 |", 1)
s = s.replace("| v1.1.2 | `Yuqi-Portal-v1.1.2.apk` |",
              "| v1.1.3 | `Yuqi-Portal-v1.1.3.apk` |\n| v1.1.2 | `Yuqi-Portal-v1.1.2.apk` |", 1)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("ok")
