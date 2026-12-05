import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()

old = """            AnimatedContent(
                targetState = tabIndex,
                transitionSpec = {
                    fadeIn(tween(190)) togetherWith fadeOut(tween(120))
                },
                label = "tab",
                modifier = contentModifier
            ) { index ->
                when (tabs[index]) {
                    PortalTab.Live -> DashboardScreen(
                        controller = controller,
                        onStart = { PortalService.start(context) },
                        onStop = { PortalService.stop(context) }
                    )

                    PortalTab.Access -> DevicesScreen(
                        controller = controller,
                        onClearOffline = controller::clearOfflineDevices
                    )

                    PortalTab.Settings -> SettingsScreen(controller = controller)
                }
            }"""
new = """            // 直接切换而不是整页 AnimatedContent：过渡期会同时保留两棵页面树，
            // 对「实时」这种重页面来说是双份布局成本，实测正是切页掉帧的一部分。
            Box(modifier = contentModifier) {
                when (tabs[tabIndex]) {
                    PortalTab.Live -> DashboardScreen(
                        controller = controller,
                        onStart = { PortalService.start(context) },
                        onStop = { PortalService.stop(context) }
                    )

                    PortalTab.Access -> DevicesScreen(
                        controller = controller,
                        onClearOffline = controller::clearOfflineDevices
                    )

                    PortalTab.Settings -> SettingsScreen(controller = controller)
                }
            }"""
assert old in s
s = s.replace(old, new)
for imp in ["import androidx.compose.animation.AnimatedContent\n",
            "import androidx.compose.animation.fadeIn\n",
            "import androidx.compose.animation.fadeOut\n",
            "import androidx.compose.animation.togetherWith\n",
            "import androidx.compose.animation.core.tween\n"]:
    s = s.replace(imp, "")
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("main ok")
