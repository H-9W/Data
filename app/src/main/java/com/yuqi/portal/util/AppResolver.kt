package com.yuqi.portal.util

import java.util.Locale

/**
 * 域名 → 应用 的本地识别（1.3.1 新增，1.3.2 扩到 200+ 条）。
 *
 * 热点上的访客设备只能看到 DNS 域名，Android 不会把「哪个应用发的请求」告诉热点侧，
 * 所以这里用一份内置的域名特征库做推断：命中就给出应用名与包名，未命中就标成「未识别应用」。
 *
 * 说明：
 * - 只在本地比对，不联网、不上传任何域名；
 * - 同一应用通常有多个域名（登录、CDN、支付），这里挑最常见的几个；
 * - 覆盖日常社交、购物、影音、出行、金融、办公、游戏、系统服务等 200+ 应用；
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
        // ---------- 腾讯系 ----------
        Rule("微信", "com.tencent.mm", listOf("weixin.qq.com", "wx.qq.com", "wechat.com", "servicewechat.com", "tenpay.com", "mmbiz.qpic.cn")),
        Rule("QQ", "com.tencent.mobileqq", listOf("im.qq.com")),
        Rule("QQ 空间", "com.tencent.qzone", listOf("qzone.qq.com")),
        Rule("QQ 邮箱", "com.tencent.androidqqmail", listOf("mail.qq.com", "exmail.qq.com")),
        Rule("企业微信", "com.tencent.wework", listOf("work.weixin.qq.com", "wework.cn")),
        Rule("腾讯会议", "com.tencent.wemeet.app", listOf("wemeet.qq.com", "meeting.tencent.com")),
        Rule("腾讯视频", "com.tencent.qqlive", listOf("v.qq.com", "qqlive.com")),
        Rule("腾讯服务", "com.tencent", listOf("qq.com", "gtimg.cn", "tencent.com", "qpic.cn")),
        Rule("QQ 音乐", "com.tencent.qqmusic", listOf("y.qq.com", "qqmusic.com")),
        Rule("腾讯新闻", "com.tencent.news", listOf("news.qq.com")),
        Rule("腾讯体育", "com.tencent.sports", listOf("sports.qq.com")),
        Rule("腾讯文档", "com.tencent.docs", listOf("docs.qq.com")),
        Rule("腾讯微云", "com.tencent.weiyun", listOf("weiyun.com")),
        Rule("腾讯地图", "com.tencent.map", listOf("map.qq.com", "qqmap.com")),
        Rule("QQ 浏览器", "com.tencent.mtt", listOf("qqbrowser.com")),
        Rule("应用宝", "com.tencent.android.qqdownloader", listOf("sj.qq.com")),
        Rule("腾讯手机管家", "com.tencent.qqpimsecure", listOf("security.qq.com")),
        Rule("微信读书", "com.tencent.weread", listOf("weread.qq.com")),
        Rule("QQ 阅读", "com.tencent.reading", listOf("book.qq.com")),
        Rule("腾讯动漫", "com.tencent.qqcomic", listOf("ac.qq.com")),
        Rule("王者荣耀", "com.tencent.tmgp.sgame", listOf("pvp.qq.com", "sgame.qq.com")),
        Rule("和平精英", "com.tencent.tmgp.pubgmhd", listOf("pubgmobile.com", "pubg.com")),
        Rule("英雄联盟手游", "com.tencent.lolm", listOf("lolm.qq.com")),
        Rule("金铲铲之战", "com.tencent.jkchess", listOf("jkchess.qq.com")),
        Rule("火影忍者手游", "com.tencent.KiHan", listOf("naruto.qq.com")),
        Rule("穿越火线", "com.tencent.tmgp.cf", listOf("cf.qq.com")),
        Rule("使命召唤手游", "com.tencent.tmgp.cod", listOf("codm.qq.com")),

        // ---------- 阿里系 ----------
        Rule("淘宝", "com.taobao.taobao", listOf("taobao.com")),
        Rule("天猫", "com.tmall.wireless", listOf("tmall.com")),
        Rule("阿里巴巴服务", "com.alibaba", listOf("alicdn.com", "tbcdn.cn", "alibaba.com")),
        Rule("天猫", "com.tmall.wireless", listOf("tmall.com", "tmall.hk")),
        Rule("支付宝", "com.eg.android.AlipayGphone", listOf("alipay.com", "alipayobjects.com", "alipay.cn")),
        Rule("钉钉", "com.alibaba.android.rimet", listOf("dingtalk.com", "dingtalkapps.com")),
        Rule("闲鱼", "com.taobao.idlefish", listOf("goofish.com", "2.taobao.com")),
        Rule("飞猪", "com.taobao.trip", listOf("fliggy.com")),
        Rule("饿了么", "me.ele", listOf("ele.me", "eleme.cn", "elemecdn.com")),
        Rule("盒马", "com.freshippo", listOf("freshippo.com")),
        Rule("高德地图", "com.autonavi.minimap", listOf("amap.com", "autonavi.com", "amapapi.com")),
        Rule("优酷", "com.youku.phone", listOf("youku.com", "ykimg.com")),
        Rule("UC 浏览器", "com.ucmobile", listOf("uc.cn", "ucweb.com")),
        Rule("夸克", "com.quark.browser", listOf("quark.cn", "myquark.cn")),
        Rule("阿里云", "com.alibaba.aliyun", listOf("aliyun.com")),
        Rule("阿里云盘", "com.alicloud.databox", listOf("aliyundrive.com", "alipan.com")),
        Rule("菜鸟", "com.cainiao.wireless", listOf("cainiao.com")),
        Rule("1688", "com.alibaba.android.buy", listOf("1688.com")),
        Rule("千牛", "com.taobao.qianniu", listOf("qianniu.com")),
        Rule("淘票票", "com.taobao.movie", listOf("taopiaopiao.com")),
        Rule("大麦", "com.damai", listOf("damai.cn")),
        Rule("一淘", "com.taobao.etao", listOf("etao.com")),
        Rule("阿里健康", "com.alibaba.health", listOf("alihealth.cn")),
        Rule("阿里邮箱", "com.alibaba.alimail", listOf("mail.aliyun.com")),
        Rule("通义", "com.aliyun.tongyi", listOf("tongyi.aliyun.com")),

        // ---------- 字节跳动 ----------
        Rule("抖音", "com.ss.android.ugc.aweme", listOf("douyin.com", "douyinpic.com", "douyinvod.com", "aweme.snssdk.com", "iesdouyin.com")),
        Rule("抖音极速版", "com.ss.android.ugc.aweme.lite", listOf("douyinlite.com")),
        Rule("今日头条", "com.ss.android.article.news", listOf("toutiao.com", "toutiaoimg.com")),
        Rule("字节跳动服务", "com.bytedance", listOf("snssdk.com", "bytedance.com", "byteimg.com")),
        Rule("西瓜视频", "com.ss.android.article.video", listOf("ixigua.com")),
        Rule("懂车帝", "com.ss.android.auto", listOf("dongchedi.com")),
        Rule("飞书", "com.ss.android.lark", listOf("feishu.cn", "larksuite.com")),
        Rule("番茄小说", "com.dragon.read", listOf("fanqienovel.com")),
        Rule("剪映", "com.lemon.lv", listOf("capcut.com")),
        Rule("TikTok", "com.zhiliaoapp.musically", listOf("tiktok.com")),
        Rule("皮皮虾", "com.ss.android.ugc.aweme.pipix", listOf("pipix.com")),

        // ---------- 百度系 ----------
        Rule("百度", "com.baidu.searchbox", listOf("baidu.com", "bdstatic.com", "baidubce.com")),
        Rule("百度网盘", "com.baidu.netdisk", listOf("pan.baidu.com", "baiduyun.com")),
        Rule("百度地图", "com.baidu.BaiduMap", listOf("map.baidu.com", "baidumap.com")),
        Rule("百度贴吧", "com.baidu.tieba", listOf("tieba.baidu.com")),
        Rule("百度文库", "com.baidu.wenku", listOf("wenku.baidu.com")),
        Rule("百度输入法", "com.baidu.input", listOf("shurufa.baidu.com")),
        Rule("好看视频", "com.baidu.haokan", listOf("haokan.baidu.com")),
        Rule("百度翻译", "com.baidu.translate", listOf("fanyi.baidu.com")),
        Rule("百度手机助手", "com.baidu.appsearch", listOf("shouji.baidu.com")),
        Rule("百度智能云", "com.baidu.cloud", listOf("cloud.baidu.com")),
        Rule("文心一言", "com.baidu.yiyan", listOf("yiyan.baidu.com")),
        Rule("爱奇艺", "com.qiyi.video", listOf("iqiyi.com", "qiyi.com", "iqiyiimg.com")),

        // ---------- 小米 ----------
        Rule("小米服务", "com.miui", listOf("miui.com", "xiaomi.com", "mi.com", "miui.net", "xiaomi.net")),
        Rule("小米商城", "com.xiaomi.shop", listOf("shop.mi.com")),
        Rule("小米有品", "com.xiaomi.youpin", listOf("youpin.mi.com")),
        Rule("米家", "com.xiaomi.mihome", listOf("mihome.mi.com")),
        Rule("小米运动健康", "com.mi.health", listOf("health.mi.com")),
        Rule("小米云服务", "com.miui.cloudservice", listOf("i.mi.com")),
        Rule("小米社区", "com.xiaomi.vipaccount", listOf("xiaomi.cn")),
        Rule("小米钱包", "com.mipay.wallet", listOf("mipay.com")),

        // ---------- 华为 / 荣耀 ----------
        Rule("华为服务", "com.huawei", listOf("huawei.com", "hicloud.com", "huawei.com.cn")),
        Rule("华为应用市场", "com.huawei.appmarket", listOf("appgallery.huawei.com")),
        Rule("华为云空间", "com.huawei.hwid", listOf("cloud.huawei.com")),
        Rule("华为运动健康", "com.huawei.health", listOf("health.huawei.com")),
        Rule("华为商城", "com.vmall.client", listOf("vmall.com")),
        Rule("华为浏览器", "com.huawei.browser", listOf("browser.huawei.com")),
        Rule("华为云", "com.huawei.cloud", listOf("huaweicloud.com")),
        Rule("荣耀服务", "com.hihonor", listOf("hihonor.com")),

        // ---------- OPPO / vivo / 三星 ----------
        Rule("OPPO 服务", "com.oppo", listOf("oppo.com", "coloros.com", "heytap.com")),
        Rule("vivo 服务", "com.vivo", listOf("vivo.com", "vivoglobal.com")),
        Rule("三星服务", "com.samsung", listOf("samsung.com", "samsungapps.com", "samsungcloud.com")),
        Rule("三星应用商店", "com.sec.android.app.samsungapps", listOf("galaxystore.samsung.com")),

        // ---------- Google ----------
        Rule("Google 服务", "com.google.android.gms", listOf("googleapis.com", "googleusercontent.com", "gstatic.com")),
        Rule("Google 搜索", "com.google.android.googlequicksearchbox", listOf("google.com")),
        Rule("YouTube", "com.google.android.youtube", listOf("youtube.com", "ytimg.com", "googlevideo.com")),
        Rule("Google Play", "com.android.vending", listOf("play.google.com")),
        Rule("Gmail", "com.google.android.gm", listOf("gmail.com")),
        Rule("Google 地图", "com.google.android.apps.maps", listOf("maps.google.com")),
        Rule("Google 相册", "com.google.android.apps.photos", listOf("photos.google.com")),
        Rule("Google Drive", "com.google.android.apps.docs", listOf("drive.google.com")),
        Rule("Chrome", "com.android.chrome", listOf("chrome.com")),
        Rule("Google 翻译", "com.google.android.apps.translate", listOf("translate.google.com")),
        Rule("Gemini", "com.google.android.apps.bard", listOf("gemini.google.com")),

        // ---------- 微软 ----------
        Rule("Office", "com.microsoft.office.officehubrow", listOf("office.com", "office365.com")),
        Rule("微软服务", "com.microsoft", listOf("microsoft.com", "windowsupdate.com", "live.com")),
        Rule("Edge", "com.microsoft.emmx", listOf("microsoftedge.microsoft.com")),
        Rule("OneDrive", "com.microsoft.skydrive", listOf("onedrive.com")),
        Rule("Outlook", "com.microsoft.outlook", listOf("outlook.com")),
        Rule("Teams", "com.microsoft.teams", listOf("teams.microsoft.com")),
        Rule("Xbox", "com.microsoft.xboxone.smartglass", listOf("xbox.com")),
        Rule("Bing", "com.microsoft.bing", listOf("bing.com")),
        Rule("Skype", "com.skype.raider", listOf("skype.com")),
        Rule("LinkedIn", "com.linkedin.android", listOf("linkedin.com")),
        Rule("Copilot", "com.microsoft.copilot", listOf("copilot.microsoft.com")),
        Rule("Azure", "com.microsoft.azure", listOf("azure.microsoft.com")),

        // ---------- 苹果 ----------
        Rule("苹果服务", "com.apple", listOf("apple.com", "icloud.com", "mzstatic.com")),
        Rule("App Store", "com.apple.AppStore", listOf("apps.apple.com")),
        Rule("Apple Music", "com.apple.android.music", listOf("music.apple.com")),
        Rule("苹果地图", "com.apple.Maps", listOf("maps.apple.com")),

        // ---------- 海外社交 ----------
        Rule("Facebook", "com.facebook.katana", listOf("facebook.com", "fbcdn.net")),
        Rule("Instagram", "com.instagram.android", listOf("instagram.com", "cdninstagram.com")),
        Rule("WhatsApp", "com.whatsapp", listOf("whatsapp.com", "whatsapp.net")),
        Rule("Messenger", "com.facebook.orca", listOf("messenger.com")),
        Rule("Threads", "com.instagram.barcelona", listOf("threads.net")),
        Rule("X（推特）", "com.twitter.android", listOf("twitter.com", "x.com", "t.co")),
        Rule("Telegram", "org.telegram.messenger", listOf("telegram.org", "t.me")),
        Rule("Snapchat", "com.snapchat.android", listOf("snapchat.com")),
        Rule("Discord", "com.discord", listOf("discord.com", "discordapp.com")),
        Rule("Reddit", "com.reddit.frontpage", listOf("reddit.com")),
        Rule("Pinterest", "com.pinterest", listOf("pinterest.com")),
        Rule("Line", "com.linecorp.line", listOf("line.me")),
        Rule("KakaoTalk", "com.kakao.talk", listOf("kakao.com")),
        Rule("Signal", "org.thoughtcrime.securesms", listOf("signal.org")),

        // ---------- 办公 / 协作 ----------
        Rule("Zoom", "us.zoom.videomeetings", listOf("zoom.us")),
        Rule("Slack", "com.Slack", listOf("slack.com")),
        Rule("Notion", "com.notion.id", listOf("notion.so")),
        Rule("Figma", "com.figma.figma", listOf("figma.com")),
        Rule("Adobe", "com.adobe.reader", listOf("adobe.com")),
        Rule("Canva", "com.canva.editor", listOf("canva.com")),
        Rule("Trello", "com.trello", listOf("trello.com")),
        Rule("Asana", "com.asana.app", listOf("asana.com")),
        Rule("Jira", "com.atlassian.android.jira", listOf("atlassian.com")),
        Rule("GitLab", "com.gitlab.android", listOf("gitlab.com")),
        Rule("GitHub", "com.github.android", listOf("github.com", "githubusercontent.com")),
        Rule("Dropbox", "com.dropbox.android", listOf("dropbox.com")),
        Rule("Evernote", "com.evernote", listOf("evernote.com")),
        Rule("WPS", "cn.wps.moffice_eng", listOf("wps.com", "wps.cn")),
        Rule("石墨文档", "com.shimo", listOf("shimo.im")),
        Rule("语雀", "com.yuque", listOf("yuque.com")),
        Rule("迅雷", "com.xunlei.downloadprovider", listOf("xunlei.com")),
        Rule("115", "com.115.personal", listOf("115.com")),
        Rule("坚果云", "com.nutstore.android", listOf("jianguoyun.com")),
        Rule("有道云笔记", "com.youdao.note", listOf("note.youdao.com")),
        Rule("有道词典", "com.youdao.dict", listOf("youdao.com")),

        // ---------- 输入法 / 安全 / 浏览器 ----------
        Rule("搜狗输入法", "com.sohu.inputmethod.sogou", listOf("sogou.com", "shurufa.sogou.com")),
        Rule("讯飞输入法", "com.iflytek.inputmethod", listOf("iflytek.com")),
        Rule("讯飞星火", "com.iflytek.spark", listOf("xfyun.cn")),
        Rule("360", "com.qihoo360.mobilesafe", listOf("360.cn")),
        Rule("360 浏览器", "com.qihoo.browser", listOf("browser.360.cn")),
        Rule("火绒", "com.huorong", listOf("huorong.cn")),
        Rule("鲁大师", "com.ludashi.benchmark", listOf("ludashi.com")),
        Rule("搜狗浏览器", "com.sogou.explorer", listOf("ie.sogou.com")),
        Rule("Firefox", "org.mozilla.firefox", listOf("mozilla.org", "firefox.com")),
        Rule("Opera", "com.opera.browser", listOf("opera.com")),
        Rule("Brave", "com.brave.browser", listOf("brave.com")),

        // ---------- 影音 / 阅读 ----------
        Rule("网易云音乐", "com.netease.cloudmusic", listOf("music.163.com")),
        Rule("网易服务", "com.netease", listOf("163.com", "126.net")),
        Rule("网易邮箱", "com.netease.mail", listOf("mail.163.com", "mail.126.com")),
        Rule("网易新闻", "com.netease.newsreader.activity", listOf("news.163.com")),
        Rule("网易严选", "com.netease.yanxuan", listOf("you.163.com")),
        Rule("哔哩哔哩", "tv.danmaku.bili", listOf("bilibili.com", "b23.tv", "bilivideo.com", "hdslb.com")),
        Rule("AcFun", "com.acfun", listOf("acfun.cn")),
        Rule("酷狗音乐", "com.kugou.android", listOf("kugou.com")),
        Rule("酷我音乐", "com.kuwo.player", listOf("kuwo.cn")),
        Rule("喜马拉雅", "com.ximalaya.ting.android", listOf("ximalaya.com")),
        Rule("蜻蜓 FM", "com.qingting", listOf("qingting.fm")),
        Rule("荔枝", "com.duowan.lizhi", listOf("lizhi.fm")),
        Rule("猫耳 FM", "com.missevan", listOf("missevan.com")),
        Rule("咪咕音乐", "com.cmcc.cmreader", listOf("music.migu.cn")),
        Rule("咪咕视频", "com.cmcc.cmvideo", listOf("migu.cn")),
        Rule("芒果 TV", "com.hunantv.imgo.activity", listOf("mgtv.com", "hunantv.com")),
        Rule("搜狐视频", "com.sohu.sohuvideo", listOf("sohu.com")),
        Rule("起点读书", "com.qidian.QDReader", listOf("qidian.com")),
        Rule("七猫小说", "com.qimao.xiaoshuo", listOf("qimao.com")),
        Rule("掌阅", "com.chaozh.reader", listOf("zhangyue.com")),
        Rule("晋江文学城", "com.jjwxc", listOf("jjwxc.net")),

        // ---------- 社交 / 社区 / 资讯 ----------
        Rule("微博", "com.sina.weibo", listOf("weibo.com", "weibo.cn")),
        Rule("新浪服务", "com.sina", listOf("sina.com.cn", "sinaimg.cn")),
        Rule("新浪新闻", "com.sina.news", listOf("sina.cn")),
        Rule("新浪邮箱", "com.sina.mail", listOf("mail.sina.com.cn")),
        Rule("小红书", "com.xingin.xhs", listOf("xiaohongshu.com", "xhslink.com", "xhs.cn")),
        Rule("快手", "com.smile.gifmaker", listOf("kuaishou.com", "gifshow.com", "kuaishouzt.com", "chenzhongtech.com")),
        Rule("知乎", "com.zhihu.android", listOf("zhihu.com", "zhimg.com")),
        Rule("豆瓣", "com.douban.frodo", listOf("douban.com", "doubanio.com")),
        Rule("虎扑", "com.hupu.games", listOf("hupu.com")),
        Rule("NGA", "com.duowan.nga", listOf("nga.cn")),
        Rule("V2EX", "com.v2ex", listOf("v2ex.com")),
        Rule("果壳", "com.guokr", listOf("guokr.com")),
        Rule("澎湃新闻", "com.wondertek", listOf("thepaper.cn")),
        Rule("界面新闻", "com.jiemian", listOf("jiemian.com")),
        Rule("财新", "com.caixin", listOf("caixin.com")),
        Rule("第一财经", "com.yicai", listOf("yicai.com")),
        Rule("36 氪", "com.36kr", listOf("36kr.com")),
        Rule("虎嗅", "com.huxiu", listOf("huxiu.com")),
        Rule("少数派", "com.sspai", listOf("sspai.com")),
        Rule("爱范儿", "com.ifanr", listOf("ifanr.com")),
        Rule("快科技", "com.mydrivers", listOf("mydrivers.com")),
        Rule("IT 之家", "com.ruanmei.ithome", listOf("ithome.com")),
        Rule("中关村在线", "com.zol", listOf("zol.com.cn")),
        Rule("太平洋电脑", "com.pconline", listOf("pconline.com.cn")),
        Rule("游民星空", "com.gamersky", listOf("gamersky.com")),
        Rule("3DM", "com.3dmgame", listOf("3dmgame.com")),
        Rule("游侠网", "com.ali213", listOf("ali213.net")),

        // ---------- 购物 ----------
        Rule("京东", "com.jingdong.app.mall", listOf("jd.com", "360buy.com", "jd.cn", "jdpay.com")),
        Rule("拼多多", "com.xunmeng.pinduoduo", listOf("pinduoduo.com", "yangkeduo.com", "pddpic.com")),
        Rule("唯品会", "com.achievo.vipshop", listOf("vip.com")),
        Rule("苏宁易购", "com.suning.mobile", listOf("suning.com")),
        Rule("当当", "com.dangdang.buy2", listOf("dangdang.com")),
        Rule("得物", "com.shizhuang.duapp", listOf("dewu.com")),
        Rule("识货", "com.shihuo", listOf("shihuo.cn")),
        Rule("山姆会员店", "com.samsclub", listOf("samsclub.cn")),

        // ---------- 生活服务 ----------
        Rule("美团", "com.sankuai.meituan", listOf("meituan.com", "meituan.net", "dianping.com")),
        Rule("大众点评", "com.dianping.v1", listOf("dianping.com.cn")),
        Rule("58 同城", "com.wuba", listOf("58.com")),
        Rule("贝壳找房", "com.lianjia.beike", listOf("ke.com")),
        Rule("链家", "com.lianjia.lianjiaweb", listOf("lianjia.com")),
        Rule("安居客", "com.anjuke.android.app", listOf("anjuke.com")),
        Rule("自如", "com.ziroom.ziroomct", listOf("ziroom.com")),
        Rule("瓜子二手车", "com.guazi.android", listOf("guazi.com")),
        Rule("汽车之家", "com.autohome.app", listOf("autohome.com.cn")),
        Rule("易车", "com.yiche.autoeasy", listOf("yiche.com")),
        Rule("滴滴出行", "com.sdu.didi.psnger", listOf("didiglobal.com", "xiaojukeji.com")),
        Rule("哈啰", "com.jingyao.easybike", listOf("hellobike.com")),
        Rule("顺丰", "com.sfexpress.mobile", listOf("sf-express.com")),
        Rule("圆通", "com.yto", listOf("yto.net.cn")),
        Rule("中通", "com.zto.app", listOf("zto.com")),
        Rule("韵达", "com.yunda", listOf("yundaex.com")),
        Rule("申通", "com.sto", listOf("sto.cn")),
        Rule("瑞幸咖啡", "com.lucky.luckincoffee", listOf("luckincoffee.com")),
        Rule("星巴克", "com.starbucks.cn", listOf("starbucks.com.cn")),
        Rule("麦当劳", "com.mcdonalds", listOf("mcdonalds.com.cn")),
        Rule("肯德基", "com.kfc", listOf("kfc.com.cn")),
        Rule("海底捞", "com.haidilao", listOf("haidilao.com")),
        Rule("下厨房", "com.xiachufang", listOf("xiachufang.com")),
        Rule("豆果美食", "com.douguo", listOf("douguo.com")),
        Rule("多点", "com.dmall.mall", listOf("dmall.com")),

        // ---------- 旅行 / 出行 ----------
        Rule("携程", "ctrip.android.view", listOf("ctrip.com", "ctrip.cn", "trip.com")),
        Rule("去哪儿", "com.qunar", listOf("qunar.com")),
        Rule("同程旅行", "com.tongcheng.android", listOf("ly.com")),
        Rule("途牛", "com.tuniu", listOf("tuniu.com")),
        Rule("马蜂窝", "com.mfw.roadbook", listOf("mafengwo.cn")),
        Rule("12306", "cn.12306", listOf("12306.cn")),
        Rule("航旅纵横", "com.umetrip.android.msky", listOf("umetrip.com.cn")),
        Rule("高铁管家", "com.gtgj", listOf("gaotie.cn")),
        Rule("艺龙", "com.elong", listOf("elong.com")),
        Rule("Booking", "com.booking", listOf("booking.com")),
        Rule("Airbnb", "com.airbnb.android", listOf("airbnb.com")),
        Rule("Uber", "com.ubercab", listOf("uber.com")),
        Rule("Amazon", "com.amazon.mShop.android.shopping", listOf("amazon.com", "media-amazon.com")),

        // ---------- 金融 / 支付 ----------
        Rule("云闪付", "com.unionpay", listOf("unionpay.com", "95516.com")),
        Rule("工商银行", "com.icbc", listOf("icbc.com.cn")),
        Rule("建设银行", "com.chinamworld.main", listOf("ccb.com")),
        Rule("农业银行", "com.android.bankabc", listOf("abchina.com")),
        Rule("中国银行", "com.chinamworld.bocmbci", listOf("boc.cn")),
        Rule("招商银行", "cmb.pb", listOf("cmbchina.com")),
        Rule("交通银行", "com.bankcomm.Bankcomm", listOf("bankcomm.com")),
        Rule("邮储银行", "com.yitong.mbank.psbc", listOf("psbc.com")),
        Rule("京东金融", "com.jd.jrapp", listOf("jdjr.com")),
        Rule("同花顺", "com.hexin.plat.android", listOf("10jqka.com.cn")),
        Rule("东方财富", "com.eastmoney.android.berlin", listOf("eastmoney.com")),
        Rule("天天基金", "com.eastmoney.android.fund", listOf("1234567.com.cn")),
        Rule("雪球", "com.xueqiu.android", listOf("xueqiu.com")),
        Rule("富途牛牛", "com.futunn", listOf("futunn.com")),
        Rule("币安", "com.binance.dev", listOf("binance.com")),
        Rule("OKX", "com.okinc.okex", listOf("okx.com")),
        Rule("PayPal", "com.paypal.android.p2pmobile", listOf("paypal.com")),

        // ---------- 医疗 / 运动 ----------
        Rule("微医", "com.guahao", listOf("guahao.com")),
        Rule("好大夫", "com.haodf", listOf("haodf.com")),
        Rule("丁香医生", "com.dxy", listOf("dxy.com")),
        Rule("Keep", "com.gotokeep.keep", listOf("keep.com")),
        Rule("咕咚", "com.codoon", listOf("codoon.com")),
        Rule("薄荷健康", "com.boohee", listOf("boohee.com")),

        // ---------- 教育 ----------
        Rule("学习强国", "com.xuexi", listOf("xuexi.cn")),
        Rule("作业帮", "com.baidu.homework", listOf("zuoyebang.com")),
        Rule("猿辅导", "com.yuanfudao.android", listOf("yuanfudao.com")),
        Rule("小猿搜题", "com.fenbi.android.solar", listOf("fenbi.com")),
        Rule("学而思", "com.xueersi", listOf("xueersi.com")),
        Rule("得到", "com.luojilab", listOf("dedao.cn")),
        Rule("百词斩", "com.baicizhan", listOf("baicizhan.com")),
        Rule("扇贝", "com.shanbay", listOf("shanbay.com")),
        Rule("可可英语", "com.kekenet", listOf("kekenet.com")),
        Rule("Duolingo", "com.duolingo", listOf("duolingo.com")),

        // ---------- 游戏 / 海外 ----------
        Rule("原神", "com.miHoYo.Yuanshen", listOf("mihoyo.com", "hoyoverse.com", "yuanshen.com")),
        Rule("米游社", "com.miHoYo.miHoYo", listOf("miyoushe.com")),
        Rule("崩坏 3", "com.miHoYo.bh3", listOf("bh3.mihoyo.com")),
        Rule("崩坏：星穹铁道", "com.miHoYo.hkrpg", listOf("sr.mihoyo.com")),
        Rule("绝区零", "com.miHoYo.zenless", listOf("zzz.mihoyo.com")),
        Rule("Steam", "com.valvesoftware.android.steam.community", listOf("steampowered.com", "steamcommunity.com", "steamusercontent.com")),
        Rule("Epic Games", "com.epicgames.portal", listOf("epicgames.com")),
        Rule("暴雪战网", "com.blizzard.messenger", listOf("blizzard.com")),
        Rule("Riot Games", "com.riotgames.mobile", listOf("riotgames.com")),
        Rule("EA", "com.ea.game", listOf("ea.com")),
        Rule("Ubisoft", "com.ubisoft", listOf("ubisoft.com")),
        Rule("Rockstar", "com.rockstargames", listOf("rockstargames.com")),
        Rule("GOG", "com.gog.galaxy", listOf("gog.com")),
        Rule("Minecraft", "com.mojang.minecraftpe", listOf("minecraft.net")),
        Rule("Roblox", "com.roblox.client", listOf("roblox.com")),
        Rule("Supercell", "com.supercell.clashofclans", listOf("supercell.com")),
        Rule("Free Fire", "com.dts.freefireth", listOf("freefiremobile.com")),
        Rule("蛋仔派对", "com.netease.eggparty", listOf("eggparty.com")),

        // ---------- 流媒体 ----------
        Rule("Spotify", "com.spotify.music", listOf("spotify.com")),
        Rule("Netflix", "com.netflix.mediaclient", listOf("netflix.com")),
        Rule("Twitch", "tv.twitch.android.app", listOf("twitch.tv")),

        // ---------- AI ----------
        Rule("豆包", "com.larus.nova", listOf("doubao.com")),
        Rule("DeepSeek", "com.deepseek.chat", listOf("deepseek.com")),
        Rule("Kimi", "com.moonshot.kimichat", listOf("kimi.moonshot.cn")),
        Rule("智谱清言", "com.zhipu", listOf("zhipuai.cn")),
        Rule("ChatGPT", "com.openai.chatgpt", listOf("chatgpt.com", "openai.com")),
        Rule("Claude", "com.anthropic.claude", listOf("anthropic.com")),
        Rule("Midjourney", "com.midjourney", listOf("midjourney.com")),

        // ---------- 云 / 运营商 / 政务 ----------
        Rule("腾讯云", "com.tencent.cloud", listOf("cloud.tencent.com")),
        Rule("火山引擎", "com.volcengine", listOf("volcengine.com")),
        Rule("AWS", "com.amazon.aws", listOf("aws.amazon.com")),
        Rule("Cloudflare", "com.cloudflare.cloudflare", listOf("cloudflare.com")),
        Rule("139 邮箱", "com.chinamobile", listOf("mail.10086.cn")),
        Rule("中国移动", "com.chinamobile.app", listOf("10086.cn")),
        Rule("中国联通", "com.sinovatech", listOf("10010.com")),
        Rule("中国电信", "com.ct.client", listOf("189.cn")),
        Rule("交管 12123", "com.tmri.app.main", listOf("122.gov.cn")),
        Rule("个人所得税", "com.chinatax", listOf("etax.chinatax.gov.cn")),

        // ---------- 天气 / 系统 ----------
        Rule("墨迹天气", "com.moji.mjweather", listOf("moji.com")),
        Rule("彩云天气", "com.nowcasting", listOf("caiyunapp.com")),
        Rule("系统网络检测", "android", listOf("connectivitycheck.gstatic.com", "connectivitycheck.android.com", "captive.apple.com"))
    )

    /** 域名越长越优先，避免 `qq.com` 抢走 `weixin.qq.com` 这种更具体的命中。 */
    private val INDEX: List<Pair<String, Rule>> = RULES
        .flatMap { rule -> rule.domains.map { domain -> domain.lowercase(Locale.US) to rule } }
        .sortedByDescending { it.first.length }

    /** 内置规则条数：设置页与关于页展示「收录 N 个应用」。 */
    val appCount: Int get() = RULES.size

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
