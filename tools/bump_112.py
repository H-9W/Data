import io
p = r"D:\域启\README.md"
s = io.open(p, encoding="utf-8").read()

s = s.replace("badge/version-1.1.1-", "badge/version-1.1.2-")

# 功能表新增「多核运行」行，放在「激活方式」之后
feature_row = "| 多核运行 | Root 方式可选 2–4 核：多个常驻 root 会话并行执行设备发现、流量计数与放行，采集互不排队 |\n"
anchor = "| 新设备提醒 |"
s = s.replace(anchor, feature_row + anchor, 1)

row = ("| v1.1.2 | 新增「多核运行」：Root 方式可选 2–4 核，维护多个常驻 root 会话，命令按空闲会话分发，"
       "设备发现、流量计数与放行不再串行排队；多核下 `ip neigh` / `dumpsys tethering` / DHCP 租约拆成三条命令并行读取，"
       "iptables 计数与热点状态也并行取回，单轮采样耗时接近最慢的一条；会话数量变化时只增删差额，避免反复触发授权提示；"
       "界面在后台继续降频、日志不逐条推送界面、常驻通知按文字变化刷新 |\n")
anchor2 = "| v1.1.1 |"
s = s.replace(anchor2, row + anchor2, 1)

dl_old = "| v1.1.1 | `Yuqi-Portal-v1.1.1.apk` |"
dl_new = "| v1.1.2 | `Yuqi-Portal-v1.1.2.apk` |\n| v1.1.1 | `Yuqi-Portal-v1.1.1.apk` |"
s = s.replace(dl_old, dl_new, 1)

io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("ok")
