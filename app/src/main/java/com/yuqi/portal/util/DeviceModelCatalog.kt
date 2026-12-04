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

    /** 有映射时返回市场名称，否则原样返回代号，保证界面不会空着。 */
    fun display(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return ""
        return names[value.uppercase(Locale.US)] ?: value
    }

    private const val ASSET_NAME = "device_models.json"
}
