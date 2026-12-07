package com.yuqi.portal.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.5.1：在线更新的纯逻辑测试。
 *
 * 覆盖三件真机上不好复现的事：GitHub 返回一堆 release 时怎么挑、
 * 版本号各种写法怎么比、脏数据会不会把整次检查弄崩。
 */
class UpdateCheckerTest {

    private val releasesJson = """
        [
          {
            "tag_name": "v1.2",
            "name": "域启热点门户 v1.2",
            "draft": false,
            "prerelease": false,
            "html_url": "https://github.com/H-9W/Data/releases/tag/v1.2",
            "body": "旧版本说明",
            "assets": [
              {"name": "Yuqi-Portal-v1.2.apk", "size": 1300000, "browser_download_url": "https://example.com/v1.2.apk"}
            ]
          },
          {
            "tag_name": "1.5.1",
            "name": "1.5.1",
            "draft": false,
            "prerelease": false,
            "html_url": "https://github.com/H-9W/Data/releases/tag/1.5.1",
            "body": "在线更新\n---\n- 应用内检查并安装",
            "assets": [
              {"name": "checksums.txt", "size": 120, "browser_download_url": "https://example.com/checksums.txt"},
              {"name": "Yuqi-Portal-v1.5.1.apk", "size": 1500000, "digest": "sha256:ABC123", "browser_download_url": "https://example.com/v1.5.1.apk"}
            ]
          },
          {
            "tag_name": "v9.9.9-draft",
            "draft": true,
            "prerelease": false,
            "assets": [
              {"name": "Yuqi-Portal-v9.9.9.apk", "size": 1, "browser_download_url": "https://example.com/v9.apk"}
            ]
          },
          {
            "tag_name": "v2.0-beta",
            "draft": false,
            "prerelease": true,
            "assets": [
              {"name": "Yuqi-Portal-v2.0.apk", "size": 1, "browser_download_url": "https://example.com/v2.apk"}
            ]
          }
        ]
    """.trimIndent()

    @Test
    fun picksNewestNewerReleaseAndSkipsDraftAndPrerelease() {
        val releases = UpdateChecker.parse(releasesJson)
        assertEquals(2, releases.size)
        val latest = UpdateChecker.latest(releases, "1.5")
        assertEquals("1.5.1", latest?.version)
        assertEquals("https://example.com/v1.5.1.apk", latest?.apkUrl)
        assertEquals(1_500_000L, latest?.apkSize)
    }

    @Test
    fun returnsNullWhenAlreadyUpToDate() {
        val releases = UpdateChecker.parse(releasesJson)
        assertNull(UpdateChecker.latest(releases, "1.5.1"))
        assertNull(UpdateChecker.latest(releases, "1.6"))
    }

    @Test
    fun versionSegmentsCompareNumerically() {
        assertTrue(UpdateChecker.compare("1.5.1", "1.5") > 0)
        assertTrue(UpdateChecker.compare("1.10", "1.9") > 0)
        assertTrue(UpdateChecker.compare("1.5", "1.5.0") == 0)
        assertTrue(UpdateChecker.compare("1.5", "1.5.1") < 0)
        assertTrue(UpdateChecker.isNewer("v1.5.1", "1.5"))
    }

    @Test
    fun normalizesCommonTagShapes() {
        assertEquals("1.5.1", UpdateChecker.normalizeVersion("v1.5.1"))
        assertEquals("1.5.1", UpdateChecker.normalizeVersion("Yuqi-Portal-v1.5.1.apk"))
        assertEquals("1.5.1", UpdateChecker.normalizeVersion("1.5.1-beta"))
        assertNull(UpdateChecker.normalizeVersion("latest"))
        assertNull(UpdateChecker.normalizeVersion(null))
    }

    @Test
    fun brokenJsonNeverThrows() {
        assertTrue(UpdateChecker.parse("").isEmpty())
        assertTrue(UpdateChecker.parse("not json").isEmpty())
        assertTrue(UpdateChecker.parse("{}\n}").isEmpty())
        assertTrue(UpdateChecker.parse("""[{"tag_name":"v1.0"}]""").isEmpty())
    }

    @Test
    fun digestIsParsedAndCheckedCaseInsensitively() {
        val latest = UpdateChecker.latest(UpdateChecker.parse(releasesJson), "1.5")
        assertTrue(latest?.digest == "sha256:ABC123")
        assertTrue(UpdateChecker.matchesDigest("sha256:abc123", "ABC123"))
        assertTrue(UpdateChecker.matchesDigest("sha256:abc123", "abc123"))
        assertTrue(UpdateChecker.matchesDigest("", "anything"))
        assertFalse(UpdateChecker.matchesDigest("sha256:abc123", "abc124"))
    }
}