package com.yuqi.portal.util

import android.content.Context
import org.json.JSONObject
import java.util.Locale

/**
 * 机型代号 → 市场名称的离线映射，例如 `2410DPN6CC` → `小米 15 Pro`、`PKG110` → `一加 Ace 5`。
 *
 * 数据来自公开机型汇总（小米/红米/一加/OPPO/vivo/荣耀/华为/真我/三星等），
 * 打包在 assets/device_models.json 中，不联网、不上传任何设备信息。
 */
object DeviceModelCatalog {

    @Volatile
    private var names: Map<String, String> = emptyMap()

    @Volatile
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            loaded = true
            names = runCatching {
                val json = context.assets.open(ASSET_NAME)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val obj = JSONObject(json)
                val map = HashMap<String, String>(obj.length())
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = obj.optString(key, "")
                    if (key.isNotBlank() && value.isNotBlank()) map[key.uppercase(Locale.US)] = value
                }
                map
            }.getOrDefault(emptyMap())
        }
    }

    /** 有映射时返回市场名称，否则把英文品牌前缀换成中文，保证界面不会空着。 */
    fun display(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return ""
        names[value.uppercase(Locale.US)]?.let { return prettifyBrand(it) }
        return prettifyBrand(value)
    }

    /** 部分 ROM 的 DHCP 主机名会直接上报「Xiaomi 14」这类英文品牌名，这里统一成中文。 */
    private fun prettifyBrand(raw: String): String {
        val value = REGION_SUFFIX.replace(raw, "").trim()
        for ((english, chinese) in BRANDS) {
            if (value.equals(english, ignoreCase = true)) return chinese
            if (value.startsWith("$english ", ignoreCase = true)) {
                return chinese + value.substring(english.length)
            }
        }
        return value
    }

    private val REGION_SUFFIX = Regex(
        """\s*(?:\((?:Global|China|India|Europe|Korea|Japan|USA|International)\)|""" +
            """\[(?:Global|China|India|Europe|Korea|Japan|USA|International)\]|""" +
            """Global|China|India|Europe|Korea|Japan|USA|International)\s*${'$'}""",
        RegexOption.IGNORE_CASE
    )

    private val BRANDS = listOf(
        "Xiaomi" to "小米",
        "Redmi" to "红米",
        "MIX" to "小米 MIX",
        "MI" to "小米",
        "OnePlus" to "一加",
        "HONOR" to "荣耀",
        "Huawei" to "华为",
        "realme" to "真我",
        "Samsung" to "三星",
        "Galaxy" to "三星 Galaxy",
        "Google" to "谷歌",
        "Apple" to "苹果",
        "iPhone" to "苹果 iPhone",
        "iPad" to "苹果 iPad",
        "iPod" to "苹果 iPod",
        "Mac" to "苹果 Mac",
        "Motorola" to "摩托罗拉",
        "Nubia" to "努比亚",
        "Meizu" to "魅族",
        "Lenovo" to "联想",
        "Nokia" to "诺基亚",
        "Sony" to "索尼",
        "ZTE" to "中兴"
    )

    private const val ASSET_NAME = "device_models.json"
}
