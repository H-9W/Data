import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\screens\SettingsScreen.kt"
s = io.open(p, encoding="utf-8").read()

start = s.index("    var route by rememberSaveable { mutableStateOf(SettingsRoute.HOME) }")
end_marker = "            SettingsRoute.ABOUT -> AboutPage(onBack = { route = SettingsRoute.HOME })\n        }\n    }\n}"
end = s.index(end_marker) + len(end_marker)

new = '''    var route by rememberSaveable { mutableStateOf(SettingsRoute.HOME) }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()

    // 入口页是第 0 页，二级页是第 1 页：打开就向左滑进去，返回就向右滑回来，
    // 和底部导航用的是同一套分页动作，手指滑到哪一页就落在哪一页。
    fun go(target: SettingsRoute) {
        route = target
        scope.launch {
            pagerState.animateScrollToPage(
                if (target == SettingsRoute.HOME) 0 else 1,
                animationSpec = tween(260)
            )
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        when (pagerState.settledPage) {
            0 -> if (route != SettingsRoute.HOME) route = SettingsRoute.HOME
            1 -> if (route == SettingsRoute.HOME) route = SettingsRoute.ACTIVATION
        }
    }

    BackHandler(enabled = pagerState.currentPage > 0) { go(SettingsRoute.HOME) }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        pageSpacing = 0.dp
    ) { page ->
        Box(modifier = Modifier.fillMaxSize().graphicsLayer()) {
            if (page == 0) {
                SettingsHome(view = view, onOpen = { go(it) })
            } else {
                when (route) {
                    SettingsRoute.HOME, SettingsRoute.ACTIVATION -> ActivationPage(
                        view = view,
                        onActivationMode = controller::setActivationMode,
                        onShizukuPermission = controller::requestShizukuPermission,
                        onRefreshShell = controller::refreshShellStatus,
                        onMultiCore = controller::setMultiCore,
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.AUTH -> AuthPage(
                        view = view,
                        onAuthMode = controller::setAuthMode,
                        onSetPassword = controller::setPassword,
                        onDnsHijack = controller::setDnsHijack,
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.NETWORK -> NetworkPage(
                        view = view,
                        onSaveOverrides = { iface, gateway -> controller.updateOverrides(iface, gateway) },
                        onAutoDetect = {
                            controller.updateOverrides(null, null)
                            controller.refreshEnvironment()
                        },
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.MAINTENANCE -> MaintenancePage(
                        view = view,
                        onRebuildRules = controller::rebuildFirewall,
                        onResetTraffic = controller::resetTrafficStats,
                        onClearApprovals = controller::clearApprovals,
                        onStopPortal = controller::stopPortal,
                        onBack = { go(SettingsRoute.HOME) }
                    )

                    SettingsRoute.LOGS -> LogsPage(controller = controller, onBack = { go(SettingsRoute.HOME) })

                    SettingsRoute.ABOUT -> AboutPage(onBack = { go(SettingsRoute.HOME) })
                }
            }
        }
    }
}'''
s = s[:start] + new + s[end:]

add = """import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
"""
anchor = "import androidx.compose.foundation.lazy.LazyColumn\n"
s = s.replace(anchor, anchor + add, 1)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("settings pager ok")
