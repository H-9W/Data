import io
p = r"D:\域启\app\src\main\java\com\yuqi\portal\MainActivity.kt"
s = io.open(p, encoding="utf-8").read()

idx1 = s.index("/** 悬浮式底部导航：胶囊容器 + 选中态填充，切页只做淡入淡出。 */")
idx2 = s.index("/** 新设备提示：大圆角弹层，设备名与 IP 分层展示。 */")
new = '''/**
 * 悬浮式底部导航。
 *
 * 选中块是一块独立的滑块，其横向位移直接由分页的滚动偏移算出（走 graphicsLayer 的绘制阶段，
 * 拖动过程中不做重组），因此手指滑动页面时，底部高亮会同步跟着走——这就是「滑动按键」的观感。
 */
@Composable
private fun PortalDock(
    pagerState: PagerState,
    pendingBadge: Int,
    onSelect: (Int) -> Unit
) {
    val spacing = 6.dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDarkSurface()) 0.94f else 0.98f),
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
            ) {
                val itemWidth = (maxWidth - spacing * (PortalTab.entries.size - 1)) / PortalTab.entries.size
                val stepPx = with(LocalDensity.current) { (itemWidth + spacing).toPx() }

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            val page = pagerState.currentPage + pagerState.currentPageOffsetFraction
                            translationX = page * stepPx
                        }
                        .width(itemWidth)
                        .height(56.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    PortalTab.entries.forEachIndexed { index, tab ->
                        DockItem(
                            tab = tab,
                            selected = index == pagerState.currentPage,
                            badge = if (tab == PortalTab.Access) pendingBadge else 0,
                            onClick = { onSelect(index) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.DockItem(
    tab: PortalTab,
    selected: Boolean,
    badge: Int,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "dockItemTint"
    )
    Box(
        modifier = Modifier
            .weight(1f)
            .height(56.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
                if (badge > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(start = 12.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = tab.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = tint
            )
        }
    }
}

'''
s = s[:idx1] + new + s[idx2:]

# 补导入
add = """import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
"""
anchor = "import androidx.compose.foundation.layout.Box\n"
s = s.replace(anchor, anchor + add, 1)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("dock rewritten")
