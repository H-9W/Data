package com.yuqi.portal.update

import com.yuqi.portal.util.Json
import java.util.Locale

/** GitHub 上的一条 Release（只保留自更新用得到的字段）。 */
data class UpdateRelease(
    val version: String,
    val tag: String,
    val apkUrl: String,
    val apkSize: Long,
    val notes: String,
    val pageUrl: String,
    /** 资源摘要，形如 `sha256:xxxx`；老版本接口可能没有，为空表示不校验。 */
    val digest: String = ""
)

/**
 * 1.5.1：检查 GitHub Releases 并与本机版本比较。
 *
 * 这里全部是纯函数（不碰 Android API），所以可以在 JVM 单测里直接跑：
 * 版本号怎么归一化、怎么比较、怎么从一堆 release 里挑出「比当前新的最大版本」。
 * 网络与下载交给 [UpdateManager]。
 */
object UpdateChecker {

    const val REPO = "H-9W/Data"
    const val RELEASES_API = "https://api.github.com/repos/H-9W/Data/releases?per_page=10"

    private val VERSION_PATTERN = Regex("""(\d+(?:\.\d+){0,3})""")

    /** 解析 Releases 接口返回的数组。字段缺失或格式不对的条目直接跳过，不让一条脏数据毁了整次检查。 */
    fun parse(json: String): List<UpdateRelease> {
        val root = runCatching { Json.parse(json) }.getOrNull() as? List<*> ?: return emptyList()
        return root.mapNotNull { item -> entry(item as? Map<*, *> ?: return@mapNotNull null) }
    }

    /** 在 [releases] 里挑出比 [current] 新的最大版本；没有则返回 null。 */
    fun latest(releases: List<UpdateRelease>, current: String): UpdateRelease? =
        releases
            .filter { compare(it.version, current) > 0 }
            .maxWithOrNull { a, b -> compare(a.version, b.version) }

    fun latestFromJson(json: String, current: String): UpdateRelease? =
        latest(parse(json), current)

    /** `v1.5.1`、`Yuqi-Portal-v1.5.1.apk`、`1.5.1-beta` 都归一化成 `1.5.1`。 */
    fun normalizeVersion(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val match = VERSION_PATTERN.find(raw) ?: return null
        return match.value.trimEnd('.')
    }

    /** 逐段按数字比较，缺的段按 0 补齐：1.5 < 1.5.1，1.6 < 1.10。 */
    fun compare(a: String, b: String): Int {
        val left = parts(a)
        val right = parts(b)
        val size = maxOf(left.size, right.size)
        for (i in 0 until size) {
            val l = left.getOrElse(i) { 0 }
            val r = right.getOrElse(i) { 0 }
            if (l != r) return if (l > r) 1 else -1
        }
        return 0
    }

    fun isNewer(candidate: String, current: String): Boolean = compare(candidate, current) > 0

    /**
     * 1.5.2：校验 GitHub 给出的资源摘要（形如 `sha256:xxxx`）。
     * 接口没给摘要（老版本字段为空）时返回 true —— 这类情况由系统安装器做签名比对兜底。
     */
    fun matchesDigest(digest: String, actualHex: String): Boolean {
        if (digest.isBlank()) return true
        val expected = digest.substringAfter(':', digest).trim().lowercase(Locale.US)
        if (expected.isEmpty()) return true
        return expected == actualHex.trim().lowercase(Locale.US)
    }

    private fun parts(version: String): List<Int> =
        normalizeVersion(version)
            ?.split('.')
            ?.mapNotNull { it.toIntOrNull() }
            ?: emptyList()

    private fun entry(item: Map<*, *>): UpdateRelease? {
        if (item["draft"] == true || item["prerelease"] == true) return null
        val tag = item["tag_name"] as? String ?: ""
        val name = item["name"] as? String ?: ""
        val assets = item["assets"] as? List<*> ?: emptyList<Any?>()
        val apk = assets
            .mapNotNull { it as? Map<*, *> }
            .firstOrNull { asset ->
                val assetName = (asset["name"] as? String)?.lowercase() ?: return@firstOrNull false
                assetName.endsWith(".apk")
            } ?: return null

        val version = normalizeVersion(tag)
            ?: normalizeVersion(name)
            ?: normalizeVersion(apk["name"] as? String)
            ?: return null
        val url = (apk["browser_download_url"] as? String)?.takeIf { it.startsWith("http") } ?: return null

        return UpdateRelease(
            version = version,
            tag = tag.ifBlank { "v$version" },
            apkUrl = url,
            apkSize = (apk["size"] as? Number)?.toLong() ?: 0L,
            notes = (item["body"] as? String)?.trim().orEmpty(),
            pageUrl = (item["html_url"] as? String).orEmpty(),
            digest = (apk["digest"] as? String)?.trim().orEmpty()
        )
    }
}
