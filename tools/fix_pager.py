import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()

# ---- 1. 顶部状态：用 PagerState 取代 tabIndex ----
old = """    val snackbarHostState = remember { SnackbarHostState() }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = PortalTab.entries
"""
new = """    val snackbarHostState = remember { SnackbarHostState() }
    val tabs = PortalTab.entries
    // 分页容器：三页横向排列，左右滑动即可切换，底部导航的选中块跟随手指移动
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
"""
assert old in s
s = s.replace(old, new)

# ---- 2. Scaffold：bottomBar 接到 pager ----
old = """            bottomBar = {
                PortalDock(
                    selected = tabIndex,
                    pendingBadge = badge,
                    onSelect = { index -> if (index != tabIndex) tabIndex = index }
                )
            }"""
new = """            bottomBar = {
                PortalDock(
                    pagerState = pagerState,
                    pendingBadge = badge,
                    onSelect = { index ->
                        scope.launch { pagerState.animateScrollToPage(index) }
                    }
                )
            }"""
assert old in s
s = s.replace(old, new)

# ---- 3. 内容区：换成 HorizontalPager，三页常驻 ----
old_start = """            val contentModifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)"""
idx1 = s.index(old_start)
old_end_marker = """        events.newDevice?.let { alert ->"""
idx2 = s.index(old_end_marker)
old_block = s[idx1:idx2]
new_block = """            // 分页常驻：三页都保持组合状态，滑动时直接就是画好的页面，不需要现场构建。
            // 左右滑动与点击底部导航是同一套状态，所以两种操作都能用、且互相同步。
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                beyondViewportPageCount = tabs.size - 1,
                pageSpacing = 0.dp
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
            }
        }

"""
s = s[:idx1] + new_block + s[idx2:]

io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("pager ok")
