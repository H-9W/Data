import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\DevicesScreen.kt"
s = io.open(p, encoding="utf-8").read()
s = s.replace("""                StatBlock(
                    label = "累计 ↓ / ↑",
                    value = "${Formatters.bytes(device.totalDown)} / ${Formatters.bytes(device.totalUp)}",
                    modifier = Modifier.weight(1.4f),
                    valueStyle = MaterialTheme.typography.titleSmall
                )""",
"""                StatBlock(
                    label = "累计流量",
                    value = Formatters.bytes(device.totalDown + device.totalUp),
                    modifier = Modifier.weight(1.2f),
                    valueStyle = MaterialTheme.typography.titleMedium
                )""")
io.open(p, "w", encoding="utf-8", newline="\n").write(s)

p2 = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\DashboardScreen.kt"
s2 = io.open(p2, encoding="utf-8").read()
s2 = s2.replace("""        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = tabNum),
            fontWeight = FontWeight.SemiBold,
            color = onHero,
            maxLines = 1
        )""",
"""        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = tabNum),
            fontWeight = FontWeight.SemiBold,
            color = onHero,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )""")
s2 = s2.replace("import androidx.compose.ui.text.font.FontWeight",
                "import androidx.compose.ui.text.font.FontWeight\nimport androidx.compose.ui.text.style.TextOverflow")
io.open(p2, "w", encoding="utf-8", newline="\n").write(s2)
print("ok")
