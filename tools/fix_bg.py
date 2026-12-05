import io
# ---------- 1. 背景改为纯色，去掉顶部那道渐变压暗 ----------
p = r"D:\域启\app\src\main\java\com\yuqi\portal\ui\theme\Theme.kt"
s = io.open(p, encoding="utf-8").read()
old = '''/**
 * 页面背景：顶部一层极淡的主色晕染，其余为纯表面色。
 * 只做一次绘制（Brush 随组合缓存），滚动时没有额外的合成开销。
 */
@Composable
fun yuqiBackgroundBrush(): Brush = if (isDarkSurface()) {
    Brush.verticalGradient(
        0f to Color(0xFF0E1A18),
        0.35f to DarkBackground,
        1f to DarkBackground
    )
} else {
    Brush.verticalGradient(
        0f to Color(0xFFEDF6F3),
        0.30f to LightBackground,
        1f to LightBackground
    )
}'''
new = '''/**
 * 页面背景：整车只有一种底色，顶部不再做渐变压暗。
 * 之前顶部那层渐变在实际屏幕上会被看成一条“压在内容上的阴影”，去掉后整页是干净的平底色，
 * 同时也省掉一次全屏渐变绘制。
 */
@Composable
fun yuqiBackgroundBrush(): Brush =
    Brush.verticalGradient(listOf(if (isDarkSurface()) DarkBackground else LightBackground,
        if (isDarkSurface()) DarkBackground else LightBackground))'''
assert old in s
s = s.replace(old, new)
io.open(p, "w", encoding="utf-8", newline="\n").write(s)
print("theme ok")
