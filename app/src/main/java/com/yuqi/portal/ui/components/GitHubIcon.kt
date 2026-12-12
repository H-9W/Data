package com.yuqi.portal.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * GitHub 官方标记（Octocat）。
 * material-icons-extended 已经移除了品牌图标，这里用官方矢量路径自绘，
 * 避免用「外链」图标冒充 GitHub 图标。
 */
val GitHubMark: ImageVector by lazy {
    ImageVector.Builder(
        name = "GitHubMark",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(GITHUB_PATH).toNodes(),
            fill = SolidColor(Color.Black)
        )
    }.build()
}

private const val GITHUB_PATH =    "M12 .297c-6.63 0-12 5.373-12 12 0 5.303 3.438 9.8 8.205 11.385.6.113.82-.258.82-.577 " +
        "0-.285-.01-1.04-.015-2.04-3.338.724-4.042-1.61-4.042-1.61C4.422 18.07 3.633 17.7 " +
        "3.633 17.7c-1.087-.744.084-.729.084-.729 1.205.084 1.838 1.236 1.838 1.236 1.07 1.835 " +
        "2.809 1.305 3.495.998.108-.776.417-1.305.76-1.605-2.665-.3-5.466-1.332-5.466-5.93 " +
        "0-1.31.465-2.38 1.235-3.22-.135-.303-.54-1.523.105-3.176 0 0 1.005-.322 3.3 1.23 " +
        ".96-.267 1.98-.399 3-.405 1.02.006 2.04.138 3 .405 2.28-1.552 3.285-1.23 3.285-1.23 " +
        ".645 1.653.24 2.873.12 3.176.765.84 1.23 1.91 1.23 3.22 0 4.61-2.805 5.625-5.475 5.92 " +
        ".42.36.81 1.096.81 2.22 0 1.606-.015 2.896-.015 3.286 0 .315.21.69.825.57C20.565 22.092 " +
        "24 17.592 24 12.297c0-6.627-5.373-12-12-12"

/** 「在新窗口打开」图标：material-icons-core 没有这个图标，自绘避免引入 extended。 */
val ExternalLinkMark: ImageVector by lazy {
    ImageVector.Builder(
        name = "ExternalLinkMark",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(EXTERNAL_PATH).toNodes(),
            fill = SolidColor(Color.Black)
        )
    }.build()
}

private const val EXTERNAL_PATH =
    "M19 19H5V5h7V3H5c-1.11 0-2 .9-2 2v14c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2v-7h-2v7z" +
        "M14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z"

/** 「明暗对比」标记（1.6 外观入口）：左半空、右半实，一眼看出是主题设置。 */
val ThemeMark: ImageVector by lazy {
    ImageVector.Builder(
        name = "ThemeMark",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        addPath(
            pathData = PathParser().parsePathString(THEME_PATH).toNodes(),
            fill = SolidColor(Color.Black)
        )
    }.build()
}

private const val THEME_PATH =
    "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18V4c4.41 0 8 3.59 8 8s-3.59 8-8 8z"
