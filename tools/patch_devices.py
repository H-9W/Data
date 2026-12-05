import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\DevicesScreen.kt"
s = io.open(p, encoding="utf-8").read()
s = s.replace("""    val liveCount = 0""", """""")
s = s.replace("""    val now = System.currentTimeMillis()""",
"""    // 只按「分钟」变化：在线时长本来以分钟展示，这样卡片不会因为每 2 秒重新取时间而全部重组
    val nowMinute = System.currentTimeMillis() / 60_000L""")
s = s.replace("""            DeviceCard(
                device = device,
                now = now,""",
"""            DeviceCard(
                device = device,
                nowMinute = nowMinute,""")
s = s.replace("""private fun DeviceCard(
    device: DeviceSnapshot,
    now: Long,""",
"""private fun DeviceCard(
    device: DeviceSnapshot,
    nowMinute: Long,""")
s = s.replace("""    val accessTime = when {
        device.online && device.onlineSince > 0 ->
            "接入 ${Formatters.dateTime(device.onlineSince)} · 已在线 ${Formatters.duration(now - device.onlineSince)}\"""",
"""    val now = nowMinute * 60_000L
    val accessTime = when {
        device.online && device.onlineSince > 0 ->
            "接入 ${Formatters.dateTime(device.onlineSince)} · 已在线 ${Formatters.duration(now - device.onlineSince)}\"""")
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("patched")
