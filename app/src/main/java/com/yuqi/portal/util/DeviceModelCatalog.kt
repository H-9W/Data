package com.yuqi.portal.util

import android.content.Context
import org.json.JSONObject
import java.net.URLDecoder
import java.util.Locale

/**
 * 机型代号 → 市场名称的离线映射，例如 `2410DPN6CC` → `小米 15 Pro`、`PLK110` → `一加 15`。
 *
 * 数据来自公开机型汇总（小米/红米/一加/OPPO/vivo/荣耀/华为/真我/三星/苹果等），
 * 打包在 assets/device_models.json 中，不联网、不上传任何设备信息。
 *
 * 解析顺序：整体命中 → 去掉品牌前缀命中 → 提取型号片段命中 → 按代号规则推断品牌。
 * 目标是界面上不出现 `2410DPN6CC` 这类英文代号。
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
            names = runCatching {
                val json = context.assets.open(ASSET_NAME)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val obj = JSONObject(json)
                val map = HashMap<String, String>(obj.length() * 2)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = obj.optString(key, "")
                    if (key.isNotBlank() && value.isNotBlank()) {
                        map[key.trim().uppercase(Locale.US)] = value.trim()
                    }
                }
                map
            }.getOrDefault(emptyMap())
            loaded = true
        }
    }

    /** 是否已加载机型库（未加载时只做格式清洗，不查表）。 */
    val ready: Boolean get() = loaded && names.isNotEmpty()

    /**
     * 把原始型号 / 主机名转成中文市场名称。
     * 无法识别的英文代号返回空串，由界面只显示昵称，避免出现「设备-4A2F」式乱码。
     */
    fun display(raw: String?): String {
        val value = normalize(raw)
        if (value.isEmpty()) return ""
        if (value.containsCjk()) return prettify(shrink(value))

        val key = value.uppercase(Locale.US)
        names[key]?.let { return prettify(it) }

        // UA 里常带品牌前缀，例如「OnePlus PLK110」「Xiaomi 25113PN0EC」
        val stripped = stripBrandPrefix(value)
        if (stripped.isNotEmpty() && stripped != value) {
            names[stripped.uppercase(Locale.US)]?.let { return prettify(it) }
        }

        // 从「SM-S938B Build/xxx」「PLK110_5G」这类串里找出真正的型号片段
        for (token in codeCandidates(if (stripped.isEmpty()) value else stripped)) {
            names[token]?.let { return prettify(it) }
        }

        // 品牌前缀兜底：「Xiaomi 15」「OnePlus 13」这类主机名翻译成中文品牌
        brandPrefixFallback(value)?.let { return it }

        // 代号规则兜底：只做高置信度推断，宁可少显示也不乱贴品牌
        inferBrand(key)?.let { return "$it 新机型" }
        return ""
    }

    /** 与 [display] 等价，语义更明确的别名。 */
    fun resolve(raw: String?): String = display(raw)

    /**
     * DHCP 主机名专用：先查代号映射；查不到时保留人可读的主机名（如 `Laptop-8FJ3K2`），
     * 但纯代号一律丢弃，避免把 `2410DPN6CC` 原样显示出来。
     */
    fun displayHost(raw: String?): String {
        val mapped = display(raw)
        if (mapped.isNotEmpty()) return mapped
        val value = normalize(raw)
        if (value.isEmpty() || isPlaceholder(raw)) return ""
        if (value.matches(Regex("^[A-Z0-9\\-]{5,}$"))) return ""
        if (value.none { it.isLetter() }) return ""
        return value
    }

    /** 去掉编码、乱码、Build 尾巴、多余符号。 */
    fun normalize(raw: String?): String {
        var value = raw?.trim().orEmpty()
        if (value.isEmpty()) return ""
        value = value.substringBefore(" Build/").substringBefore(" build/")
        if (value.contains('%')) {
            value = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
        }
        value = repairMojibake(value)
        value = value.replace('\u0000', ' ')
            .replace(Regex("[\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        value = value.trim('"', '\'', ',', ';', '|', '-', '_', '/', '\\')
        // DHCP 主机名常见写法：Xiaomi-15-Pro / OnePlus_PLK110
        if (value.contains('-') || value.contains('_')) {
            val spaced = value.replace('-', ' ').replace('_', ' ')
                .replace(Regex("\\s+"), " ").trim()
            if (names[spaced.uppercase(Locale.US)] != null) return spaced
            for (token in spaced.split(' ')) {
                if (names[token.uppercase(Locale.US)] != null) return spaced
            }
        }
        return value
    }

    /** 主机名 / 租约名是否只配当兜底（android-xxxx、localhost 之类）。 */
    fun isPlaceholder(raw: String?): Boolean {
        val value = normalize(raw)
        if (value.isEmpty()) return true
        val lower = value.lowercase(Locale.US)
        if (lower in PLACEHOLDER) return true
        if (lower.startsWith("android-") && lower.length <= 16) return true
        if (lower.matches(Regex("^[0-9a-f]{8,}$"))) return true
        return false
    }

    private fun shrink(value: String): String {
        val trimmed = REGION_SUFFIX.replace(value, "").trim()
        return if (trimmed.isEmpty()) value else trimmed
    }

    private fun prettify(raw: String): String {
        var value = shrink(raw)
        // 数据源里偶尔残留英文品牌名，统一换成中文
        for ((english, chinese) in BRANDS) {
            if (value.equals(english, ignoreCase = true)) return chinese
            if (value.startsWith("$english ", ignoreCase = true)) {
                value = chinese + value.substring(english.length)
                break
            }
        }
        return value.trim()
    }

    /** 「OnePlus PLK110」→「PLK110」 */
    private fun stripBrandPrefix(value: String): String {
        for (prefix in BRAND_PREFIXES) {
            if (value.lowercase(Locale.US).startsWith(prefix.lowercase(Locale.US) + " ")) {
                return value.substring(prefix.length).trim()
            }
        }
        return value
    }

    /** 候选型号片段：按空格/括号切分后，优先取「含数字且长度 ≥ 3」的片段。 */
    private fun codeCandidates(value: String): List<String> {
        val parts = value.split(Regex("[\\s()\\[\\],/]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return parts.mapNotNull { part ->
            val token = part.uppercase(Locale.US)
            if (token.length !in 3..32) return@mapNotNull null
            if (token.none { it.isDigit() }) return@mapNotNull null
            token to token.length
        }.sortedByDescending { it.second }.map { it.first }
    }

    /**
     * 「Xiaomi 15」「OnePlus 13」这类带英文品牌前缀的主机名，翻译成中文品牌。
     * 若前缀后面仍是型号代号（如 `Xiaomi 2410DPN6CC`），则放弃，避免拼出「小米 2410DPN6CC」。
     */
    private fun brandPrefixFallback(value: String): String? {
        for ((english, chinese) in BRANDS) {
            if (english.length < 4) continue
            if (!value.startsWith(english + " ", ignoreCase = true)) continue
            val rest = value.substring(english.length).trim()
            if (rest.isEmpty()) return chinese
            if (rest.any { it.isCjk() }) return chinese + " " + rest
            // 剩余部分像出厂代号（长度 ≥5 且至少两个数字）时不拼接，交给代号规则处理
            if (rest.matches(Regex("^[A-Za-z0-9\\-]{5,}$")) && rest.count { it.isDigit() } >= 2) return null
            return "$chinese $rest"
        }
        return null
    }

    /** 高置信度的代号品牌规则，覆盖机型库尚未收录的新机型。 */
    private fun inferBrand(key: String): String? {
        return when {
            key.startsWith("SM-") -> "三星"
            key.startsWith("RMX") -> "真我"
            key.matches(Regex("^CPH\\d{4,}$")) -> "OPPO"
            key.matches(Regex("^V\\d{4}[A-Z0-9]{0,2}$")) -> "vivo"
            key.matches(Regex("^2[3-9]\\d{2}[A-Z]{2,5}\\d{0,3}[A-Z0-9]{0,3}$")) -> "小米"
            key.matches(Regex("^2[3-9]\\d{2}[0-9]{0,2}[A-Z]{2,5}$")) -> "小米"
            else -> null
        }
    }

    /** 修复「å°ç±³」这类被按 Latin-1 解读的 UTF-8 中文。 */
    private fun repairMojibake(value: String): String {
        if (!value.any { it.code in 0x80..0xFF }) return value
        val bytes = ByteArray(value.length)
        value.forEachIndexed { index, c ->
            if (c.code > 0xFF) return value
            bytes[index] = c.code.toByte()
        }
        val fixed = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull() ?: return value
        val fixedCjk = fixed.count { it.isCjk() }
        val currentCjk = value.count { it.isCjk() }
        return if (fixedCjk > currentCjk && !fixed.contains('\uFFFD')) fixed else value
    }

    private fun String.containsCjk(): Boolean = any { it.isCjk() }

    private fun Char.isCjk(): Boolean = this in '\u4e00'..'\u9fff'

    private val REGION_SUFFIX = Regex(
        """\s*(?:\((?:Global|China|India|Europe|Korea|Japan|USA|International)\)|""" +
            """\[(?:Global|China|India|Europe|Korea|Japan|USA|International)\]|""" +
            """Global|China|India|Europe|Korea|Japan|USA|International)\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val BRAND_PREFIXES = listOf(
        "Xiaomi", "Redmi", "POCO", "OnePlus", "OPPO", "vivo", "iQOO",
        "HONOR", "HUAWEI", "realme", "Samsung", "Galaxy", "Google", "Pixel",
        "MEIZU", "Nubia", "Lenovo", "Motorola", "Nokia", "Sony", "ASUS",
        "Black Shark", "ZTE", "Nothing"
    )

    private val PLACEHOLDER = setOf(
        "unknown", "localhost", "android", "android-", "*", "-", "none",
        "null", "dhcp", "host", "device"
    )

    private val BRANDS = listOf(
        "Xiaomi" to "小米",
        "Redmi" to "红米",
        "OnePlus" to "一加",
        "HONOR" to "荣耀",
        "Huawei" to "华为",
        "realme" to "真我",
        "Samsung" to "三星",
        "Google" to "谷歌",
        "Apple" to "苹果",
        "iPhone" to "苹果 iPhone",
        "iPad" to "苹果 iPad",
        "iPod" to "苹果 iPod",
        "Mac" to "苹果 Mac",
        "Windows PC" to "Windows 电脑",
        "Linux PC" to "Linux 电脑",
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
