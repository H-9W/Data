package com.yuqi.portal.util

import java.util.Locale

/**
 * 域名 → 应用 的本地识别（1.3.1 新增）。
 *
 * 热点上的访客设备只能看到 DNS 域名，Android 不会把「哪个应用发的请求」告诉热点侧，
 * 所以这里用一份内置的域名特征库做推断：命中就给出应用名与包名，未命中就标成「未识别应用」。
 *
 * 说明：
 * - 只在本地比对，不联网、不上传任何域名；
 * - 同一应用可能有多个域名（登录、CDN、支付），这里只列最常见的那几个；
 * - 结果会标注「推断」，导出报告里也保留原始域名，避免把推断当成事实。
 */
object AppResolver {

    data class AppHit(val name: String, val packageName: String)

    private data class Rule(
        val name: String,
        val packageName: String,
        val domains: List<String>
    )

    private val RULES = listOf(
        Rule("微信", "com.tencent.mm", listOf("weixin.qq.com", "wx.qq.com", "wechat.com", "weixin.com", "servicewechat.com", "tenpay.com")),
        Rule("QQ", "com.tencent.mobileqq", listOf("im.qq.com", "qzone.qq.com", "qqmail.qq.com", "qq.com")),
        Rule("QQ 邮箱", "com.tencent.androidqqmail", listOf("mail.qq.com", "exmail.qq.com")),
        Rule("企业微信", "com.tencent.wework", listOf("work.weixin.qq.com", "wework.cn")),
        Rule("腾讯会议", "com.tencent.wemeet.app", listOf("wemeet.qq.com", "meeting.tencent.com")),
        Rule("腾讯视频", "com.tencent.qqlive", listOf("v.qq.com", "qqlive.com", "gtimg.cn")),
        Rule("QQ 音乐", "com.tencent.qqmusic", listOf("y.qq.com", "qqmusic.com")),
        Rule("王者荣耀", "com.tencent.tmgy", listOf("pvp.qq.com")),
        Rule("和平精英", "com.tencent.tmgp.pubgmhd", listOf("pubgmobile.com", "pubg.com")),
        Rule("抖音", "com.ss.android.ugc.aweme", listOf("douyin.com", "douyinpic.com", "douyinvod.com", "aweme.snssdk.com")),
        Rule("抖音极速版", "com.ss.android.ugc.aweme.lite", listOf("douyinlite.com")),
        Rule("今日头条", "com.ss.android.article.news", listOf("toutiao.com", "toutiaoimg.com", "snssdk.com")),
        Rule("西瓜视频", "com.ss.android.article.video", listOf("ixigua.com")),
        Rule("飞书", "com.ss.android.lark", listOf("feishu.cn", "larksuite.com", "feishu.net")),
        Rule("快手", "com.smile.gifmaker", listOf("kuaishou.com", "gifshow.com", "kuaishouzt.com", "chenzhongtech.com")),
        Rule("小红书", "com.xingin.xhs", listOf("xiaohongshu.com", "xhslink.com", "xhs.cn")),
        Rule("微博", "com.sina.weibo", listOf("weibo.com", "weibo.cn", "sinaimg.cn", "sina.com.cn")),
        Rule("哔哩哔哩", "tv.danmaku.bili", listOf("bilibili.com", "b23.tv", "bilivideo.com", "hdslb.com", "bilibili.tv")),
        Rule("网易云音乐", "com.netease.cloudmusic", listOf("music.163.com", "126.net", "163.com")),
        Rule("网易邮箱", "com.netease.mail", listOf("mail.163.com", "mail.126.com")),
        Rule("网易新闻", "com.netease.newsreader.activity", listOf("news.163.com", "163.com")),
        Rule("爱奇艺", "com.qiyi.video", listOf("iqiyi.com", "qiyi.com", "iqiyiimg.com")),
        Rule("优酷", "com.youku.phone", listOf("youku.com", "youku.tv", "ykimg.com")),
        Rule("芒果 TV", "com.hunantv.imgo.activity", listOf("mgtv.com", "hunantv.com")),
        Rule("腾讯动漫", "com.tencent.qqcomic", listOf("ac.qq.com")),
        Rule("淘宝", "com.taobao.taobao", listOf("taobao.com", "tbcdn.cn", "alicdn.com")),
        Rule("天猫", "com.tmall.wireless", listOf("tmall.com", "tmall.hk")),
        Rule("支付宝", "com.eg.android.AlipayGphone", listOf("alipay.com", "alipayobjects.com", "alipay.cn")),
        Rule("京东", "com.jingdong.app.mall", listOf("jd.com", "360buy.com", "jd.cn", "jdpay.com")),
        Rule("拼多多", "com.xunmeng.pinduoduo", listOf("pinduoduo.com", "yangkeduo.com", "pddpic.com")),
        Rule("美团", "com.sankuai.meituan", listOf("meituan.com", "meituan.net", "dianping.com")),
        Rule("饿了么", "me.ele", listOf("ele.me", "eleme.cn", "elemecdn.com")),
        Rule("携程", "ctrip.android.view", listOf("ctrip.com", "ctrip.cn", "trip.com")),
        Rule("12306", "cn.12306", listOf("12306.cn")),
        Rule("高德地图", "com.autonavi.minimap", listOf("amap.com", "autonavi.com", "amapapi.com")),
        Rule("百度地图", "com.baidu.BaiduMap", listOf("map.baidu.com", "baidumap.com")),
        Rule("腾讯地图", "com.tencent.map", listOf("map.qq.com", "qqmap.com")),
        Rule("百度", "com.baidu.searchbox", listOf("baidu.com", "bdstatic.com", "baidubce.com")),
        Rule("知乎", "com.zhihu.android", listOf("zhihu.com", "zhimg.com")),
        Rule("豆瓣", "com.douban.frodo", listOf("douban.com", "doubanio.com")),
        Rule("钉钉", "com.alibaba.android.rimet", listOf("dingtalk.com", "dingtalk.cn", "dingtalkapps.com")),
        Rule("夸克浏览器", "com.quark.browser", listOf("quark.cn", "myquark.cn")),
        Rule("UC 浏览器", "com.ucmobile", listOf("uc.cn", "ucweb.com")),
        Rule("原神", "com.miHoYo.Yuanshen", listOf("mihoyo.com", "hoyoverse.com", "yuanshen.com")),
        Rule("Steam", "com.valvesoftware.android.steam.community", listOf("steampowered.com", "steamcommunity.com", "steamusercontent.com")),
        Rule("GitHub", "com.github.android", listOf("github.com", "githubusercontent.com", "github.io")),
        Rule("YouTube", "com.google.android.youtube", listOf("youtube.com", "ytimg.com", "googlevideo.com")),
        Rule("Google 服务", "com.google.android.gms", listOf("google.com", "gstatic.com", "googleapis.com", "googleusercontent.com")),
        Rule("WhatsApp", "com.whatsapp", listOf("whatsapp.com", "whatsapp.net")),
        Rule("Telegram", "org.telegram.messenger", listOf("telegram.org", "t.me", "telegram.me")),
        Rule("Instagram", "com.instagram.android", listOf("instagram.com", "cdninstagram.com")),
        Rule("Facebook", "com.facebook.katana", listOf("facebook.com", "fbcdn.net")),
        Rule("X（推特）", "com.twitter.android", listOf("twitter.com", "x.com", "t.co")),
        Rule("微软服务", "com.microsoft", listOf("microsoft.com", "live.com", "office.com", "windowsupdate.com")),
        Rule("苹果服务", "com.apple", listOf("apple.com", "icloud.com", "mzstatic.com")),
        Rule("小米服务", "com.miui", listOf("miui.com", "xiaomi.com", "mi.com", "miui.net", "xiaomi.net")),
        Rule("华为服务", "com.huawei", listOf("huawei.com", "hicloud.com", "huawei.com.cn", "vmall.com")),
        Rule("OPPO 服务", "com.oppo", listOf("oppo.com", "coloros.com", "heytap.com", "oppomobile.com")),
        Rule("vivo 服务", "com.vivo", listOf("vivo.com", "vivoglobal.com", "vivo.com.cn")),
        Rule("三星服务", "com.samsung", listOf("samsung.com", "samsungapps.com", "samsungcloud.com")),
        Rule("百度网盘", "com.baidu.netdisk", listOf("pan.baidu.com", "baiduyun.com")),
        Rule("阿里云盘", "com.alicloud.databox", listOf("aliyundrive.com", "alipan.com")),
        Rule("系统网络检测", "android", listOf("connectivitycheck.gstatic.com", "connectivitycheck.android.com", "captive.apple.com"))
    )

    /** 域名越长越优先，避免 `qq.com` 抢走 `weixin.qq.com` 这种更具体的命中。 */
    private val INDEX: List<Pair<String, Rule>> = RULES
        .flatMap { rule -> rule.domains.map { domain -> domain.lowercase(Locale.US) to rule } }
        .sortedByDescending { it.first.length }

    fun resolve(host: String): AppHit? {
        val clean = host.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return null
        for ((domain, rule) in INDEX) {
            if (clean == domain || clean.endsWith(".$domain")) {
                return AppHit(rule.name, rule.packageName)
            }
        }
        return null
    }

    /** 列表里显示的应用名；识别不到时给一个中性标签。 */
    fun displayName(host: String): String = resolve(host)?.name ?: "未识别应用"

    fun packageName(host: String): String = resolve(host)?.packageName ?: "—"
}
