package com.yuqi.portal.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppResolverTest {

    @Test
    fun wechatBeatsBroaderQqRule() {
        val hit = AppResolver.resolve("weixin.qq.com")
        assertEquals("微信", hit?.name)
        assertEquals("com.tencent.mm", hit?.packageName)
    }

    @Test
    fun subdomainMatchesParentRule() {
        val hit = AppResolver.resolve("cdn.bilibili.com")
        assertEquals("哔哩哔哩", hit?.name)
    }

    @Test
    fun unknownDomainStaysUnidentified() {
        assertNull(AppResolver.resolve("example-random-host.invalid"))
        assertEquals("未识别应用", AppResolver.displayName("example-random-host.invalid"))
        assertEquals("—", AppResolver.packageName("example-random-host.invalid"))
    }

    @Test
    fun caseAndWhitespaceAreNormalized() {
        val hit = AppResolver.resolve("  DouYin.COM ")
        assertEquals("抖音", hit?.name)
    }

    @Test
    fun libraryCoversAtLeast200Apps() {
        assertTrue("规则条数 ${AppResolver.appCount} 少于 200", AppResolver.appCount >= 200)
    }

    @Test
    fun everydayAppsAreRecognized() {
        assertEquals("微信", AppResolver.resolve("wechat.com")?.name)
        assertEquals("支付宝", AppResolver.resolve("alipay.com")?.name)
        assertEquals("饿了么", AppResolver.resolve("ele.me")?.name)
        assertEquals("高德地图", AppResolver.resolve("restapi.amap.com")?.name)
        assertEquals("12306", AppResolver.resolve("kyfw.12306.cn")?.name)
        assertEquals("招商银行", AppResolver.resolve("cmbchina.com")?.name)
        assertEquals("WPS", AppResolver.resolve("wps.cn")?.name)
        assertEquals("豆包", AppResolver.resolve("doubao.com")?.name)
        assertEquals("DeepSeek", AppResolver.resolve("deepseek.com")?.name)
        assertEquals("ChatGPT", AppResolver.resolve("chatgpt.com")?.name)
        assertEquals("Steam", AppResolver.resolve("store.steampowered.com")?.name)
        assertEquals("原神", AppResolver.resolve("ys.mihoyo.com")?.name)
        assertEquals("微软服务", AppResolver.resolve("windowsupdate.com")?.name)
    }

    @Test
    fun sharedCdnDomainsFallBackToPlatformService() {
        // 这些域名由同平台的多个 App 共用，不能再硬指某一个应用
        assertEquals("字节跳动服务", AppResolver.resolve("snssdk.com")?.name)
        assertEquals("腾讯服务", AppResolver.resolve("qq.com")?.name)
        assertEquals("网易服务", AppResolver.resolve("163.com")?.name)
        assertEquals("新浪服务", AppResolver.resolve("sinaimg.cn")?.name)
        assertEquals("阿里巴巴服务", AppResolver.resolve("alicdn.com")?.name)
        // 专属子域名仍然精确命中
        assertEquals("微信", AppResolver.resolve("mmbiz.qpic.cn")?.name)
        assertEquals("今日头条", AppResolver.resolve("toutiao.com")?.name)
        assertEquals("网易云音乐", AppResolver.resolve("music.163.com")?.name)
        assertEquals("微博", AppResolver.resolve("weibo.com")?.name)
    }

    @Test
    fun honorOfKingsPackageIsCorrect() {
        val hit = AppResolver.resolve("pvp.qq.com")
        assertEquals("王者荣耀", hit?.name)
        assertEquals("com.tencent.tmgp.sgame", hit?.packageName)
    }

    @Test
    fun pcBrowsersAreRecognizedAsPcClients() {
        val edge = ClientProfile.parse(
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0"
        )
        assertEquals("电脑", edge.category)
        assertEquals("Windows 电脑", edge.os)
        assertEquals("Edge", edge.browser)
        assertEquals("Windows 电脑 · Edge", edge.label)

        val macSafari = ClientProfile.parse(
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 " +
                "(KHTML, like Gecko) Version/18.1 Safari/605.1.15"
        )
        assertEquals("电脑", macSafari.category)
        assertEquals("Mac", macSafari.os)
        assertEquals("Safari", macSafari.browser)
    }

    @Test
    fun androidUaKeepsPhoneCategoryAndVersion() {
        val profile = ClientProfile.parse(
            "Mozilla/5.0 (Linux; Android 14; 23127PN0CC Build/UKQ1.230804.001; wv) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.0.0 Mobile Safari/537.36"
        )
        assertEquals("手机", profile.category)
        assertEquals("Android 14 手机", profile.os)
        assertEquals("Chrome", profile.browser)
    }
}
